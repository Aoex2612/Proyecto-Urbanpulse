# ADR-13: Representación compacta del mapa y carga por lote de ciudadanos

* Estado: aceptado
* Fecha: 2026-11-28
* Decisiones relacionadas: ADR-03 (desacoplamiento DTOs/mappers), ADR-12 (contrato de lectura aditivo), Spec 013 (lectura paginada y respuesta ligera de incidencias)

## Contexto

La medición de la Spec 013 del 2026-11-28 sobre la base aislada `urban_pulse_baseline` (5.000 incidencias, 4.500 activas) registró que `GET /api/v2/incidents/map` devuelve **1.218.512 bytes**, unos 271 bytes por marcador, por encima del umbral de 1 MB sin comprimir de NFR-1. El DTO ligero ya elimina descripción, correo del ciudadano, activos, contexto y asignaciones, pero conserva los formatos completos del DTO general: UUID de 36 caracteres, marca temporal ISO con microsegundos (26 caracteres), coordenadas con hasta 6 decimales, nombres completos de estado, prioridad y categoría.

El desglose medido por campo es: título 66,6 bytes/item, identificador 43,0, fecha 41,0, categoría 31,6, longitud 20,9, latitud 19,9, estado 19,7, prioridad 18,1 y separadores 9. Reducir solo la precisión de fechas o coordenadas no basta: hace falta actuar sobre las representaciones para acercarse a los ~200 bytes por incidencia estimados en la spec.

Además, la evidencia SQL con `pg_stat_user_tables` mostró que el N+1 de `assignments` quedó resuelto (una sola consulta), pero el mapeo de `Incidencia.citizen` todavía emite `select ... from users where id=?` por cada ciudadano distinto: 10 consultas con 10 incidencias, 21 con 100 y 21 con el listado completo. NFR-5 exige un número constante de consultas con independencia del tamaño de la página.

La especificación obliga a mantener los siete campos de RF-1 y la clarificación aprobada de título corto a 80 caracteres, por lo que no se pueden eliminar campos ni acortar el título sin cambiar la spec.

## Opciones consideradas

* **Opción 1: mantener los formatos actuales.** No cumple NFR-1: el payload medido es 1,16 MiB y no existe margen de reducción sin tocar valores.
* **Opción 2: representaciones compactas con diccionarios en el cliente.** Codificar identificador, fecha, coordenadas, estado, prioridad y categoría; el adaptador del frontend restaura los valores usados por los filtros y la interfaz. Mantiene los siete campos y el título de 80 caracteres.
* **Opción 3: acortar el título a 40 caracteres.** Cumple el objetivo con menos cambios de representación, pero modifica una clarificación ya aprobada de la Spec 013.
* **Opción 4: eliminar `title` de `/map` y cargarlo bajo demanda.** Reduce el payload por debajo de 1 MB, pero incumple RF-1 tal como está redactada.
* **Opción 5: subir el umbral de NFR-1 a 1,25 MB.** Evita cambios de código, pero deja de verificar el objetivo de rendimiento aprobado.
* **Opción 6 para las consultas: precargar ciudadanos con un `JOIN FETCH` en los repositorios.** Elimina las consultas lazy, pero acopla todas las consultas de incidencias a la relación y obliga a tocar los repositorios compartidos con la API v1.

## Decisión tomada

Optamos por la **Opción 2** para el payload y por una **carga por lote de ciudadanos en el servicio** para las consultas:

1. **Identificador:** `id` sigue siendo una cadena, pero se serializa como UUID codificado en Base64url sin relleno (22 caracteres). El adaptador del mapa lo decodifica de nuevo a UUID canónico para la navegación a la ficha de detalle.
2. **Fecha de creación:** `createdAt` pasa a `yyyy-MM-dd` en UTC. El filtrado temporal del mapa ya trabaja con días, por lo que la hora no se usa en esta vista; la hora completa sigue disponible en el endpoint de detalle.
3. **Coordenadas:** se redondean a 4 decimales (precisión aproximada de 11 metros), suficiente para marcadores a escala municipal.
4. **Estado y prioridad:** se serializan como códigos de un carácter (`R`, `V`, `J`, `A`, `I`, `S`, `O`, `C` para estados; `L`, `M`, `H`, `C` para prioridades). El adaptador los convierte a los nombres del enum que consumen los filtros.
5. **Categoría:** las ocho categorías del conjunto de datos usan códigos de dos caracteres. Una categoría desconocida se devuelve sin codificar, de modo que no se pierde información.
6. **Ciudadanos:** `IncidentService` obtiene en una sola consulta (`findAllById`) los usuarios referenciados por la página y pasa el mapa resultante a `IncidentMapperV2`. El mapper usa ese mapa en las rutas de listado y solo conserva la resolución bajo demanda para la ficha de detalle, que trabaja con una única incidencia.
7. **Compatibilidad:** la codificación afecta únicamente a `/api/v2/incidents/map`, endpoint nuevo de esta feature; los listados paginados y la búsqueda conservan sus DTOs y contratos, incluido el correo del ciudadano que RF-2 prohíbe solo en el mapa.

### Razón / Por qué se tomó la decisión

* **Cumple NFR-1 sin cambiar la spec:** la simulación sobre el dataset real da ~929.616 bytes (206,6 bytes/item), por debajo de 1.000.000.
* **Conserva los criterios funcionales:** los siete campos de RF-1 siguen presentes, el título mantiene su límite de 80 caracteres y RF-2/RF-5 siguen prohibiendo datos personales y colecciones en esta ruta.
* **Consultas independientes de N:** la carga por lote de ciudadanos complementa la ya existente de asignaciones, sin modificar repositorios compartidos ni el contrato de la API v1.
* **Coste acotado en el cliente:** un único adaptador con tres diccionarios y un decodificador de UUID centralizeda la conversión y admite valores antiguos sin codificar como fallback.

## Consecuencias

* **Positivo:** payload estimado por debajo de 1 MB y número constante de sentencias SQL en los listados v2 (incidencias, total, asignaciones y ciudadanos).
* **Positivo:** el detalle mantiene la precisión completa de coordenadas, fecha y valores de enum, por lo que no se pierde información en la ficha.
* **Negativo:** el contrato de `/map` cambia los valores de seis campos; cualquier consumidor externo del endpoint deberá aplicar los mismos diccionarios. Se acepta porque el endpoint se introduce en esta misma feature y el único consumidor interno es el frontend del repositorio.
* **Negativo:** la fecha del mapa pierde la hora y las coordenadas pierden precisión por encima de 4 decimales; ambos datos completos siguen disponibles en el detalle.
* **Neutral:** se añaden un codec en el backend, un módulo de decodificación en el frontend y sus pruebas; la spec y la clarificación del título permanecen intactas.
* **Riesgo:** una categoría nueva no incluida en el diccionario se envía sin codificar y puede aumentar el payload; se mitigó con un diccionario amplio en el cliente y la comprobación de regresión del tamaño.
