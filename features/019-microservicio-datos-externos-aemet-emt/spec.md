# Spec 019 — Microservicio de Datos Externos (AEMET y EMT)
**Estado:** aprobada

## Contexto y objetivo
Actualmente el enriquecimiento contextual de las incidencias se ejecuta dentro del sistema principal bajo demanda contra proveedores externos (como Open-Meteo), sin incluir información de transporte público. Esta funcionalidad desacopla la obtención, normalización y consulta de datos externos (meteorología de AEMET y paradas de autobús de EMT Málaga, manteniendo la resolución territorial de barrios/distritos bajo demanda) en un servicio independiente con almacenamiento propio actualizado periódicamente. De este modo, el sistema principal queda protegido frente a caídas, latencias o límites de petición de las APIs externas y puede ofrecer un contexto urbano más completo para cada incidencia.

## Usuarios / actores
- **Sistema principal (Core):** Consulta el contexto meteorológico, territorial y de paradas de autobús cercanas a las coordenadas de una incidencia.
- **Ciudadanos y operadores/gestores:** Visualizan el contexto enriquecido (meteorología, barrio/distrito y paradas de autobús cercanas) en el detalle de las incidencias.
- **Administradores del sistema:** Supervisan la disponibilidad y frescura de los datos externos recopilados.

## Historias de usuario
- **H1:** Como sistema principal quiero consultar el contexto externo (meteorología de AEMET, paradas de autobús de EMT cercanas y barrio/distrito) a partir de unas coordenadas para enriquecer las incidencias sin depender directamente de la disponibilidad en vivo de las APIs externas.
- **H2:** Como operador o ciudadano quiero ver las paradas de autobús cercanas a una incidencia y la información meteorológica actualizada para evaluar mejor el impacto en la movilidad y el entorno.
- **H3:** Como sistema de recopilación quiero actualizar periódicamente los datos de AEMET y EMT en almacenamiento propio para servir respuestas rápidas y proteger al sistema frente a límites o caídas de terceros.

## Requisitos funcionales (criterios de aceptación en EARS)
### Recopilación y actualización periódica (H3)
- **RF-1:** CUANDO se cumpla el intervalo de actualización programado para AEMET, EL SISTEMA recopilará los datos meteorológicos de Málaga, los normalizará y actualizará su copia local.
- **RF-2:** CUANDO se cumpla el intervalo de actualización programado para EMT Málaga (inferior a 5 minutos, para no superar el umbral de frescura de RF-8), EL SISTEMA recopilará las paradas de autobús y sus tiempos de llegada, los normalizará con su ubicación geográfica y actualizará su copia local.
- **RF-3:** SI la recopilación periódica de AEMET o EMT falla por indisponibilidad, error de respuesta o límite de peticiones del proveedor externo, ENTONCES EL SISTEMA registrará el incidente sin sobrescribir ni corromper los datos válidos previamente almacenados.

### Consulta de contexto por coordenadas (H1, H2)
- **RF-4:** CUANDO el sistema principal solicite el contexto externo para unas coordenadas válidas, EL SISTEMA devolverá la información meteorológica almacenada y las paradas de autobús cercanas; la resolución territorial de barrio/distrito se mantendrá bajo demanda como hasta ahora.
- **RF-5:** CUANDO se soliciten paradas de autobús cercanas sin especificar radio de búsqueda, EL SISTEMA devolverá las paradas situadas dentro de un radio de 1 km por defecto.
- **RF-6:** DONDE el solicitante especifique un radio de búsqueda distinto en la consulta de paradas cercanas, EL SISTEMA aplicará dicho radio ajustado para filtrar los resultados.
- **RF-7:** CUANDO se realice una consulta masiva o de listado de paradas o datos externos, EL SISTEMA devolverá los resultados de forma paginada.

### Frescura y degradación controlada (H1, H3)
- **RF-8:** SI los datos almacenados de EMT superan el umbral de antigüedad de 5 minutos (configurable), ENTONCES EL SISTEMA devolverá el bloque de paradas/tiempos de EMT vacío en lugar de servir información obsoleta.
- **RF-9:** CUANDO existan datos almacenados de AEMET, EL SISTEMA servirá la última predicción disponible aunque sea antigua, sin aplicar umbral de frescura ni bloquear la respuesta.
- **RF-10:** SI el servicio de datos externos, AEMET o el portal de Open Data no están disponibles o superan el tiempo máximo de espera configurado, ENTONCES EL SISTEMA principal aplicará degradación controlada (devolviendo el contexto afectado vacío o no disponible) y permitirá consultar o crear la incidencia con normalidad.

## Requisitos no funcionales
- **Desacoplamiento:** El servicio de datos externos debe operar de forma independiente al sistema principal, con su propio almacenamiento persistente.
- **Resiliencia:** Las consultas desde el sistema principal hacia el servicio de datos externos deben contar con tiempos de espera cortos y protección frente a fallos en cascada (circuit breaker).
- **Seguridad:** Las credenciales de acceso a APIs externas (como la clave de AEMET) deben gestionarse mediante configuración externa (variables de entorno) y nunca incluirse en el código fuente.
- **Escalabilidad de lecturas:** Las consultas masivas deben estar paginadas para evitar respuestas sobredimensionadas.

## Casos límite
- **Coordenadas fuera de cobertura o inválidas:** Si las coordenadas no corresponden a Málaga o son inválidas, devolver respuesta controlada (sin paradas cercanas / sin barrio asignado) sin error interno.
- **Sin paradas en el radio:** Si no existen paradas de autobús dentro del radio solicitado (1 km por defecto o el indicado), devolver una lista vacía.
- **Datos externos corruptos o incompletos:** Si el proveedor externo devuelve un formato inesperado o registros incompletos durante la actualización periódica, descartar los registros inválidos y mantener la última copia íntegra.
- **Fallo total del servicio externo en el arranque:** Si al iniciar no hay datos previos y el proveedor externo falla, el servicio debe arrancar igualmente y responder de forma controlada (datos vacíos) hasta que la siguiente ejecución periódica tenga éxito.

## Fuera de alcance
- Incorporar sistemas de caché adicionales en memoria (como Redis) en esta iteración; solo se considerará si futuras pruebas de carga demuestran su necesidad.
- Modificar el comportamiento de resolución territorial de barrios/distritos para almacenarlos periódicamente; se mantiene bajo demanda como hasta ahora.
- Cambios visuales avanzados en la interfaz de usuario más allá de mostrar el nuevo contexto disponible en las incidencias.

## Criterios de aceptación
- [ ] El servicio de datos externos recopila y normaliza periódicamente datos de AEMET y paradas de EMT en su almacenamiento propio.
- [ ] Las consultas por coordenadas devuelven meteorología, barrio/distrito y paradas cercanas (1 km por defecto, ajustable por parámetro).
- [ ] Los datos de EMT con más de 5 minutos de antigüedad se devuelven vacíos.
- [ ] Las lecturas masivas están paginadas.
- [ ] El sistema principal consume el nuevo servicio con timeouts cortos y degradación controlada ante caídas sin afectar a la operativa de incidencias.
- [ ] Todos los requisitos funcionales cuentan con pruebas automatizadas en verde.

## Dudas abiertas
- Ninguna. EMT se refresca con un intervalo inferior a 5 minutos y se descarta a partir de 5 minutos (RF-2, RF-8). AEMET no aplica umbral de frescura: sirve siempre la última predicción disponible (RF-9).
