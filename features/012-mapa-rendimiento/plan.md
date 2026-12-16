# 012 — Rendimiento del mapa de incidencias — Plan

_Cómo se implementa lo descrito en `spec.md` (replanificada y clarificada el 2026-12-16). Respeta estrictamente la `constitution/` y las decisiones registradas en `docs/ADR/`._

## Enfoque

Para resolver simultáneamente el cuello de botella de **red/latencia** (evitar ~45 peticiones secuenciales por paginación obligatoria al alejar el mapa sobre Málaga) y el cuello de botella de **renderizado/DOM en el navegador**, la implementación combina **agrupación geográfica en servidor por cuadrícula determinista (`ADR-11`)** con **optimizaciones puras en el cliente** (sin instalar librerías de clustering de terceros):

1. **Backend — Agrupación en servidor por cuadrícula (`ADR-11`):** nuevo endpoint aditivo `GET /api/v2/incidents/map/clusters` (protegido por `/api/v2/incidents/** -> authenticated()` en `SecurityConfig`) que mantiene intacto `GET /api/v2/incidents/map` (`015`). Reutiliza `IncidentSpecifications` (todos los filtros + RBAC + rango temporal) en una consulta JPA Criteria estándar sobre `Incidencia.latitude`/`longitude` (`Double`), compatible con PostgreSQL 16 y H2:
   - `totalElements <= 50` (a cualquier zoom) → devuelve marcadores individuales (`mode = "MARKERS"`, ≤ 50).
   - `totalElements > 50` y `zoom < 19` → agrupa en SQL por cuadrícula determinista basada en `zoom` (`FLOOR(coord / cellSize)`, cota máxima `12×12` = 144 celdas) devolviendo clusters (`count >= 2`) con contador, prioridad máxima y `bounds`, y las celdas aisladas (`count == 1`) como marcadores individuales en una única consulta por lote (`findAllById`).
   - `totalElements > 50` y `zoom >= 19` (zoom máximo estándar de OpenStreetMap) → devuelve ventana acotada de hasta 100 marcadores individuales más recientes (`truncated = totalElements > 100`, cumpliendo `DD-013`).
2. **Frontend — Rendimiento cliente, integración con clusters y carga diferida:**
   - Caché de módulo para `L.divIcon` de estados y marcador temporal (`RF-13`), y caché acotada (máx. 200 entradas FIFO) para iconos de clusters.
   - Unificación del flujo de carga de `MapPage` contra `/api/v2/incidents/map/clusters`, enviando el área visible, el `zoom` y todos los filtros (incluyendo la intersección del rango temporal de `MapDateFilter` con `IncidentFilterBar`, con validación de rango invertido) con *debounce* de 300 ms y cancelación real vía `AbortController` (`RF-9`, `RF-10`).
   - Simplificación del contador de cabecera y `MapDateFilter` para mostrar directamente `totalElements` («X incidencias visibles») desde la única petición al servidor.
   - Aislamiento de `IncidentsMap` con `React.memo`, `useMemo` y `useCallback` en todas las props (`RF-14`, `RF-15`).
   - Renderizado de clusters recibidos del servidor con contador, símbolo + clase de prioridad máxima + `aria-label`, `fitBounds` al pulsar (o `flyTo` si `min == max`), aviso discreto si `truncated === true`, marcador temporal siempre independiente y pequeño despliegue radial para marcadores individuales con coordenadas idénticas (`RF-3` a `RF-8`, `RF-20`, `RF-21`).
   - Consolidación del popup ligero de incidencias con cierre automático vía `map.closePopup()` al abrir `IncidentDetailModal` (`RF-16` a `RF-19`).
   - Carga diferida por ruta (`React.lazy` + `Suspense`) en `App.jsx` para excluir `jspdf` del paquete inicial de `/map` (`RF-22`, `NFR-5`).

Quedan explícitamente fuera de este plan `NotificationBell.jsx`, la creación de documentos `DD-NNN` en `docs/SWDD/` y cualquier ruptura de los contratos existentes de `013` y `015`. Al cierre se actualiza `constitution/roadmap.md`.

## Implementación

_Pasos técnicos concretos, en orden. Cada paso indica los archivos afectados, las funciones/clases a crear o modificar y los requisitos que cubre._

### 1. Backend — DTOs, proyección y mapper de agrupaciones (`RF-1`, `RF-4`, `RF-5`, `RF-6`, `RF-11`, `NFR-7`)

Siguiendo `AGENTS.md` (Lombok en DTOs y mappers dedicados en `org.bulbaseros.mappers`, sin exponer entidades JPA en controladores):

- `Backend/src/main/java/org/bulbaseros/dto/v2/MapClusterResponseV2.java` (nuevo, `@Data @Builder @NoArgsConstructor @AllArgsConstructor`):
  - Campos: `latitude` (centroide redondeado), `longitude` (centroide redondeado), `count` (`long`, siempre ≥ 2), `maxPriority` (`String`: `CRITICAL`, `HIGH`, `MEDIUM`, `LOW`), `minLat`, `maxLat`, `minLng`, `maxLng` (caja geográfica para `fitBounds`).
- `Backend/src/main/java/org/bulbaseros/dto/v2/IncidentMapClustersResponseV2.java` (nuevo, `@Data @Builder @NoArgsConstructor @AllArgsConstructor`):
  - Campos: `mode` (`"CLUSTERS"` o `"MARKERS"`), `totalElements` (`long`), `clusters` (`List<MapClusterResponseV2>`), `incidents` (`List<IncidentMapResponseV2>`), `truncated` (`boolean`, `true` solo si en `zoom >= 19` superó el tope acotado de 100).
- `Backend/src/main/java/org/bulbaseros/repository/MapClusterCellProjection.java` (nuevo record de proyección interna):
  - Campos compatibles con `Double`/`Long`/`Integer` devueltos por Hibernate 6 sobre `Incidencia.latitude`/`longitude` (`Double`): `long count`, `double avgLat`, `double avgLng`, `double minLat`, `double maxLat`, `double minLng`, `double maxLng`, `int maxPriorityRank`, `Long singleIncidentId`.
- `Backend/src/main/java/org/bulbaseros/mappers/IncidentMapClusterMapperV2.java` (nuevo `@Component` con Javadoc completo):
  - `toClusterDto(MapClusterCellProjection cell)` — convierte `maxPriorityRank` (`4 -> CRITICAL`, `3 -> HIGH`, `2 -> MEDIUM`, `1 -> LOW`, por defecto `MEDIUM`), redondea coordenadas con `IncidentMapCompactCodec.roundCoordinate` y construye `MapClusterResponseV2`.
  - `toClustersResponse(String mode, long totalElements, List<MapClusterCellProjection> clusterCells, List<Incidencia> singleIncidents, boolean truncated)` — delega en `IncidentMapMapperV2.toDtoList(singleIncidents)` (sin PII ni N+1) y en `toClusterDto(...)` para construir `IncidentMapClustersResponseV2`.

### 2. Backend — Consulta agregada por cuadrícula compatible con PostgreSQL y H2 (`RF-1`, `RF-4`, `RF-6`, `RF-9`, `NFR-1`, `NFR-6`, `NFR-7`)

- `Backend/src/main/java/org/bulbaseros/repository/IncidenciaRepositoryCustom.java` (nueva interfaz) y `Backend/src/main/java/org/bulbaseros/repository/IncidenciaRepositoryCustomImpl.java` (nueva implementación con `EntityManager` y `CriteriaBuilder`):
  - `List<MapClusterCellProjection> findMapClusters(Specification<Incidencia> spec, double cellLatSize, double cellLngSize)`:
    - Reutiliza directamente `spec.toPredicate(root, query, cb)` (aplica el 100 % de `bboxAndActive` + `IncidentSpecifications.build(criteria)` sin duplicar lógica ni añadir `JOIN`s).
    - Clasifica cada incidencia en su casilla mediante `FLOOR` estándar sobre `Double` (`Incidencia.latitude` y `Incidencia.longitude` ya verificados como `Double`):
      - `latBucket = cb.function("floor", Double.class, cb.quot(root.get("latitude"), cellLatSize))`
      - `lngBucket = cb.function("floor", Double.class, cb.quot(root.get("longitude"), cellLngSize))`
    - Calcula ranking numérico de prioridad con `cb.selectCase(root.get("priority"))`: `CRITICAL -> 4`, `HIGH -> 3`, `MEDIUM -> 2`, `LOW -> 1`, `otherwise -> 2` (`Casos límite`: prioridad nula cuenta como `MEDIUM`).
    - Proyecta en una sola `CriteriaQuery<Tuple>`: `cb.count(root)`, `cb.avg(latitude)`, `cb.avg(longitude)`, `cb.min(latitude)`, `cb.max(latitude)`, `cb.min(longitude)`, `cb.max(longitude)`, `cb.max(priorityRank)`, `cb.min(id)` agrupado por `(latBucket, lngBucket)`.
    - Normaliza los tipos numéricos del `Tuple` vía `Number` (`longValue()`, `doubleValue()`, `intValue()`) para blindar diferencias menores entre H2 y PostgreSQL.
- `Backend/src/main/java/org/bulbaseros/repository/IncidenciaRepository.java`:
  - Extender también `IncidenciaRepositoryCustom`.

### 3. Backend — Servicio `getMapClustersV2` y endpoint `GET /api/v2/incidents/map/clusters` (`RF-1` a `RF-12`, `NFR-1`, `NFR-4`, `NFR-6`, `NFR-7`)

- `Backend/src/main/java/org/bulbaseros/service/IncidentService.java`:
  - Constantes de configuración: `MAP_CLUSTER_THRESHOLD = 50`, `MAP_MAX_CLUSTER_ZOOM = 19`, `MAP_MARKERS_HARD_LIMIT = 100`, `MAP_MAX_GRID_DIVISIONS = 12`, `MAP_MIN_ZOOM = 0`, `MAP_MAX_ALLOWED_ZOOM = 22`, `MAP_DEFAULT_ZOOM = 13`.
  - Nuevo método `@Transactional(readOnly = true) public IncidentMapClustersResponseV2 getMapClustersV2(Double minLat, Double maxLat, Double minLng, Double maxLng, Integer zoom, String text, String category, OffsetDateTime start, OffsetDateTime end, EstadoIncidencia status, String district, PrioridadIncidencia priority, UUID departmentPublicId, boolean unassignedDepartment, String userEmail)`:
    1. Reutiliza la validación geográfica de `015` (4 coordenadas obligatorias, `[-90, 90]`, `[-180, 180]`, `min <= max`) y valida `zoom` en `[0, 22]` (por defecto `13`), lanzando `ResponseStatusException(HttpStatus.BAD_REQUEST, ...)` si algún parámetro es inválido (`RF-12`).
    2. Si `start != null && end != null && start.isAfter(end)` → devuelve respuesta vacía (`mode = "MARKERS"`, `totalElements = 0`, listas vacías) sin error 500 (`Casos límite`).
    3. Construye `criteria = buildSearchCriteria(...)` con `hasInternalAccess(userEmail)` y `spec = buildActiveMapBboxSpec(minLat, maxLat, minLng, maxLng).and(IncidentSpecifications.build(criteria))` (`RF-9`, `RF-11`).
    4. Si `criteria == null` → devuelve respuesta vacía.
    5. Ejecuta `long totalElements = incidenciaRepository.count(spec)`.
    6. Si `totalElements == 0` → devuelve respuesta vacía (`Casos límite`).
    7. Si `totalElements <= MAP_CLUSTER_THRESHOLD` → consulta `incidenciaRepository.findAll(spec, PageRequest.of(0, MAP_CLUSTER_THRESHOLD, stableSort))` y devuelve `mode = "MARKERS"`, `truncated = false` (`RF-2`).
    8. Si `resolvedZoom >= MAP_MAX_CLUSTER_ZOOM` (`zoom >= 19`, zoom máximo de OpenStreetMap) → consulta `incidenciaRepository.findAll(spec, PageRequest.of(0, MAP_MARKERS_HARD_LIMIT, stableSort))` y devuelve `mode = "MARKERS"` con `truncated = totalElements > MAP_MARKERS_HARD_LIMIT` (`RF-3`, cumplimiento de `DD-013`).
    9. En otro caso (`totalElements > 50` y `resolvedZoom < 19`):
       - Calcula el tamaño de casilla por nivel de zoom: `zoomStep = 180.0 / Math.pow(2.0, resolvedZoom + 1.0)`.
       - Aplica la cota defensiva de rejilla: `cellLatSize = Math.max(zoomStep, (maxLat - minLat) / MAP_MAX_GRID_DIVISIONS)` y `cellLngSize = Math.max(zoomStep, (maxLng - minLng) / MAP_MAX_GRID_DIVISIONS)` (máximo 144 celdas por respuesta, `RF-1`, `NFR-4`, `Casos límite`).
       - Ejecuta `findMapClusters(spec, cellLatSize, cellLngSize)`.
       - Separa celdas con `count >= 2` (clusters) y celdas con `count == 1` (recopila `singleIncidentId` y carga todas en una sola consulta `incidenciaRepository.findAllById(singleIds)`) (`RF-4`, `NFR-7`).
       - Construye la respuesta mediante `incidentMapClusterMapperV2.toClustersResponse("CLUSTERS", totalElements, multiCells, singleIncidents, false)` (`NFR-6`).
- `Backend/src/main/java/org/bulbaseros/controller/v2/IncidentControllerV2.java`:
  - Añadir `@GetMapping("/map/clusters")` (antes de `/{id}`) aceptando `minLat`, `maxLat`, `minLng`, `maxLng`, `zoom` y los mismos filtros opcionales de `/map`, delegando en `incidentService.getMapClustersV2(...)`.
  - Mantener sin cambios `GET /api/v2/incidents/map` (`015`).
- `Backend/src/main/java/org/bulbaseros/config/SecurityConfig.java`:
  - Ya verificado que `.requestMatchers("/api/incidents/**", "/api/v1/incidents/**", "/api/v2/incidents/**").authenticated()` cubre `/api/v2/incidents/map/clusters` (exige JWT → HTTP 401 sin sesión, 200 autenticado); cubrirlo explícitamente en pruebas de controlador.

### 4. Frontend — Caché de iconos y utilidades puras de fechas y agrupaciones (`RF-4` a `RF-7`, `RF-9`, `RF-13`, `RF-14`, `Casos límite`)

- `frontend/src/utils/leafletIcons.js`:
  - Añadir caché a nivel de módulo (`coloredMarkerIconCache = new Map()`) en `createColoredMarkerIcon(color = '#3182CE')` y `clearColoredMarkerIconCache()` para pruebas (`RF-13`).
  - Documentar con JSDoc la inmutabilidad de las instancias compartidas.
- `frontend/src/components/Map/mapConstants.js`:
  - Confirmar que `getIncidentMarkerIcon(status)` siempre devuelve la misma referencia (`===`) por estado y exportar `SELECTED_LOCATION_MARKER_COLOR = '#aa3bff'` y `MAP_MAX_ZOOM = 19`.
- `frontend/src/utils/dateUtils.js`:
  - Añadir `resolveDateFilterBounds(dateFilter, referenceDate = new Date())` que transforma `{ preset, startDate, endDate }` (`today`, `week`, `month`, `custom`, `all`) en `{ start, end }` en formato ISO 8601 UTC consistente (inicio de día a `00:00:00.000Z` / fin de día a `23:59:59.999Z` para fechas `YYYY-MM-DD`, y ventanas exactas relativas para `today`/`week`/`month`) (`RF-9`).
  - Añadir `combineDateRanges(quickRange, advancedRange)` que calcula la intersección `[max(start), min(end)]` y devuelve `{ start, end, isInvalidRange }` (`isInvalidRange: true` si `start > end`, evitando lanzar petición fallida o error 500) (`Casos límite`).
  - Mantener `filterIncidentsByDate` intacto por compatibilidad.
- `frontend/src/components/Map/mapClusterUtils.js` (nuevo módulo puro y testeable):
  - `CLUSTER_ICON_CACHE_LIMIT = 200` (caché acotada FIFO en `Map` con `clearClusterIconCache()` para evitar crecimiento indefinido en sesiones largas).
  - `filterValidMapIncidents(incidents)` — descarta incidencias sin coordenadas numéricas finitas (`RF-14`, `Casos límite`).
  - `filterValidMapClusters(clusters)` — descarta clusters malformados o con `count < 2` (`RF-4`, `RF-14`).
  - `getClusterPriorityMeta(priority)` — devuelve `{ priority, label, symbol, className }` (`CRITICAL` → `!` / `Crítica`, `HIGH` → `▲` / `Alta`, `MEDIUM` → `●` / `Media`, `LOW` → `▼` / `Baja`, con fallback `MEDIUM`) (`RF-6`, `RF-7`).
  - `createClusterMarkerIcon(count, maxPriority)` — construye y almacena en la caché acotada (máx. 200 entradas) el `L.divIcon` de agrupación con contador centrado, distintivo visual no dependiente solo del color y `aria-label` descriptivo (`RF-5`, `RF-6`, `RF-7`).
  - `spreadCoincidentMarkers(incidents)` — cuando 2+ marcadores individuales comparten exactamente las mismas coordenadas (redondeadas a 6 decimales), devuelve posiciones visuales levemente desplazadas en círculo (~0.00004°, ~4 m) sin mutar el objeto `incident` original (`Casos límite`).

### 5. Frontend — Servicio HTTP con `AbortController` y orquestación en `MapPage` (`RF-1`, `RF-9`, `RF-10`, `RF-15`, `RF-16`, `RF-20`, `RF-21`, `NFR-6`)

- `frontend/src/services/incidentService.js`:
  - Añadir `getMapClusters(params = {}, options = {})` llamando a `GET /api/v2/incidents/map/clusters` con `{ params: cleanedParams, signal: options.signal }` para soportar cancelación nativa con `AbortController` (`RF-1`, `RF-10`).
  - Mantener `getMapIncidents` intacto por compatibilidad.
- `frontend/src/pages/MapPage.jsx`:
  - Sustituir el estado de solo límites (`mapBounds`) por `mapViewport = { ...DEFAULT_MAP_BOUNDS, zoom: DEFAULT_MAP_ZOOM }` actualizado por `handleViewportChange` con *debounce* de 300 ms (evitando disparar petición duplicada si el viewport recibido tras `invalidateSize` coincide con el anterior dentro de tolerancia, y limpiando el timeout al desmontar).
  - Unificar la carga inicial, los filtros multicriterio (`IncidentFilterBar`) y el filtro temporal rápido (`MapDateFilter`) en un único efecto:
    - Combina las fechas con `combineDateRanges(resolveDateFilterBounds(dateFilter), { start: multiFilterCriteria.startDate, end: multiFilterCriteria.endDate })`.
    - Si `isInvalidRange === true`: vacía `clusters`/`incidents`, fija `totalElements = 0` y muestra aviso controlado de rango de fechas inválido sin llamar al servidor (`Casos límite`).
    - Si el rango es válido: **aborta el `AbortController` previo**, lanza `incidentService.getMapClusters(params, { signal })` (`RF-9`, `RF-10`) e ignora silenciosamente los errores de cancelación (`ERR_CANCELED` / `CanceledError` / `AbortError`) (`Casos límite`).
  - Almacenar `{ clusters, incidents, totalElements, truncated }` (decodificando cada incidencia de `incidents` con `decodeMapIncident`).
  - Actualizar el contador de cabecera y las props de `MapDateFilter` (`totalCount={totalElements}`, `filteredCount={totalElements}`) para mostrar de forma limpia «`totalElements` incidencias visibles» desde la única consulta al servidor.
  - Estabilizar con `useCallback` todas las props pasadas a `<IncidentsMap>`: `handleViewportChange`, `handleLocationSelected`, `handleSelectIncident` (delegando en `loadIncidentDetail`) y `handleFocusConsumed` (reemplazando la arrow inline actual) (`RF-15`).
  - En `handleIncidentCreated`: limpiar `selectedLocation`, cerrar el modal, fijar `focusCoords` y disparar recarga desde el servicio (`refreshToken`) para integrar la nueva incidencia en la vista agrupada/individual (`RF-20`, `RF-21`).

### 6. Frontend — Componente `IncidentsMap`, popup ligero, aviso de límite y `React.memo` (`RF-3` a `RF-8`, `RF-14` a `RF-20`, `NFR-4`, `NFR-6`)

- `frontend/src/components/Map/IncidentsMap.jsx`:
  - Configurar `maxZoom={MAP_MAX_ZOOM}` (`19`) en `MapContainer`/`TileLayer` y aceptar props `clusters = []`, `totalElements = 0`, `truncated = false`, `onViewportChange` (manteniendo soporte de `onBoundsChange` si alguna prueba lo pasa).
  - En `MapEventsHandler`: emitir `{ minLat, maxLat, minLng, maxLng, zoom: map.getZoom() }` en `moveend` y `zoomend`.
  - Calcular `validIncidents` (`useMemo` con `filterValidMapIncidents` + `spreadCoincidentMarkers`) y `validClusters` (`useMemo` con `filterValidMapClusters`) (`RF-14`).
  - Mostrar aviso discreto cuando `truncated === true` (`role="status"` / `aria-live="polite"`): «Mostrando 100 de {totalElements} incidencias en esta zona; aplica filtros para acotar» (`RF-3`, `Casos límite`).
  - Mostrar el banner de «sin incidencias» únicamente cuando `validIncidents.length === 0 && validClusters.length === 0 && !isSelectingLocation`.
  - Renderizar cada cluster en `validClusters` como un `<Marker>` ligero con `icon={createClusterMarkerIcon(cluster.count, cluster.maxPriority)}` y manejador `click` que ejecuta:
    - `map.fitBounds([[cluster.minLat, cluster.minLng], [cluster.maxLat, cluster.maxLng]], { padding: [48, 48], maxZoom: MAP_MAX_ZOOM })` cuando los límites definen un área no nula (`RF-8`), o
    - `map.flyTo([cluster.latitude, cluster.longitude], MAP_MAX_ZOOM)` cuando todas las incidencias del cluster comparten exactamente el mismo punto (`minLat === maxLat && minLng === maxLng`, `Casos límite`).
  - Renderizar cada incidencia individual de `validIncidents` con `getIncidentMarkerIcon(incident.status)` (cacheado) y popup ligero consolidado: **estado**, **categoría** (si existe), **título** y botón **«Ver detalle completo»** (eliminando el bloque residual de `description`) (`RF-17`).
  - Al pulsar «Ver detalle completo», invocar `map.closePopup()` (`RF-19`) y `onSelectIncident?.(incident)` (`RF-16`, `RF-18`).
  - Añadir subcomponente vigilante `MapPopupGuard` que cierre el popup abierto mediante `map.closePopup()` si la incidencia cuyo popup estaba abierto desaparece de `validIncidents` tras mover el mapa o filtrar (`Casos límite`).
  - Mantener el `<Marker>` de `selectedLocation` (con su propio popup informativo) completamente independiente de `validClusters` y `validIncidents` (`RF-17`, `RF-20`).
  - Exportar `IncidentsMap` envuelto en `React.memo` (`RF-15`).
- `frontend/src/components/Map/Map.css`:
  - Añadir estilos de `.incident-cluster-icon` y variantes por prioridad (`.cluster-priority-critical`, `.cluster-priority-high`, `.cluster-priority-medium`, `.cluster-priority-low`) con alto contraste, contador centrado y símbolo/borde diferenciador por prioridad (`RF-5`, `RF-6`, `RF-7`), más el aviso discreto `.map-truncated-banner`.

### 7. Frontend — Carga diferida por ruta (`RF-22`, `NFR-5`)

- `frontend/src/App.jsx`:
  - Convertir las importaciones de páginas (`HomePage`, `MapPage`, `MyIncidentsPage`, `OperatorPanelPage`, `AnalyticsPage`, `LoginPage`, `RegisterPage`) a `React.lazy(() => import('./pages/...'))`.
  - Envolver `<Routes>` en `<Suspense fallback={<div className="route-loading" role="status" aria-live="polite">Cargando vista...</div>}>`, manteniendo intactos `ProtectedRoute`, `RoleGuard` y redirecciones.
- `frontend/src/App.test.jsx`:
  - Adaptar las aserciones de rutas a `await screen.findByTestId(...)` y añadir prueba del fallback accesible `role="status"`.

### 8. Medición, calibración en Málaga y cierre documental (`NFR-1` a `NFR-7`)

- Verificar con `npm run build` que `jspdf` / `jspdf-autotable` / `html2canvas` no aparecen en el chunk inicial ni en el chunk de `MapPage` (`NFR-5`).
- Prerrequisito operativo: levantar Docker/PostgreSQL con el dataset sembrado de 5.000 incidencias (4.500 activas) y seleccionar el preset **`ALL` («Todas»)** en `MapDateFilter` (ya que el mapa arranca en `'week'` por defecto) para medir el catálogo completo sobre Málaga:
  - Backend: payload (< 50 KB), p95 (< 300 ms), 1 petición y sentencias SQL constantes sin N+1 de `GET /api/v2/incidents/map/clusters` (`NFR-1`, `NFR-7`).
  - Frontend: nodos DOM (≤ 1.000, techo firme), FPS (60 fps) y bloqueos (≤ 100 ms) en el entorno de referencia de `docs/rendimiento/experimento-4-baseline-frontend.md`, calibrando `zoomStep` / `MAP_MAX_GRID_DIVISIONS` dentro del techo si procede y registrando Antes / Después en `experimento-4-baseline-frontend.md` y en este plan.
- Actualizar `constitution/roadmap.md` al cerrar la feature `012`.

## Decisiones

- **Agrupación geográfica en servidor por cuadrícula determinista (`ADR-11`) en lugar de `react-leaflet-cluster` en cliente** — Con la paginación obligatoria de `015` (`size ≤ 100`), agrupar en cliente al ver toda Málaga requeriría ~45 peticiones HTTP secuenciales (varios segundos de latencia). Agrupar en servidor reduce la vista completa de Málaga a **1 sola petición** (~10 KB, < 50 ms) y elimina además la necesidad de añadir librerías externas de clustering en `frontend/package.json`. `MapPage` consumirá siempre `/api/v2/incidents/map/clusters`; `GET /api/v2/incidents/map` se conserva intacto en esta entrega por compatibilidad con `015` y queda marcado como candidato a deprecación/retirada en una iteración futura.
- **Mantener clustering hasta el zoom máximo del mapa (`zoom < 19`)** — Mientras el usuario pueda seguir haciendo zoom y existan `> 50` incidencias en pantalla, se siguen generando agrupaciones cada vez más finas; solo si en el zoom máximo (`zoom >= 19`) todavía hay `> 50` incidencias en ese punto se devuelven marcadores individuales acotados a `100` con aviso discreto (cumpliendo `DD-013` sin truncar prematuramente).
- **Cuadrícula determinista dependiente del `zoom` con cota máxima (`MAP_MAX_GRID_DIVISIONS = 12`)** — Usar `FLOOR(coord / step)` con `step = 180 / 2^(zoom + 1)` evita que las agrupaciones «salten» al arrastrar el mapa; aplicar `max(zoomStep, span / 12)` garantiza un máximo de 144 celdas por respuesta y el techo firme de `≤ 1.000` nodos DOM (`NFR-4`).
- **JPA Criteria API con `FLOOR` estándar sobre `Double` en lugar de PostGIS** — Respeta `constitution/tech-stack.md`, reutiliza `IncidentSpecifications.build(criteria)` (cero duplicación de filtros RBAC) y funciona igual en PostgreSQL 16 y en H2 (con test H2 obligatorio en CI).
- **Resolución de celdas de 1 sola incidencia con `findAllById` por lote** — Cumple estrictamente `RF-4` (nunca mostrar clusters de 1 incidencia) manteniendo un número constante de consultas SQL (sin N+1, `NFR-7`).
- **Filtro temporal rápido (`MapDateFilter`) enviado al servidor e intersecado con `IncidentFilterBar`, con contador unificado (`totalElements`)** — Garantiza contadores exactos en 1 sola consulta sin lanzar un segundo `COUNT` sin filtro temporal.
- **Caché acotada FIFO (200 entradas) para iconos de cluster y caché por color para marcadores** — Reutiliza `L.divIcon` evitando crecimiento sin límite de memoria en sesiones prolongadas.
- **Cancelación de peticiones en vuelo con `AbortController` + debounce de 300 ms** — Evita acumular consultas en el backend al mover o hacer zoom repetidamente (`RF-10`).
- **Despliegue radial ligero en cliente para coordenadas idénticas** — Permite seleccionar cada incidencia individual cuando comparten exactamente la misma lat/lng sin requerir `leaflet.markercluster`.
- **Exclusión de `NotificationBell.jsx` y `docs/SWDD/`** — Acotado fuera de `012` por decisión explícita en la spec aprobada.

## Línea base (Antes / Objetivo)

Medición de partida tomada de `docs/rendimiento/experimento-4-baseline-frontend.md` (§6.2, §6.3 y §9.5) y del comportamiento real tras `015` + `PR #110`. Tras la implementación se registrará la columna «Después» (usando el preset `ALL` para 4.500 activas).

| Métrica | Antes (medido / observado tras 015) | Objetivo (Spec 012) | Después (medido 2026-12-16) | Fuente |
| :--- | ---: | ---: | ---: | :--- |
| Peticiones HTTP al cargar Málaga completa (4.500 activas) | 45 peticiones secuenciales (`/map?page=0..44`) | **1 petición** (`/map/clusters`) | **1 petición** | Network / API |
| Payload del mapa con 4.500 activas alejado | ~933 KB (sumando 45 páginas) | **< 50 KB** sin comprimir | **3.253 bytes (~3,18 KiB)** | API local |
| Latencia p95 del mapa alejado (local, 4.500 activas) | Varios segundos (45 viajes secuenciales) | **< 300 ms** | **143,0 ms** (mediana **39,1 ms**) | 7 reps local |
| Agrupaciones máximas por respuesta | Sin agrupación (4.500 marcadores) | **≤ 144 celdas** | **22 clusters** (zoom 13) | API `/map/clusters` |
| JS de entrada principal | 1.063,46 kB (329,77 kB gzip) | ≤ 600 kB y sin `jspdf` en el chunk inicial | **313,74 kB (102,10 kB gzip)** | `npm run build` |
| `jspdf` en chunk inicial / ruta `/map` | Sí (122 referencias en `index-*.js`) | No (chunk bajo demanda en `/analytics`) | **No (`0` refs)** | `npm run build` |
| Instancias de `L.divIcon` por render | 1 nueva por marcador y render | 1 instancia compartida por estado/color | **1 instancia compartida** | `leafletIcons.test.js` |
| Cobertura de `IncidentsMap.jsx` | 0 % (sin test directo) | ≥ 70 % | **96,10 %** sentencias | `npm run test:coverage` |
| Cobertura global de sentencias frontend | 83,31 % | Sin regresión > 1 p.p. | **86,67 %** | `npm run test:coverage` |
| Marcadores/clusters DOM en `/map` alejado (4.500 activas) | ~4.500 marcadores + popups | **≤ 1.000** (techo firme) | **48 elementos** (47 clusters + 1 pin) | Navegador (`/browser`) |

## Riesgos

- **Riesgo: sintaxis o tipos de `cb.function("floor", ...)` difieran entre Hibernate 6 + H2 y Hibernate 6 + PostgreSQL 16.** Mitigación: normalizar la extracción del `Tuple` vía `Number`, exigir un test de integración real en **H2** (que siempre corre en CI sin Docker) y complementar con `@EnabledIfPostgresAvailable` contra PostgreSQL real.
- **Riesgo: discrepancias de zona horaria (local frente a UTC) al convertir los presets de `MapDateFilter` en `start`/`end`.** Mitigación: centralizar la conversión a ISO 8601 UTC en `resolveDateFilterBounds` / `combineDateRanges` y cubrir bordes de medianoche e intersecciones en `dateUtils.test.js`.
- **Riesgo: doble petición inicial si `DEFAULT_MAP_BOUNDS` difiere del rectángulo real tras `MapResizeController.invalidateSize()`.** Mitigación: aplicar debounce de 300 ms con `AbortController` y comparar tolerancia de viewport en `handleViewportChange` para no relanzar peticiones equivalentes.
- **Riesgo: errores de cancelación de `AbortController` (`ERR_CANCELED`) se muestren como alerta roja en `MapPage`.** Mitigación: filtrar explícitamente errores de cancelación de Axios/AbortController sin alterar `error` ni `loading`.
- **Riesgo: regresión de pruebas de `ADR-14` (ausencia de PII tras filtrar) al migrar `MapPage.test.jsx` de `getMapIncidents` a `getMapClusters`.** Mitigación: conservar explícitamente en `MapPage.test.jsx` las aserciones de ausencia de `citizenEmail`, `description` y colecciones sobre el flujo filtrado de `getMapClusters`.
- **Riesgo: `React.memo` en `IncidentsMap` quede anulado por alguna prop inestable en `MapPage`.** Mitigación: memoizar todos los callbacks y objetos pasados a `IncidentsMap` y verificar con test de conteo de renders que un cambio de `toastMessage` no re-renderiza `IncidentsMap`.
- **Riesgo: `React.lazy` rompa los tests síncronos existentes en `App.test.jsx`.** Mitigación: actualizar `App.test.jsx` a `findByTestId` y verificar `npm test` y `npm run lint` en verde.

## Estrategia de tests

### Backend (JUnit 5, Mockito, MockMvc, H2 obligatorio y PostgreSQL)
- **Unitarios de mapper (`IncidentMapClusterMapperV2Test`):**
  - Mapeo correcto de `maxPriorityRank` (`4 -> CRITICAL`, `3 -> HIGH`, `2 -> MEDIUM`, `1 -> LOW`, desconocido -> `MEDIUM`), redondeo de coordenadas y ausencia total de `citizenEmail`, `description` y colecciones (`RF-5`, `RF-6`, `RF-11`, `NFR-7`).
- **Integración obligatoria en H2 (`IncidenciaMapClusterRepositoryTest`) + `@EnabledIfPostgresAvailable`:**
  - Ejecución real de `IncidenciaRepositoryCustomImpl.findMapClusters` con `FLOOR` en `GROUP BY` sobre H2 (corre siempre en `mvn test` sin Docker) y sobre PostgreSQL cuando esté disponible: múltiples celdas, prioridad nula (→ `MEDIUM`), filtros temporales (`start`/`end`), filtros por categoría y suma exacta de contadores (`RF-1`, `RF-6`, `RF-9`, `NFR-6`, `NFR-7`).
- **Unitarios de servicio (`IncidentMapClustersServiceTest`):**
  - Validación de coordenadas y `zoom` fuera de `[0, 22]` → HTTP 400 (`RF-12`).
  - Rango invertido `start > end` → respuesta vacía sin error 500 (`Casos límite`).
  - `totalElements == 0` → respuesta vacía (`Casos límite`).
  - `totalElements <= 50` → `mode = "MARKERS"` con todos los marcadores individuales a cualquier zoom (`RF-2`).
  - `totalElements > 50` y `zoom < 19` → `mode = "CLUSTERS"`, celdas `count >= 2` en `clusters[]`, celdas `count == 1` cargadas en 1 lote `findAllById` en `incidents[]`, máximo 144 celdas y `sum(clusters.count) + incidents.size() == totalElements` (`RF-1`, `RF-4`, `NFR-4`, `NFR-6`, `NFR-7`).
  - `zoom >= 19` y `totalElements > 50` → `mode = "MARKERS"` acotado a 100 elementos con `truncated = totalElements > 100` (`RF-3`).
  - Protección RBAC: filtros internos (`status`, `priority`, `departmentId`) ignorados para `CITIZEN` y aplicados para `OPERATOR`/`ADMIN` (`RF-9`).
  - Cota defensiva de rejilla ante *Bounding Box* gigantesco con zoom alto (`Casos límite`).
- **Controlador y seguridad (`IncidentControllerV2Test`):**
  - `GET /api/v2/incidents/map/clusters` devuelve 200 con JSON esperado, 400 ante parámetros inválidos, 401 sin autenticación (verificando `SecurityConfig`) y mantiene intactos todos los tests de `GET /api/v2/incidents/map` (`RF-1`, `RF-12`).

### Frontend (Vitest + Testing Library)
- **Unitarios de caché de iconos (`frontend/src/utils/leafletIcons.test.js`):**
  - Identidad estricta (`toBe`) en llamadas repetidas a `createColoredMarkerIcon` y `getIncidentMarkerIcon` por estado (`RF-13`).
- **Unitarios de fechas (`frontend/src/utils/dateUtils.test.js`):**
  - `resolveDateFilterBounds` (UTC consistente para `all`, `today`, `week`, `month`, `custom`) y `combineDateRanges` (intersección y detección de `isInvalidRange` cuando `start > end`) (`RF-9`, `Casos límite`).
- **Unitarios de utilidades de cluster (`frontend/src/components/Map/mapClusterUtils.test.js`):**
  - `filterValidMapIncidents`, `filterValidMapClusters` (descarta `count < 2`), `getClusterPriorityMeta` (símbolo + clase + etiqueta, fallback `MEDIUM`), `createClusterMarkerIcon` (contador, símbolo no dependiente solo del color, `aria-label` y límite FIFO de 200 entradas) y `spreadCoincidentMarkers` (desplaza coordenadas idénticas sin mutar objetos) (`RF-4` a `RF-7`, `RF-14`, `Casos límite`).
- **Componente `IncidentsMap` (`frontend/src/components/Map/IncidentsMap.test.jsx` — cobertura ≥ 70 %):**
  - Renderizado de clusters con contador, prioridad máxima, `fitBounds` al pulsar (y `flyTo` al zoom máximo si el cluster es área cero) (`RF-5` a `RF-8`, `Casos límite`).
  - Renderizado de marcadores individuales con popup ligero (estado, categoría si existe, título, botón «Ver detalle completo», sin descripción) y llamada a `map.closePopup()` + `onSelectIncident` al pulsar (`RF-16` a `RF-19`).
  - Cierre de popup si el marcador desaparece tras actualizar datos (`Casos límite`).
  - Aviso discreto cuando `truncated === true` (`RF-3`, `Casos límite`).
  - Marcador temporal `selectedLocation` siempre independiente con su propio popup (`RF-17`, `RF-20`).
  - Emisión de `{ minLat, maxLat, minLng, maxLng, zoom }` en `moveend`/`zoomend`.
- **Integración de `MapPage` y servicio (`MapPage.test.jsx`, `incidentService.test.js`):**
  - `getMapClusters` envía límites, `zoom`, filtros RBAC, fechas combinadas y `signal` de `AbortController` (`RF-9`, `RF-10`).
  - Cancelación en vuelo silenciosa sin alerta de error (`RF-10`), aviso ante rango de fechas invertido (`Casos límite`) y contador simplificado con `totalElements`.
  - Preservación explícita de las pruebas de ausencia de PII (`citizenEmail`, `description`, colecciones) tras filtrar (`ADR-14`, `RF-11`).
  - Un cambio de `toastMessage` no provoca re-render de `IncidentsMap` (`RF-15`).
  - Alta de incidencia retira el marcador temporal y recarga la vista desde el servicio (`RF-20`, `RF-21`).
- **Enrutamiento lazy (`App.test.jsx`):**
  - Todos los tests RBAC en verde con `findByTestId` y verificación del fallback accesible `role="status"` (`RF-22`).
- **Verificación de build y rendimiento:**
  - `mvn clean test`, `npm run lint`, `npm test`, `npm run test:coverage`, `npm run build` (comprobar ausencia de `jspdf` en el chunk de `/map`, `NFR-5`) y registro de la medición real con 4.500 activas (preset `ALL`) en `docs/rendimiento/experimento-4-baseline-frontend.md`.

## Referencias

- `features/012-mapa-rendimiento/spec.md` (replanificada y clarificada el 2026-12-16)
- `features/015-paginacion-obligatoria-y-mapa-bbox/spec.md` y `plan.md`
- `docs/ADR/ADR-04-cartografia-interactiva-leaflet-openstreetmap.md`
- `docs/ADR/ADR-11-agrupacion-de-marcadores-en-el-mapa.md`
- `docs/ADR/ADR-12-contrato-de-lectura-de-listados-de-incidencias.md`
- `docs/ADR/ADR-13-representacion-compacta-del-mapa-y-carga-por-lote-de-ciudadanos.md`
- `docs/ADR/ADR-14-filtrado-del-mapa-sobre-el-contrato-ligero.md`
- `docs/SWDD/DD-013-evolucion-arquitectonica-requisitos-finalizacion.md`
- `docs/rendimiento/experimento-4-baseline-frontend.md`
- `docs/issue-refactor-frontend.md` (hallazgos C1, C2, C5 y C6)
