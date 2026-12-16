# 012 — Mapa de rendimiento — Tarea 03

## Resumen de implementacion

Se ha implementado el servicio `getMapClustersV2` y el endpoint REST `GET /api/v2/incidents/map/clusters`, siguiendo el Paso 3 de `features/012-mapa-rendimiento/plan.md`:

- **`Backend/src/main/java/org/bulbaseros/service/IncidentService.java`**:
  - Inyectado `IncidentMapClusterMapperV2` en el constructor `@Autowired(required = false)` con respaldo por defecto en los constructores de conveniencia.
  - Extraidos los helpers compartidos `validateMapBbox(...)` y `buildActiveMapBboxSpec(...)` reutilizados por `getActiveIncidentsMapV2` y `getMapClustersV2`.
  - Implementado `getMapClustersV2(...)` con `@Transactional(readOnly = true)`:
    - Valida las 4 coordenadas del *Bounding Box* y `zoom` en `[0, 22]` (por defecto `13`), lanzando `ResponseStatusException(HttpStatus.BAD_REQUEST, ...)` si algun parametro es invalido.
    - Controla rangos temporales invertidos (`start != null && end != null && start.isAfter(end)`) devolviendo respuesta vacia en modo `MARKERS` sin error 500.
    - Aplica RBAC mediante `hasInternalAccess(userEmail)` y `buildSearchCriteria(...)`, devolviendo respuesta vacia si `criteria == null` o `totalElements == 0`.
    - Para `totalElements <= 50` (a cualquier zoom) devuelve `mode = "MARKERS"` con los marcadores individuales ordenados establemente (`createdAt DESC, id DESC`).
    - Para `totalElements > 50` y `zoom >= 19` devuelve `mode = "MARKERS"` acotado a un maximo de `100` incidencias con `truncated = totalElements > 100`.
    - Para `totalElements > 50` y `zoom < 19` calcula `zoomStep = 180.0 / Math.pow(2.0, resolvedZoom + 1.0)` con cota defensiva `12x12` (`cellLatSize = Math.max(zoomStep, (maxLat - minLat) / 12.0)`, `cellLngSize = Math.max(zoomStep, (maxLng - minLng) / 12.0)`), consulta `findMapClusters(...)`, separa celdas con `count >= 2` (`clusters`) y carga celdas aisladas (`count == 1`) en una unica consulta `findAllById(...)`.
- **`Backend/src/main/java/org/bulbaseros/controller/v2/IncidentControllerV2.java`**:
  - Expuesto `@GetMapping("/map/clusters")` (antes de `/{id}`) con Javadoc completo, aceptando `minLat`, `maxLat`, `minLng`, `maxLng`, `zoom` y los mismos filtros opcionales de `/map`, manteniendo intacto `GET /api/v2/incidents/map` (`015`).
  - Extraido el helper `parseStatusParam(...)` para reutilizar la validacion del parametro `status` entre `/map` y `/map/clusters`.

## Pruebas anadidas y resultados

- **`Backend/src/test/java/org/bulbaseros/service/IncidentMapClustersServiceTest.java`** (unitarias con JUnit 5 + Mockito):
  - Validacion HTTP 400 ante *Bounding Box* invalido/ausente y `zoom` fuera de `[0, 22]`.
  - Rango de fechas invertido (`start > end`) y `totalElements == 0` devolviendo respuesta vacia sin consultas innecesarias.
  - Modo `MARKERS` para `<= 50` incidencias a cualquier zoom.
  - Modo `CLUSTERS` para `> 50` incidencias con `zoom < 19` sin clusters de 1 incidencia y carga en lote `findAllById`.
  - Modo `MARKERS` acotado a 100 con `truncated = true` en `zoom >= 19`.
  - Proteccion RBAC entre `CITIZEN` y `OPERATOR`.
  - Cota defensiva `12x12` (maximo 144 celdas) ante *Bounding Box* gigante con zoom alto.
- **`Backend/src/test/java/org/bulbaseros/controller/v2/IncidentControllerV2Test.java`** (MockMvc + `SecurityConfig`):
  - `GET /api/v2/incidents/map/clusters` autenticado devuelve `200` con clusters, marcadores ligeros y sin PII.
  - Parametros invalidos devuelven `400`.
  - Peticion sin autenticacion devuelve `401` (verificando `SecurityConfig`).
  - Sin regresion en `GET /api/v2/incidents/map`.

Resultado de `mvn test "-Dtest=IncidentMapClustersServiceTest,IncidentServiceTest,IncidentControllerV2Test"` en `Backend/`:
- `IncidentControllerV2Test`: **24 ejecutados, 0 fallos, 0 errores, 0 omitidos**.
- `IncidentMapClustersServiceTest`: **9 ejecutados, 0 fallos, 0 errores, 0 omitidos**.
- `IncidentServiceTest`: **56 ejecutados, 0 fallos, 0 errores, 0 omitidos**.
- Total: **89 ejecutados, 0 fallos, 0 errores, 0 omitidos** (`BUILD SUCCESS`).
