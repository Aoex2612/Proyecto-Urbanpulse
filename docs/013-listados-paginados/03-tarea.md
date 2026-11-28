# 013 — Tarea 03: eliminación del N+1 en el mapeo de listados

## Objetivo

Evitar que el mapeo de listados de incidencias consulte la tabla `assignments` una vez por incidencia (RF-18, RNF-5). La resolución de `activeAssignments` pasa a hacerse con una única consulta por lote, sin alterar la forma pública del DTO completo.

## Archivos modificados

- `Backend/src/main/java/org/bulbaseros/repository/TareasRepository.java`: nueva consulta `findActiveByIncidentIdsWithDetails(Collection<Long>)` con `JOIN FETCH` de `department`, `technician` y `assignedBy`, filtrando `isActive = true`.
- `Backend/src/main/java/org/bulbaseros/mappers/IncidentMapperV2.java`:
  - `toDto(Incidencia, List<Tareas>)`: usa las asignaciones precargadas; solo consulta el repositorio si no se le pasan y es una ficha puntual.
  - `toDtoList(List<Incidencia>, Map<Long, List<Tareas>>)` y `toPageResponse(Page<Incidencia>, Map<Long, List<Tareas>>)`: rutas de listado sin consultas por elemento.
  - Se conservan `toDto(Incidencia)`, `toDtoList(List<Incidencia>)` y `toPageResponse(Page<Incidencia>)` para el detalle y consumidores existentes.
- `Backend/src/main/java/org/bulbaseros/service/IncidentService.java`: nuevo helper `loadActiveAssignmentsByIncident` (una consulta, agrupación por `id` y manejo de listas vacías) aplicado en `getActiveIncidentsV2`, `getMyIncidentsV2` y ambas sobrecargas de `searchIncidentsV2`.
- `Backend/src/test/java/org/bulbaseros/mappers/IncidentMapperV2Test.java` (nuevo): 4 tests de mapeo por lote, resolución bajo demanda del detalle y metadatos de paginación.
- `Backend/src/test/java/org/bulbaseros/service/IncidentServiceTest.java`: 2 tests que verifican una sola llamada a la consulta por lote en el listado y en la búsqueda.

## Decisiones

- Se usa `JOIN FETCH` solo para relaciones `ManyToOne` (departamento, técnico, asignador), evitando multiplicar filas por colecciones.
- El mapa de asignaciones se indexa por el identificador numérico interno de la incidencia porque es la clave que ya tienen las entidades del listado; el DTO público sigue usando UUID.
- Las incidencias sin asignaciones reciben una lista vacía explícita para que el mapper no vuelva a consultar el repositorio «por si acaso».
- El detalle puntual (`GET /api/v2/incidents/{id}`) mantiene la resolución bajo demanda, ya que solo afecta a una incidencia.

## Verificación

Comando ejecutado:

```powershell
cd Backend
mvn -q "-Dtest=IncidentMapperV2Test,IncidentServiceTest,IncidentControllerV2Test,IncidentMapMapperV2Test,IncidentMapResponseV2Test" test
```

Resultado: 78 tests en verde (0 errores, 0 fallos). Incluye `IncidentMapperV2Test` (4), `IncidentServiceTest` (47), `IncidentControllerV2Test` (11), `IncidentMapMapperV2Test` (13) e `IncidentMapResponseV2Test` (3). El arranque del contexto Spring valida que la consulta JPQL es correcta en H2.

## Problemas encontrados

- El primer intento del test `toDtoList(..., null)` esperaba resolución bajo demanda, pero la ruta de listado con mapa nulo deliberadamente no consulta para evitar el N+1. Se ajustó el test: el detalle se valida con `toDto(incidencia)` y se añadió un test específico que verifica `verifyNoInteractions(tareasRepository)` en la ruta de listado.
- La medición real del número de sentencias JDBC con `pg_stat_user_tables` y Hibernate statistics queda para la tarea 09 (medición con PostgreSQL).
