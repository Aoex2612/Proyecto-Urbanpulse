# 012 — Mapa de rendimiento — Tarea 02

## Resumen de implementacion

Se ha implementado la consulta agregada por cuadricula geografica en el repositorio de incidencias (`IncidenciaRepository`), siguiendo el Paso 2 de `features/012-mapa-rendimiento/plan.md`:

- **`Backend/src/main/java/org/bulbaseros/repository/IncidenciaRepositoryCustom.java`**: interfaz personalizada que define `findMapClusters(Specification<Incidencia> spec, double cellLatSize, double cellLngSize)`.
- **`Backend/src/main/java/org/bulbaseros/repository/IncidenciaRepositoryCustomImpl.java`**: implementacion basada en `EntityManager` y JPA `CriteriaBuilder`:
  - Valida que `cellLatSize` y `cellLngSize` sean finitos y positivos (`IllegalArgumentException` en caso contrario).
  - Reutiliza `spec.toPredicate(root, query, cb)` aplicando los filtros de area visible, estado activo y `IncidentSpecifications` sin duplicar logica ni introducir `JOIN`s.
  - Agrupa en una sola `CriteriaQuery<Tuple>` por `(FLOOR(latitude / cellLatSize), FLOOR(longitude / cellLngSize))` sobre `Double`.
  - Proyecta `COUNT(root)`, `AVG(latitude/longitude)`, `MIN/MAX(latitude/longitude)`, `MAX(priorityRank)` (`CRITICAL -> 4`, `HIGH -> 3`, `MEDIUM -> 2`, `LOW -> 1`, `otherwise -> 2` para prioridades nulas) y `MIN(id)` (expuesto en `singleIncidentId` solo cuando `count == 1`), normalizando los resultados mediante `Number`.
- **`Backend/src/main/java/org/bulbaseros/repository/IncidenciaRepository.java`**: extendida con `IncidenciaRepositoryCustom`.

## Pruebas anadidas y resultados

- **`Backend/src/test/java/org/bulbaseros/repository/IncidenciaMapClusterRepositoryTest.java`** (integracion H2 con `@DataJpaTest`, ejecutada siempre en `mvn test`):
  - Agrupacion por `FLOOR` en multiples celdas y coincidencia exacta de la suma de contadores frente a `count(spec)`.
  - Resolucion de prioridad nula a rango `MEDIUM (2)`.
  - Aplicacion combinada de filtros de categoria y rango de fechas.
  - Rechazo de tamanos de celda no positivos o no finitos (`InvalidDataAccessApiUsageException` con causa `IllegalArgumentException`).
- **`Backend/src/test/java/org/bulbaseros/integration/IncidentMapClusterPostgresIntegrationTest.java`** (`@EnabledIfPostgresAvailable`):
  - Verificacion de `FLOOR` en `GROUP BY`, prioridad maxima, celda aislada (`singleIncidentId`) y suma exacta de contadores sobre PostgreSQL real cuando esta disponible.

Resultado de `mvn test "-Dtest=IncidenciaMapClusterRepositoryTest,IncidentMapClusterPostgresIntegrationTest"` en `Backend/`:
- `IncidenciaMapClusterRepositoryTest`: **4 ejecutados, 0 fallos, 0 errores, 0 omitidos**.
- `IncidentMapClusterPostgresIntegrationTest`: **1 ejecutado, 0 fallos, 0 errores, 1 omitido** (PostgreSQL no levantado en el entorno local).
- Estado final: **BUILD SUCCESS**.
