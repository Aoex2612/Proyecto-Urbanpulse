# ADR-11: Agrupación de marcadores del mapa en servidor por cuadrícula geográfica

* Estado: aceptado
* Fecha: 2026-12-16 (propuesta inicial: 2026-11-26; revisado tras la entrada en vigor de la Spec 015 y la revisión `/sdd-clarify`)
* Decisiones relacionadas: `docs/ADR/ADR-04-cartografia-interactiva-leaflet-openstreetmap.md` (cartografía interactiva con Leaflet y OpenStreetMap), `docs/ADR/ADR-12-contrato-de-lectura-de-listados-de-incidencias.md`, `docs/ADR/ADR-13-representacion-compacta-del-mapa-y-carga-por-lote-de-ciudadanos.md`, `docs/ADR/ADR-14-filtrado-del-mapa-sobre-el-contrato-ligero.md`, Spec 012 (rendimiento del mapa de incidencias), Spec 015 (paginación obligatoria y mapa por *Bounding Box*) y `docs/SWDD/DD-013-evolucion-arquitectonica-requisitos-finalizacion.md`.

## Contexto

La propuesta inicial de este ADR (2026-11-26) planteaba agrupar los marcadores únicamente en el cliente mediante `react-leaflet-cluster`. Sin embargo, tras completarse la **Spec 015** (`015-paginacion-obligatoria-y-mapa-bbox`) y el `DD-013`, el endpoint `GET /api/v2/incidents/map` impone paginación obligatoria por área visible (*Bounding Box*) con un tamaño máximo de **`size = 100`**.

Esto introduce un cuello de botella real en red y backend cuando el usuario aleja el mapa sobre toda Málaga (4.500 incidencias activas dentro del *Bounding Box*): agrupar en el navegador obligaría a descargar previamente **45 páginas HTTP secuenciales** (`page=0..44`) en cada desplazamiento o cambio de zoom, disparando la latencia a varios segundos y saturando el servidor antes siquiera de poder dibujar una agrupación.

Al mismo tiempo, `constitution/tech-stack.md` exige compatibilidad entre PostgreSQL 16 (entorno real) y H2 en modo compatibilidad PostgreSQL (tests ágiles), prohibiendo introducir tipos propietarios de base de datos (como PostGIS) sin ADR dedicado, y `DD-013` exige que ningún endpoint de lectura masiva devuelva listas sin límite.

## Opciones consideradas

* **Opción 1 (Elegida): Agrupación en servidor por cuadrícula geográfica determinista (`GET /api/v2/incidents/map/clusters`) + marcadores individuales por *Bounding Box*.**
  Una única consulta JPA Criteria (`GROUP BY FLOOR(latitude / cellLat), FLOOR(longitude / cellLng)`) sobre el mismo `Specification<Incidencia>` con RBAC de `IncidentSpecifications`, compatible con PostgreSQL y H2, acotada a un máximo de 144 celdas de cuadrícula. El cliente pinta directamente los clusters o marcadores recibidos sin instalar librerías de clustering.
* **Opción 2 (Propuesta anterior, descartada): Clustering en cliente con `react-leaflet-cluster` `^4.1.3` (`leaflet.markercluster`).**
  Resuelve el DOM pero exige descargar todas las páginas de 100 en 100 cuando el usuario aleja el mapa (45 peticiones secuenciales sobre Málaga), manteniendo una latencia inaceptable y alta carga sobre el backend.
* **Opción 3: `supercluster` en cliente.**
  Sufre exactamente el mismo problema de las 45 peticiones secuenciales impuestas por la paginación obligatoria de `015`.
* **Opción 4: Clustering en servidor con PostGIS (`ST_ClusterDBSCAN` / `ST_SnapToGrid`).**
  Introduce una extensión geográfica específica de PostgreSQL incompatible con H2 en los tests unitarios/integración rápidos y añade complejidad operativa innecesaria para el tamaño del dataset urbano de Málaga.

## Decisión tomada

Adoptamos la **Opción 1: agrupación geográfica en servidor por cuadrícula determinista** a través del nuevo endpoint aditivo `GET /api/v2/incidents/map/clusters`, manteniendo intacto y sin cambios de contrato `GET /api/v2/incidents/map` (`015`).

Reglas de diseño fijadas por esta decisión:

1. **Contrato acotado y aditivo (`GET /api/v2/incidents/map/clusters`):**
   - Protegido por la regla existente `/api/v2/incidents/** -> authenticated()` en `SecurityConfig` (HTTP 401 sin sesión).
   - Exige `minLat`, `maxLat`, `minLng`, `maxLng` (mismas validaciones que `015`, HTTP 400 si faltan o son inválidos) y `zoom` (entero `[0, 22]`, por defecto `13`, HTTP 400 si fuera de rango), aceptando todos los filtros RBAC existentes (`text`, `category`, `start`, `end`, `status`, `district`, `priority`, `departmentId`, `unassignedDepartment`).
   - Devuelve `IncidentMapClustersResponseV2` con `{ mode: "CLUSTERS" | "MARKERS", totalElements, clusters: List<MapClusterResponseV2>, incidents: List<IncidentMapResponseV2>, truncated: boolean }`, sin PII ni colecciones pesadas.
2. **Umbral de activación y comportamiento al acercar el zoom:**
   - Si `totalElements <= 50` (a cualquier zoom): `mode = "MARKERS"`, devuelve directamente los marcadores ligeros (`incidents[]`, ≤ 50 elementos) sin agrupar.
   - Si `totalElements > 50` y `zoom < 19` (el mapa aún permite acercar más): `mode = "CLUSTERS"`, sigue agrupando en base de datos mediante cuadrícula determinista con casillas cada vez más finas conforme crece el zoom.
   - Si `zoom >= 19` (zoom máximo estándar de OpenStreetMap) y `totalElements > 50`: `mode = "MARKERS"`, devuelve una ventana acotada de hasta 100 marcadores individuales más recientes (`truncated = totalElements > 100`, avisando discretamente en la UI si `truncated` es `true`), preservando el principio de `DD-013` de no devolver listas sin límite.
3. **Cuadrícula determinista y cota máxima de celdas:**
   - El tamaño de casilla base depende únicamente del `zoom` (`zoomStep = 180.0 / 2^(zoom + 1)`), clasificando cada incidencia mediante `FLOOR(latitude / cellLat)` y `FLOOR(longitude / cellLng)`. Al depender solo del `zoom`, arrastrar el mapa no hace «saltar» las fronteras de las casillas.
   - Para proteger al servidor y garantizar el techo de `≤ 1.000` nodos DOM ante combinaciones extremas de `zoom` alto y *Bounding Box* gigantesco, se aplica una cota superior de rejilla (`MAX_GRID_DIVISIONS = 12`, garantizando un máximo de 144 celdas agrupadas por respuesta).
4. **Reglas semánticas de cada celda:**
   - Celdas con `count >= 2` → se devuelven en `clusters[]` con centroide (`AVG(lat)`, `AVG(lng)`), `count`, prioridad más alta (`CRITICAL > HIGH > MEDIUM > LOW`, con `MEDIUM` por defecto si falta) y caja geográfica real (`minLat`, `maxLat`, `minLng`, `maxLng`) para hacer `fitBounds` al pulsar el grupo (o `flyTo` si `min == max`).
   - Celdas con `count == 1` → se resuelven en una única consulta por lote (`findAllById`) y se devuelven en `incidents[]` como marcadores individuales; nunca existe una agrupación de 1 sola incidencia.
5. **Sin librería externa de clustering en frontend:**
   - Se descarta añadir `react-leaflet-cluster` / `leaflet.markercluster`. Los clusters recibidos del servidor se pintan como marcadores Leaflet ligeros con `L.divIcon` personalizado en caché acotada (contador + símbolo/clase de prioridad máxima + `aria-label`).
   - Para el caso límite de varias incidencias con coordenadas exactamente idénticas al mostrarse individuales, se aplica en el cliente un pequeño desplazamiento radial determinista en pantalla sin alterar las coordenadas reales.
   - El cliente cancela consultas anteriores en vuelo mediante `AbortController` al mover el mapa, hacer zoom o cambiar filtros, y envía también el rango del filtro temporal rápido (`MapDateFilter`) intersecado con la barra avanzada como `start`/`end`.

## Razón / Por qué se tomó la decisión

* **Resuelve el cuello de botella real de red y backend:** reduce la vista alejada de Málaga de ~45 peticiones HTTP secuenciales (~933 KB, varios segundos) a **1 sola petición** (~5–15 KB, < 50 ms).
* **Resuelve igualmente el cuello de botella de DOM en el cliente:** el navegador solo renderiza unas pocas decenas de clusters en zoom alejado en lugar de 4.500 marcadores, eliminando además la necesidad de instalar y mantener una dependencia externa de clustering sobre React 19 / `react-leaflet` 5.
* **Compatible 100 % con `015`, `DD-013`, PostgreSQL y H2:** no rompe ningún endpoint existente, garantiza respuestas estrictamente acotadas, reutiliza `IncidentSpecifications` (mismo RBAC y filtros sin duplicación) y usa únicamente expresiones estándar de JPA Criteria + `FLOOR` sobre los campos `Double` de `Incidencia`, soportadas tanto en PostgreSQL 16 como en H2.
* **Contadores exactos en cualquier zoom:** al evaluar todos los filtros (incluido el rango temporal de `MapDateFilter`) en el servidor antes de agrupar, el total visible y la suma de los contadores de clusters coinciden siempre con el total filtrado real.

## Consecuencias

* **Positivo:** caída drástica de latencia, tráfico de red, carga de CPU en servidor y nodos DOM en cliente; cero dependencias nuevas en `frontend/package.json`; arquitectura lista para escalar a decenas de miles de incidencias.
* **Negativo:** introduce un nuevo endpoint read-only, dos DTOs v2 (`MapClusterResponseV2`, `IncidentMapClustersResponseV2`), un mapper dedicado (`IncidentMapClusterMapperV2`) y una consulta Criteria custom en `IncidenciaRepository`, que deben cubrirse con tests unitarios, de controlador, de integración H2 (obligatorio) y con PostgreSQL (`@EnabledIfPostgresAvailable`).
* **Neutral:** la calibración fina de la fórmula de tamaño de celda por `zoom` (`zoomStep` y `MAX_GRID_DIVISIONS`) podrá ajustarse tras la primera medición real en Málaga manteniéndose dentro del techo de 1.000 nodos DOM y registrándolo en `docs/rendimiento/experimento-4-baseline-frontend.md`. Asimismo, `GET /api/v2/incidents/map` se conserva intacto en esta entrega por compatibilidad con la Spec 015 y queda anotado como candidato a deprecación/retirada en una versión futura una vez consolidado `/api/v2/incidents/map/clusters`.
* **Seguridad y privacidad:** se mantiene el blindaje de `ADR-12`, `ADR-13` y `ADR-14`; la respuesta de clusters y marcadores aislados no incluye `citizenEmail`, `description` ni colecciones derivadas, exige autenticación JWT y respeta el control RBAC de filtros internos.
* **Accesibilidad:** cada cluster incluye contador numérico, símbolo/borde diferenciador por prioridad (no dependiente solo del color) y `aria-label` descriptivo; la armonización visual global y el modo oscuro transversal se completarán en la Spec 014.
