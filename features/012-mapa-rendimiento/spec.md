# Spec 012 — Rendimiento del mapa de incidencias

**Estado:** Implementado ✅ (validado el 2026-12-16)

**Origen:** Issue #60 ([Perf]: Mejora visual y de optimización del Frontend), tarjeta Trello *Refactor 03: Mejora del frontEnd*, auditoría `docs/issue-refactor-frontend.md` (hallazgos C1, C2, C5 y C6) y convivencia con la paginación obligatoria por área visible de `015-paginacion-obligatoria-y-mapa-bbox`.

## Contexto y objetivo

La vista del mapa de incidencias es la pantalla de mayor valor operativo de UrbanPulse y debe escalar tanto en el navegador como en la comunicación con el servidor cuando existen miles de avisos activos (4.500 activas sobre 5.000 sembradas). Tras introducir la respuesta ligera (`013`) y la paginación obligatoria por área visible (`015`), al acercarse a un barrio el mapa consulta solo unas pocas incidencias, pero al alejarse sobre toda Málaga el área visible engloba miles de registros y obliga a descargar decenas de páginas secuenciales para procesarlos en el navegador, multiplicando la latencia y la carga del servidor. Además, en el cliente se siguen recreando los iconos en cada redibujado, se pintan todos los marcadores uno a uno, cambios de estado ajenos a la cartografía fuerzan repintados completos y la carga inicial del mapa arrastra el módulo de generación de informes en PDF. El objetivo es resolver la agrupación de incidencias directamente en el servidor en una sola consulta acotada mientras el área visible supere 50 incidencias y pueda seguir ampliándose el zoom, y optimizar la representación, el aislamiento y la carga inicial de la vista del mapa en el cliente, manteniendo intacta la paginación obligatoria de los endpoints existentes y sin modificar módulos transversales ajenos al mapa.

## Usuarios / actores

- **Ciudadano autenticado:** consulta el mapa a cualquier nivel de zoom para localizar incidencias cercanas y reportar nuevas ubicándolas sobre el plano.
- **Operador de triaje:** inspecciona zonas densas en el mapa con filtros operativos y temporales para localizar incidencias críticas y abrir sus fichas completas.
- **Técnico:** localiza sobre el mapa las incidencias de su ámbito de trabajo.
- **Analista:** revisa la distribución territorial de incidencias en distintos niveles de detalle y rangos temporales.

## Historias de usuario

- **H1:** Como ciudadano, quiero desplazarme y hacer zoom sobre un mapa con miles de incidencias con carga rápida y sin bloqueos, para localizar el aviso que me interesa.
- **H2:** Como operador, quiero ver las incidencias agrupadas desde el servidor con su contador exacto y su prioridad más alta cuando hay mucha densidad, y desagrupadas al acercarme, para priorizar el trabajo sin saturar la aplicación ni el servidor.
- **H3:** Como usuario del mapa, quiero que todos los filtros (incluidos los rangos de fecha) reflejen contadores exactos en las agrupaciones, que la vista no descargue módulos pesados de otras pantallas y que los avisos ajenos al mapa no ralenticen mi navegación.

## Requisitos funcionales (criterios de aceptación en EARS)

### Agrupación en servidor y consulta acotada del mapa (H1, H2, H3)

- **RF-1:** CUANDO el mapa consulte el área visible con más de 50 incidencias representables y un nivel de zoom inferior al zoom máximo de detalle del mapa (`zoom < 19`), EL SISTEMA agrupará geográficamente las incidencias en el servidor y responderá en una única consulta acotada a un máximo de 144 agrupaciones por respuesta.
- **RF-2:** MIENTRAS el número de incidencias representables en el área visible sea igual o inferior a 50, EL SISTEMA devolverá y mostrará cada incidencia como marcador individual sin agrupar, con independencia del nivel de zoom.
- **RF-3:** CUANDO el usuario alcance el nivel máximo de zoom del mapa (`zoom >= 19`) y sigan existiendo más de 50 incidencias en el área visible, EL SISTEMA mostrará marcadores individuales acotados a un máximo de 100 incidencias por consulta.
- **RF-4:** EL SISTEMA formará una agrupación únicamente cuando existan al menos 2 incidencias próximas entre sí en la misma zona, devolviendo y mostrando cualquier incidencia aislada como marcador individual.
- **RF-5:** EL SISTEMA mostrará en cada agrupación el contador numérico total de incidencias que contiene.
- **RF-6:** DONDE una agrupación contenga incidencias con prioridades distintas, EL SISTEMA destacará visualmente la prioridad más alta presente en el grupo sin ocultar el contador numérico.
- **RF-7:** EL SISTEMA comunicará la prioridad destacada de cada agrupación mediante un indicador perceptible que no dependa únicamente del color.
- **RF-8:** CUANDO el usuario pulse una agrupación, EL SISTEMA ampliará el mapa al área geográfica que engloba sus incidencias.
- **RF-9:** CUANDO el usuario aplique filtros de búsqueda o el filtro temporal rápido del mapa, EL SISTEMA enviará también el rango de fechas al servidor para que el total visible, las agrupaciones y los marcadores respeten exactamente todos los criterios activos y las reglas de acceso por rol.
- **RF-10:** CUANDO cambie el área visible, el nivel de zoom o los filtros mientras exista una consulta del mapa en curso, EL SISTEMA cancelará la petición anterior antes de lanzar la nueva.
- **RF-11:** EL SISTEMA omitirá todo dato personal del ciudadano y colecciones pesadas en las respuestas de agrupaciones y marcadores del mapa, manteniendo accesible la ficha completa bajo demanda.
- **RF-12:** SI faltan coordenadas del área visible, las coordenadas están fuera de rango (`minLat > maxLat`, `minLng > maxLng`, latitud fuera de `[-90, 90]` o longitud fuera de `[-180, 180]`) o el nivel de zoom está fuera del rango válido `[0, 22]`, ENTONCES EL SISTEMA rechazará la consulta con un error de validación HTTP 400 comprensible.

### Reutilización de recursos y aislamiento del mapa en cliente (H1, H3)

- **RF-13:** EL SISTEMA reutilizará una única instancia de icono por estado de incidencia entre todos los marcadores y en todos los redibujados sucesivos.
- **RF-14:** CUANDO el conjunto de agrupaciones o incidencias visibles recibido no cambie, EL SISTEMA evitará recalcular las colecciones representables del mapa.
- **RF-15:** CUANDO cambie un estado de la interfaz que no modifique los datos ni las interacciones cartográficas (como avisos temporales o estados de carga del detalle), EL SISTEMA evitará volver a dibujar el mapa y sus marcadores.
- **RF-16:** CUANDO el usuario seleccione una incidencia desde el mapa, EL SISTEMA reutilizará la ficha completa de detalle existente.

### Popup ligero del marcador individual de incidencia (H1)

- **RF-17:** MIENTRAS el popup de un marcador individual de incidencia (excluyendo el marcador temporal de ubicación) esté visible, EL SISTEMA mostrará únicamente el estado, la categoría (si existe), el título y la acción «Ver detalle completo», sin mostrar la descripción larga.
- **RF-18:** CUANDO el usuario pulse «Ver detalle completo» en un popup de marcador, EL SISTEMA abrirá la ficha completa de la incidencia.
- **RF-19:** CUANDO el usuario pulse «Ver detalle completo» en un popup de marcador, EL SISTEMA cerrará el popup que estaba abierto.

### Marcador temporal durante el alta de incidencias (H1)

- **RF-20:** MIENTRAS el usuario esté posicionando el marcador temporal de ubicación para crear una nueva incidencia, EL SISTEMA mantendrá dicho marcador siempre independiente fuera de cualquier agrupación.
- **RF-21:** CUANDO se complete la creación de una nueva incidencia y el mapa actualice sus datos desde el servicio, EL SISTEMA integrará esa incidencia en el comportamiento normal de agrupación del mapa.

### Carga inicial acotada de la vista del mapa (H3)

- **RF-22:** CUANDO el usuario acceda a la vista del mapa, EL SISTEMA omitirá la descarga del módulo de generación de informes en PDF en la carga inicial de la ruta.

## Requisitos no funcionales

- **NFR-1:** Con el mapa alejado mostrando las 4.500 incidencias activas (5.000 totales sembradas, con el filtro temporal en «Todas») sobre Málaga, la vista obtendrá las agrupaciones en **1 única petición** al servidor con un tamaño inferior a 50 KB sin comprimir y una latencia p95 inferior a 300 ms en entorno local, frente a las decenas de peticiones paginadas secuenciales anteriores.
- **NFR-2:** En el entorno de referencia definido en `docs/rendimiento/experimento-4-baseline-frontend.md` (Chrome estable en ventana de incógnito, viewport 1440×900, limitación de CPU 4×, compilación de producción y conjunto sembrado de 4.500 incidencias activas sobre 5.000 totales), las interacciones de desplazamiento y zoom mantendrán un objetivo de 60 fotogramas por segundo.
- **NFR-3:** En el entorno de referencia anterior, ninguna interacción de desplazamiento, zoom o apertura de popup bloqueará el hilo principal durante más de 100 ms.
- **NFR-4:** Con el mapa alejado mostrando el conjunto sembrado completo sobre Málaga, el número de elementos del documento (nodos DOM) atribuibles a marcadores y agrupaciones no superará un techo firme de **1.000** (y el servidor devolverá un máximo de 144 agrupaciones por petición); el tamaño de celda por nivel de zoom podrá calibrarse tras la primera medición real en Málaga siempre dentro de dicho techo, registrando los resultados en `docs/rendimiento/experimento-4-baseline-frontend.md`.
- **NFR-5:** El paquete inicial descargado al abrir la ruta del mapa no incluirá el módulo de generación de informes en PDF, verificable mediante el análisis del artefacto compilado.
- **NFR-6:** En cualquier nivel de zoom y combinación de filtros (incluidos los temporales), la suma de los contadores de todas las agrupaciones visibles más los marcadores individuales coincidirá exactamente con el total de incidencias representables en el área visible (salvo cuando en el zoom máximo `>= 19` se supere el límite acotado de 100, caso en el que el contador global mostrará el total real del servidor).
- **NFR-7:** Las consultas de agrupación del servidor no contendrán datos personales del ciudadano ni generarán consultas proporcionales al número de incidencias (sin N+1).

## Casos límite

- SI una incidencia carece de coordenadas numéricas válidas, ENTONCES EL SISTEMA la omitirá del cálculo de agrupaciones y del mapa sin mostrar error.
- SI no existen incidencias representables en el área visible o tras aplicar filtros, ENTONCES EL SISTEMA devolverá una respuesta vacía y mostrará el aviso de «sin incidencias» ya existente.
- SI falla la carga de datos del mapa desde el servidor, ENTONCES EL SISTEMA mostrará el mensaje de error controlado y permitirá reintentar.
- SI una consulta del mapa se cancela en vuelo por un nuevo movimiento, zoom o cambio de filtro (`RF-10`), ENTONCES EL SISTEMA descartará la cancelación silenciosamente sin mostrar ningún mensaje de error al usuario.
- SI el usuario tiene abierto el popup de una incidencia que deja de estar disponible al mover el mapa o cambiar filtros, ENTONCES EL SISTEMA cerrará el popup sin bloquear la interacción.
- SI el usuario pulsa una agrupación cuyas incidencias comparten exactamente las mismas coordenadas (área geográfica nula), ENTONCES EL SISTEMA acercará el mapa centrado en ese punto hasta alcanzar el nivel máximo de detalle permitido.
- SI varias incidencias comparten exactamente las mismas coordenadas al mostrarse como marcadores individuales, ENTONCES EL SISTEMA las desplazará visualmente lo necesario para permitir distinguir y seleccionar cada una de ellas individualmente.
- SI en el nivel máximo de zoom (`zoom >= 19`) existen más de 100 incidencias en el área visible, ENTONCES EL SISTEMA mostrará las 100 más recientes junto con un aviso discreto indicando el total real y sugiriendo aplicar filtros para acotar.
- SI una agrupación contiene incidencias sin prioridad informada, ENTONCES EL SISTEMA aplicará la prioridad por defecto (`Media`) para calcular la prioridad más alta del grupo sin fallar ni ocultar el contador.
- SI el usuario combina simultáneamente el filtro temporal rápido y las fechas de la barra de filtros avanzados, ENTONCES EL SISTEMA aplicará la intersección de ambos rangos; SI la fecha inicial resulta posterior a la fecha final, ENTONCES EL SISTEMA devolverá cero resultados y mostrará un aviso de rango de fechas inválido sin producir error interno.
- SI un usuario con rol ciudadano envía filtros internos (`status`, `priority`, `departmentId`) a la consulta de agrupaciones, ENTONCES EL SISTEMA los ignorará silenciosamente conforme al control de acceso por roles; SI la petición carece de sesión válida, ENTONCES EL SISTEMA responderá con HTTP 401.
- SI al desplazar el mapa, hacer zoom o aplicar filtros el número de incidencias visibles cruza el umbral de 50 (hacia arriba o hacia abajo), ENTONCES EL SISTEMA alternará entre vista agrupada e individual sin duplicar ni perder marcadores.
- SI el usuario cancela el modo de selección de ubicación o completa el alta de una incidencia, ENTONCES EL SISTEMA retirará el marcador temporal sin dejar restos en las agrupaciones.
- SI una consulta de agrupación recibe un rango geográfico desproporcionado respecto al nivel de zoom solicitado, ENTONCES EL SISTEMA ajustará el tamaño de celda en servidor para mantener acotado el máximo de 144 agrupaciones devueltas.

## Fuera de alcance

_Lo que esta feature NO incluye, para mantener el foco exclusivamente en el rendimiento de la vista del mapa._

- **Pausa o modificación del sondeo periódico de notificaciones en la barra de navegación** (componente transversal ajeno a la vista del mapa; diferido a una mejora específica de notificaciones).
- Modificación o ruptura de los contratos paginados existentes de `013-listados-paginados` y `015-paginacion-obligatoria-y-mapa-bbox` (el endpoint paginado de mapa y los listados paginados siguen vigentes e intactos; la retirada futura del endpoint de mapa anterior se difiere a una iteración posterior).
- Creación o actualización de documentos `DD-NNN` en `docs/SWDD/` (se difiere a una tarea dedicada de documentación arquitectónica).
- Introducción de extensiones geoespaciales propietarias de base de datos o motores de caché externos (se resuelve sobre la persistencia relacional existente conforme a `constitution/tech-stack.md`).
- Sistema de tokens de color, modo oscuro global, navegación móvil, foco visible y migración de modales (corresponden a `014-sistema-visual-a11y`).
- Sustitución de la base cartográfica fijada en `ADR-04`.
- Rediseño visual general del mapa más allá de los indicadores de agrupación, el aviso de límite en zoom máximo y el popup ligero.

## Criterios de aceptación

_Condiciones verificables que deben cumplirse para dar la funcionalidad por terminada._

- [ ] **RF-1 a RF-8, RF-11, RF-12 y NFR-1, NFR-6, NFR-7:** Verificado con pruebas automatizadas de servidor y cliente que con `> 50` incidencias y `zoom < 19` se responden agrupaciones en 1 sola consulta acotada (≤ 144 agrupaciones, < 50 KB, sin PII, sin N+1), con `≤ 50` se muestran individuales a cualquier zoom, en `zoom >= 19` con `> 100` se muestran 100 + aviso discreto, no existen clusters de 1 incidencia, cada cluster muestra contador exacto y prioridad más alta con indicador no dependiente solo del color, pulsar un cluster amplía a su zona (o acerca al punto si es área cero) y parámetros inválidos devuelven HTTP 400 (y 401 sin sesión).
- [ ] **RF-9:** Verificado con pruebas automatizadas que el filtro temporal rápido y los filtros avanzados (incluida su intersección y el aviso ante rango invertido) se envían al servidor y actualizan con exactitud el contador global visible y las agrupaciones.
- [ ] **RF-10:** Verificado con pruebas automatizadas que mover el mapa o cambiar filtros cancela la consulta en vuelo anterior sin mostrar error al usuario.
- [ ] **RF-13 a RF-16:** Verificado con pruebas automatizadas que los iconos por estado reutilizan la misma instancia y que cambios ajenos a la cartografía (avisos o carga de detalle) no redibujan el mapa ni recalculan sus colecciones.
- [ ] **RF-17 a RF-19:** Verificado con pruebas automatizadas y prueba manual que el popup de incidencias muestra únicamente estado, categoría (si existe), título y «Ver detalle completo» (sin descripción), que al pulsarlo se abre la ficha completa y se cierra el popup, y que el marcador temporal conserva su propio popup.
- [ ] **RF-20 y RF-21:** Verificado que durante el alta el marcador temporal nunca se agrupa, y que tras crear la incidencia y actualizar el mapa desde el servicio se integra en el comportamiento normal.
- [ ] **RF-22 y NFR-5:** Verificado mediante análisis del artefacto compilado que el módulo de generación de informes en PDF no está incluido en el paquete inicial de la ruta del mapa.
- [ ] **NFR-1 a NFR-4:** Medidos y registrados (antes y después, usando el preset «Todas» para 4.500 activas e incluyendo calibración de celdas sobre Málaga dentro del techo de ≤ 1.000 nodos DOM) en `docs/rendimiento/experimento-4-baseline-frontend.md`.
- [ ] Suites de backend (`mvn clean test`), frontend (`npm test`, `npm run test:coverage`) y linter (`npm run lint`) en verde sin regresiones.

## Decisiones de clarificación

- **Agrupación en servidor en lugar de cliente:** dado que `015` establece paginación obligatoria por área visible (`size ≤ 100`), agrupar en cliente al alejar sobre toda Málaga obligaría a lanzar decenas de peticiones secuenciales con latencia de varios segundos. La agrupación geográfica se resuelve en el servidor en una única consulta acotada por cuadrícula proporcional al zoom (máximo 144 celdas), sin requerir librería externa de clustering en el navegador.
- **Umbral de activación y comportamiento al hacer zoom:** con `≤ 50` incidencias en el área visible se muestran marcadores individuales a cualquier zoom; con `> 50` se sigue agrupando con casillas cada vez más finas mientras pueda hacerse más zoom (`zoom < 19`), y al alcanzar el zoom máximo del mapa (`zoom >= 19`) se muestran hasta 100 marcadores individuales (con aviso discreto si existiesen más de 100 en ese mismo punto).
- **Filtros temporales y contador de cabecera:** el filtro rápido de fechas del mapa se envía al servidor (intersecándolo con las fechas de la barra avanzada si ambas están activas; si el rango queda invertido se muestran 0 resultados con aviso de rango inválido). El contador de cabecera y el componente de filtro temporal muestran el total filtrado devuelto por el servidor (`totalElements`, «X incidencias visibles») en una única consulta.
- **Prioridad representada en cada agrupación:** se muestra la **prioridad más alta** presente en el grupo (`CRITICAL > HIGH > MEDIUM > LOW`, con `MEDIUM` por defecto si falta), siempre junto al contador numérico total y solo en grupos de 2 o más incidencias.
- **Contenido del popup ligero:** se consolida lo ya programado para marcadores de incidencias (**estado**, **categoría** si existe, **título** y **«Ver detalle completo»**, sin descripción larga), añadiendo el cierre del popup al abrir la ficha completa y excluyendo de esta restricción al marcador temporal de ubicación.
- **Marcador temporal de ubicación:** permanece siempre fuera de cualquier agrupación durante el flujo de alta; una vez creada la incidencia y recargado el mapa desde el servicio, pasa a agruparse normalmente.
- **Sondeo de notificaciones y `docs/SWDD/`:** ambos quedan fuera de `012`; sí se actualiza `constitution/roadmap.md` al cerrar la feature.
- **Entorno de medición y techo DOM:** se adopta el entorno de referencia de `docs/rendimiento/experimento-4-baseline-frontend.md` (con el filtro temporal en «Todas» para medir 4.500 activas), manteniendo el techo firme de `≤ 1.000` nodos DOM y calibrando la cuadrícula dentro de ese techo.

## Dudas abiertas

_Ninguna pendiente: todas las aclaraciones de la entrevista y de la revisión `/sdd-clarify` han sido resueltas._
