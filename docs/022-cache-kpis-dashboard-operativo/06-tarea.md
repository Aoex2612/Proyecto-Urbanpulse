# Tarea 06 — Pruebas automatizadas, aislamiento de integracion y regresion

## Resumen de cambios

Se completaron y ampliaron las pruebas automatizadas de la Feature 022 (Cache de KPIs del Dashboard Operativo) en el backend:

1. **`Backend/src/test/java/org/bulbaseros/service/cache/OperationalDashboardKpisCacheKeyTest.java`**
   - Se añadieron casos para prefijo solo (`"distrito "`, `"DISTRITO   "` -> `null`).
   - Se añadieron casos para normalización de categoría (`trim`, minúsculas, `""` y `"   "` -> `null`).
   - Se mantienen verificaciones de tildes, espacios, husos horarios (`+02:00` vs `Z` vs `-03:00`), ámbito `"GLOBAL"` y aislamiento `"TECH:<id>"` anulando `departmentPublicId` y `unassignedDepartment`.

2. **`Backend/src/test/java/org/bulbaseros/service/cache/OperationalDashboardKpisCacheTest.java`**
   - Se añadieron pruebas con `CaffeineCacheManager` para hits/misses.
   - Expiración determinista a exactamente 60 s con `Ticker` simulado (`AtomicLong`): hit a los 59 s y miss/recálculo a los 60 s (`RF-11`).
   - Expulsión controlada con `maxSize=2` al insertar 3 entradas (`cleanUp()`, `estimatedSize() <= 2`, `evictionCount() >= 1`, `RF-5`).
   - Comportamiento con caché desactivada (`NoOpCacheManager`, `RF-19`).
   - Fallback seguro ante valores `<= 0` en `OperationalDashboardCacheProperties` (`0` y negativos -> `60L` y `500L`, `RF-20`).
   - Fallback transparente ante `RuntimeException` en `get`, `put` y `clear` (`RF-18`).

3. **`Backend/src/test/java/org/bulbaseros/service/OperationalDashboardServiceTest.java`**
   - Exclusión de texto libre no vacío (`"farola"`) frente a texto de solo espacios (`"   "`, `"\t "`) (`RF-4`).
   - Compartición del ámbito global entre `OPERATOR` y `ADMIN` (`RF-7`).
   - Aislamiento estricto entre dos `TECHNICIAN` distintos (`tech-a` y `tech-b`) (`RF-8`).
   - Reutilización de la misma entrada cuando un `TECHNICIAN` envía `departmentPublicId` y `unassignedDepartment=true` (`RF-9`).
   - Validación de que rango de fechas invertido (400) y usuario vacío/inexistente (403) no interactúan con la caché (`RF-10`).

4. **`Backend/src/test/java/org/bulbaseros/service/cache/OperationalDashboardCacheInvalidationTest.java`** *(nuevo)*
   - Verifica la llamada a `evictAfterCommit()` en:
     - `IncidentService`: `createIncident`, `updateIncidentStatus`.
     - `IncidentTriageService`: `updatePriority`, `validateIncident`, `rejectIncident`, `reevaluateIncident`, `startIntervention`, `resolveIncident`, `closeIncident`, `reopenIncident`.
     - `AssignmentService`: `assignDepartmentsAndTechnicians`, `deactivateAssignments`, `deactivateAllActiveAssignments`.
     - `CitizenReportService`: `unlinkReport` (y comprueba que `confirmReport` **no** invalida).

5. **`Backend/src/test/java/org/bulbaseros/service/cache/OperationalDashboardCacheSpringIntegrationTest.java`** *(nuevo)*
   - Contexto Spring Boot real con H2 y Actuator:
     - Dos lecturas consecutivas producen `hit`; tras `createIncident` en transacción confirmada (`TransactionTemplate`), la caché se invalida y la siguiente lectura refleja el incremento (`RF-12`, `RF-17`).
     - Si la transacción hace rollback por `RuntimeException`, los KPIs posteriores siguen siendo coherentes con el estado persistido (`RF-17`).
     - Verifica en `MeterRegistry` exactamente una serie para `cache.gets` (`result=hit` y `result=miss` como `FunctionCounter`), `cache.evictions` (`FunctionCounter`) y `cache.size` (`Gauge`) con `tag("cache", "operationalDashboardKpis")` sin doble registro (`RF-21`).

6. **`Backend/src/test/java/org/bulbaseros/integration/OperationalDashboardPostgresIntegrationTest.java`**
   - Se inyectó `OperationalDashboardKpisCache` (`@Autowired(required = false)`) y se añadió `@BeforeEach void clearDashboardKpisCache()` para limpiar la caché antes de cada test.

7. **Corrección detectada por los nuevos tests en `Backend/src/main/java/org/bulbaseros/specification/IncidentSpecifications.java`**
   - En `canonicalDistrictKey`, el regex `^distrito\\s+` no eliminaba el prefijo cuando venía solo (`"distrito "`) porque `normalizeDistrictName` ya había aplicado `trim()`. Se ajustó a `^distrito(?:\\s+|$)` para devolver `null` cuando solo se indica `"distrito"`.

8. **Revisión de `Backend/src/test/resources/application.properties`**
   - Se mantiene la caché habilitada para permitir la verificación en el test de integración Spring/H2 con Actuator.

## Resultado de `mvn -f Backend/pom.xml clean test`

- **Estado:** `BUILD SUCCESS`
- **Tests run:** `916`
- **Failures:** `0`
- **Errors:** `0`
- **Skipped:** `3` (tests con `@EnabledIfPostgresAvailable` sin PostgreSQL local levantado)
- **Tiempo total:** `01:04 min`

## Cobertura JaCoCo (clases relevantes)

| Clase | Instrucciones | Ramas | Líneas |
| --- | --- | --- | --- |
| `OperationalDashboardCacheConfig` | 51 / 51 (100,0%) | 2 / 2 (100,0%) | 18 / 18 (100,0%) |
| `OperationalDashboardCacheConfig$CacheErrorHandler` | 83 / 87 (95,4%) | 4 / 8 (50,0%) | 17 / 17 (100,0%) |
| `OperationalDashboardCacheProperties` | 40 / 40 (100,0%) | 4 / 4 (100,0%) | 13 / 13 (100,0%) |
| `OperationalDashboardKpisCache` | 116 / 117 (99,1%) | 8 / 10 (80,0%) | 36 / 37 (97,3%) |
| `OperationalDashboardKpisCache$TransactionSynchronization` | 10 / 10 (100,0%) | — | 3 / 3 (100,0%) |
| `OperationalDashboardKpisCacheKey` | 100 / 102 (98,0%) | 19 / 20 (95,0%) | 14 / 14 (100,0%) |
| `IncidentSpecifications` | 511 / 514 (99,4%) | 39 / 44 (88,6%) | 91 / 92 (98,9%) |
| `OperationalDashboardService` | 1226 / 1282 (95,6%) | 164 / 232 (70,7%) | 230 / 245 (93,9%) |

## Incidencias encontradas y resueltas

- En la primera compilación de `OperationalDashboardCacheInvalidationTest`, se usó un método inexistente `toIncidentStatusResponse` en `StatusChangeMapper` y la constante inexistente `CitizenReportReviewStatus.AUTO_LINKED` (la real es `PENDING`). Ambos corregidos.
- En la primera ejecución, `OperationalDashboardKpisCacheKeyTest` detectó que `IncidentSpecifications.canonicalDistrictKey("distrito ")` devolvía `"distrito"` en vez de `null`. Corregido con `^distrito(?:\\s+|$)`.
- En la primera ejecución, `OperationalDashboardCacheSpringIntegrationTest` buscaba `cache.gets` y `cache.evictions` con `.counters()` cuando Micrometer/Caffeine los registra como `FunctionCounter`. Actualizado a `.functionCounters()`.
