# 022 — Caché de KPIs del dashboard operativo — Plan

_Cómo se implementa lo descrito en `spec.md`. Respeta `constitution/` y formaliza la decisión arquitectónica en [ADR-023](../../docs/ADR/ADR-023-cache-kpis-dashboard-operativo-caffeine.md)._

## Enfoque

Se incorpora una capa de caché en memoria local basada en **Spring Cache + Caffeine** dedicada exclusivamente a los indicadores generales (KPIs) del Dashboard Operativo (`OperationalDashboardService.getOperationalKpis`), gestionada tras la abstracción `CacheManager` de Spring y un componente especializado (`OperationalDashboardKpisCache`).

El flujo de lectura valida primero el rango de fechas y resuelve el ámbito del usuario (`CallerScope`) antes de tocar la caché, garantizando que:
1. Las peticiones no autenticadas, no autorizadas o con rango de fechas inválido nunca consulten ni escriban en caché (`RF-10`).
2. `OPERATOR` y `ADMIN` compartan el ámbito `"GLOBAL"`, mientras que cada `TECHNICIAN` quede aislado bajo `"TECH:<technicianId>"` ignorando filtros de departamento (`RF-7`, `RF-8`, `RF-9`).
3. Las consultas con búsqueda de texto libre no vacío omitan la caché (`RF-4`), y el resto construya una clave canónica normalizada (`OperationalDashboardKpisCacheKey`) que unifique espacios, mayúsculas/minúsculas y nombres equivalentes de distrito (`RF-1`, `RF-2`, `RF-3`).
4. Cualquier excepción de caché o su desactivación por configuración ejecuten cálculo directo transparente sin devolver error al cliente (`RF-18`, `RF-19`).

La frescura combina una caducidad automática configurable de **60 segundos** (`expireAfterWrite`, `RF-11`) con **invalidación tras commit transaccional** (`TransactionSynchronizationManager.afterCommit`, `RF-12` a `RF-17`) invocada desde los métodos core de los cuatro servicios que mutan incidencias o sus asignaciones (`IncidentService`, `IncidentTriageService`, `AssignmentService` y `CitizenReportService`). Las estadísticas de Caffeine (`recordStats()`) son recogidas automáticamente por Spring Boot Actuator / Micrometer (`CacheMetricsRegistrar`) para publicar métricas en `/actuator/prometheus` sin doble registro (`RF-21`).

### Interfaz de usuario
- **Sin cambios en el frontend:** De acuerdo con `RF-6` y la sección *Fuera de alcance* de `spec.md`, el contrato JSON de `OperationalDashboardKpisResponseV2` y la interfaz del Dashboard Operativo permanecen inalterados y 100% retrocompatibles.

## Implementación

1. **Dependencias y configuración externalizada (`RF-5`, `RF-11`, `RF-19`, `RF-20`, `RF-21`)**
   - `Backend/pom.xml`: añadir `org.springframework.boot:spring-boot-starter-cache` y `com.github.ben-manes.caffeine:caffeine` (versiones gestionadas por `spring-boot-starter-parent:3.4.3`).
   - `Backend/src/main/resources/application.properties` y `.env.example`: añadir propiedades configurables 12-Factor con valores por defecto seguros:
     - `app.cache.operational-dashboard.enabled=${OPERATIONAL_DASHBOARD_CACHE_ENABLED:true}`
     - `app.cache.operational-dashboard.ttl-seconds=${OPERATIONAL_DASHBOARD_CACHE_TTL_SECONDS:60}`
     - `app.cache.operational-dashboard.max-size=${OPERATIONAL_DASHBOARD_CACHE_MAX_SIZE:500}`
   - `Backend/src/main/java/org/bulbaseros/config/OperationalDashboardCacheProperties.java` *(nuevo)*: clase `@ConfigurationProperties(prefix = "app.cache.operational-dashboard")` con Javadoc, `enabled` (`true`), `ttlSeconds` (`60`) y `maxSize` (`500`), y métodos de resolución segura (`resolveTtlSeconds()`, `resolveMaxSize()`) que sustituyen cualquier valor `<= 0` por su valor por defecto registrando `WARN` (`RF-20`).

2. **Configuración de Spring Cache, Caffeine, resiliencia y métricas Micrometer (`RF-5`, `RF-11`, `RF-18`, `RF-19`, `RF-20`, `RF-21`)**
   - `Backend/src/main/java/org/bulbaseros/config/OperationalDashboardCacheConfig.java` *(nuevo, con Javadoc completo)*:
     - Habilita `@EnableCaching` y `@EnableConfigurationProperties(OperationalDashboardCacheProperties.class)`.
     - Define constante `OPERATIONAL_DASHBOARD_KPIS_CACHE = "operationalDashboardKpis"`.
     - Expone bean `Ticker` por defecto (`Ticker.systemTicker()`, sobrescribible en tests para simular caducidad de 60 s de forma determinista).
     - Construye el `CacheManager`: si `enabled == true`, crea un `CaffeineCacheManager` con la caché pre-registrada `operationalDashboardKpis` (`setCacheNames(List.of(OPERATIONAL_DASHBOARD_KPIS_CACHE))`) usando `Caffeine.newBuilder().maximumSize(properties.resolveMaxSize()).expireAfterWrite(Duration.ofSeconds(properties.resolveTtlSeconds())).recordStats().ticker(ticker)`. Al estar pre-registrada en `CaffeineCacheManager` con `recordStats()`, la autoconfiguración de Spring Boot Actuator (`CacheMetricsRegistrar`) la enlaza automáticamente con `MeterRegistry` una única vez sin doble registro, exponiendo `cache_gets_total` (`hit`/`miss`), `cache_evictions_total` y `cache_size` en `/actuator/prometheus` (`RF-21`); si `enabled == false`, devuelve un `NoOpCacheManager` (`RF-19`).
     - Implementa `CachingConfigurer#errorHandler()` devolviendo un `CacheErrorHandler` tolerante a fallos que registra `WARN` y nunca propaga excepciones al cliente (`RF-18`).

3. **Clave canónica normalizada y componente de caché/invalidación (`RF-1`..`RF-11`, `RF-17`..`RF-19`)**
   - `Backend/src/main/java/org/bulbaseros/specification/IncidentSpecifications.java`: exponer método estático reutilizable `canonicalDistrictKey(String district)` (misma normalización de espacios, minúsculas, diacríticos y prefijo `"distrito "` que ya usa `hasDistrict`) para que la clave de caché coincida exactamente con la semántica de filtrado SQL (`RF-3`).
   - `Backend/src/main/java/org/bulbaseros/service/cache/OperationalDashboardKpisCacheKey.java` *(nuevo)*: `record` inmutable con método fábrica `from(CallerScope scope, String category, OffsetDateTime start, OffsetDateTime end, EstadoIncidencia status, String district, PrioridadIncidencia priority, UUID departmentPublicId, boolean unassignedDepartment)`:
     - `scopeKey`: `"TECH:" + scope.technicianId()` si `scope.technician()`; `"GLOBAL"` en caso contrario (`RF-7`, `RF-8`).
     - Para `TECHNICIAN`, fuerza `departmentPublicId = null` y `unassignedDepartment = false` (`RF-9`).
     - Normaliza `category` (`trim().toLowerCase(Locale.ROOT)`, vacío → `null`), `district` (vía `IncidentSpecifications.canonicalDistrictKey`) y convierte `start`/`end` a `Instant` para equivalencia entre zonas horarias (`RF-3`).
   - `Backend/src/main/java/org/bulbaseros/service/cache/OperationalDashboardKpisCache.java` *(nuevo)*:
     - `getOrCompute(OperationalDashboardKpisCacheKey key, Supplier<OperationalDashboardKpisResponseV2> loader)`: si `cache == null || cache instanceof NoOpCache`, ejecuta `loader.get()` directamente (`RF-19`). En caso contrario, delega en la carga atómica nativa **`cache.get(key, Callable)`** para evitar cálculos duplicados ante *misses* concurrentes sobre la misma clave (*thundering herd*, `RF-22`). Si se captura `Cache.ValueRetrievalException`, desenvuelve y relanza la excepción original del `loader` sin almacenarla ni bloquear intentos posteriores (`RF-23`); ante cualquier otra `RuntimeException` interna de caché registra `WARN` y devuelve el valor ya cargado (si el `loader` llegó a ejecutarse) o ejecuta `loader.get()` (`RF-18`).
     - `evictAfterCommit()`: si existe sincronización transaccional activa (`TransactionSynchronizationManager.isSynchronizationActive()`), registra un `TransactionSynchronization#afterCommit` que llama a `evictNow()` (evitando invalidaciones prematuras y garantizando coherencia si la transacción hace rollback, `RF-17`); si no hay transacción activa, invoca `evictNow()` directamente.
     - `evictNow()`: limpia la caché (`cache.clear()`) capturando cualquier fallo con log `WARN` (`RF-18`).

4. **Integración de lectura cacheada en el Dashboard Operativo (`RF-1`..`RF-10`)**
   - `Backend/src/main/java/org/bulbaseros/service/OperationalDashboardService.java`:
     - Inyectar `OperationalDashboardKpisCache` de forma opcional (`@Autowired(required = false)`, manteniendo retrocompatibilidad con constructores usados en tests existentes).
     - En `getOperationalKpis(...)`:
       1. Ejecutar `validateDateRange(start, end)` y `resolveCallerScope(userEmail)` **antes** de interactuar con la caché (`RF-10`).
       2. Si `text != null && !text.trim().isEmpty()` o la caché no está inyectada, ejecutar `computeOperationalKpis(...)` directamente (`RF-4`).
       3. Si el texto libre es nulo o solo espacios, construir `OperationalDashboardKpisCacheKey.from(...)` y delegar en `kpisCache.getOrCompute(key, () -> computeOperationalKpis(...))` (`RF-1`, `RF-2`, `RF-3`, `RF-6`).
     - Extraer el cálculo actual intacto a un método privado `computeOperationalKpis(...)` sin alterar ninguna regla de negocio ni el DTO devuelto (`RF-6`).

5. **Invalidación tras commit en todos los flujos de escritura de incidencias (`RF-12`..`RF-17`)**
   - Inyectar `OperationalDashboardKpisCache` con `@Autowired(required = false)` (preservando constructores existentes para no romper pruebas unitarias previas) e invocar `evictAfterCommit()` **exclusivamente en los métodos core** (evitando registros duplicados de sincronización cuando los métodos `*V2` delegan en los core):
     - `Backend/src/main/java/org/bulbaseros/service/IncidentService.java`: en `createIncident(...)` (`RF-12`, delegada por `createIncidentV2`) y `updateIncidentStatus(...)` (`RF-13`, delegada por `updateIncidentStatusV2`).
     - `Backend/src/main/java/org/bulbaseros/service/IncidentTriageService.java`: en `updatePriority(...)` (`RF-14`), `validateIncident(...)`, `rejectIncident(...)` (delegada también por `markIncidentAsDuplicateV2`), `reevaluateIncident(...)`, `startIntervention(...)` (delegada por `startWorkV2`), `resolveIncident(...)`, `closeIncident(...)` y `reopenIncident(...)` (`RF-13`, delegadas por todos los métodos `*V2`).
     - `Backend/src/main/java/org/bulbaseros/service/AssignmentService.java`: en `assignDepartmentsAndTechnicians(...)`, `deactivateAssignments(...)` y `deactivateAllActiveAssignments(...)` (`RF-15`, delegadas por `*V2`).
     - `Backend/src/main/java/org/bulbaseros/service/CitizenReportService.java`: en `unlinkReport(...)` (`RF-16`; `confirmReport` no altera ninguno de los seis KPIs).

6. **Aislamiento de tests de integración existentes y documentación técnica**
   - `Backend/src/test/java/org/bulbaseros/integration/OperationalDashboardPostgresIntegrationTest.java`: limpiar la caché (`operationalDashboardKpisCache.evictNow()`) en `@BeforeEach` para evitar contaminación entre tests `@SpringBootTest` + `@Transactional` que insertan datos directamente vía repositorios JPA.
   - ADR creado: [docs/ADR/ADR-023-cache-kpis-dashboard-operativo-caffeine.md](../../docs/ADR/ADR-023-cache-kpis-dashboard-operativo-caffeine.md).
   - Notas de tarea en `docs/022-cache-kpis-dashboard-operativo/` y validación manual/automática en `qa-note.md` durante las fases de implementación y validación.

## Decisiones

- **Spring Cache + Caffeine frente a Redis** ([ADR-023](../../docs/ADR/ADR-023-cache-kpis-dashboard-operativo-caffeine.md)) — Se elige Caffeine tras la abstracción `CacheManager` de Spring por ser una instancia única del Backend Core con recursos ajustados en AWS Free Tier, evitar red/serialización y ofrecer métricas Micrometer inmediatas; se descarta Redis en esta fase por añadir un contenedor y complejidad operativa sin beneficio en instancia única, manteniendo la puerta abierta a migrar vía `CacheManager`.
- **Uso programático de `CacheManager` tras validación y resolución de `CallerScope` frente a `@Cacheable` sobre `getOperationalKpis`** — Se descarta `@Cacheable` directo porque intercepta el método antes de ejecutar `validateDateRange` y `resolveCallerScope`, lo que obligaría a usar `userEmail` como clave (impidiendo compartir caché entre `OPERATOR` y `ADMIN`, violando `RF-7`) y consultaría caché antes de validar parámetros o permisos (violando `RF-10`). El componente `OperationalDashboardKpisCache` resuelve ambos problemas limpiamente y simplifica los tests.
- **Invalidación global de la caché de KPIs mediante `afterCommit` frente a invalidación selectiva por filtro o `@CacheEvict` inmediato** — Un cambio en una incidencia puede afectar simultáneamente a múltiples combinaciones de filtros (vista global, por distrito, categoría, prioridad, estado o técnico asignado); calcular qué claves invalidar sería frágil y propenso a datos obsoletos. Limpiar la caché completa de KPIs (`clear()`) en `afterCommit` garantiza consistencia exacta, evita efectos en caso de rollback (`RF-17`) y resulta instantáneo en Caffeine.
- **Exclusión de consultas con texto libre frente a cacheo de texto libre** — Las búsquedas de texto libre tienen muy alta cardinalidad y bajísima probabilidad de reutilización, por lo que expulsarían entradas útiles con filtros estructurados; las consultas con texto libre (no blanco) se ejecutan directamente sobre el origen de datos (`RF-4`).
- **Normalización canónica compartida de distrito y fechas en `Instant`** — Reutilizar la normalización de `IncidentSpecifications` evita entradas duplicadas para variantes equivalentes como `"Distrito Centro"`, `" Centro "` y `"centro"`, y convertir `OffsetDateTime` a `Instant` unifica equivalencias entre husos horarios (`RF-3`).
- **Carga atómica con `cache.get(key, Callable)` y consistencia eventual de 60 s (revisión PR #137, `RF-22`, `RF-23`)** — Para evitar *thundering herd* ante múltiples *misses* concurrentes sobre la misma clave (relevante en pruebas de carga `k6`), se sustituye la secuencia `get` → `loader` → `put` por `cache.get(key, Callable)`. Se descarta añadir generación global + `ReentrantReadWriteLock` + *single-flight* manual y se acepta consistencia eventual acotada al TTL de 60 s, priorizando simplicidad y coherencia con el desfase temporal ya admitido por los KPIs.

## Riesgos

- **Rotura de constructores en tests unitarios existentes de `IncidentService`, `IncidentTriageService`, `AssignmentService`, `CitizenReportService` y `OperationalDashboardService`** — Mitigación: inyectar `OperationalDashboardKpisCache` con `@Autowired(required = false)` manteniendo los constructores heredados intactos (o delegando a `null` / no-op cuando no se inyecta).
- **Fuga de datos RBAC por clave mal formada para `TECHNICIAN`** — Mitigación: construir la clave siempre a partir del `CallerScope` ya resuelto (nunca desde parámetros del cliente), forzar `departmentPublicId = null` y `unassignedDepartment = false` cuando `scope.technician()` es `true`, y cubrirlo con tests específicos de aislamiento (`OPERATOR` vs `ADMIN` vs `TECHNICIAN A` vs `TECHNICIAN B`).
- **Doble registro o ausencia de métricas Micrometer en `/actuator/prometheus`** — Mitigación: pre-registrar `operationalDashboardKpis` en `CaffeineCacheManager` con `recordStats()` dejando que `CacheMetricsRegistrar` de Spring Boot Actuator realice el enlace único, y comprobar explícitamente en test de contexto Spring Boot real con `MeterRegistry` que existen `cache.gets` (`result=hit/miss`), `cache.evictions` y `cache.size` una sola vez sin duplicados.
- **Contaminación entre tests `@SpringBootTest` que escriben directamente con repositorios JPA** — Mitigación: limpiar la caché en `@BeforeEach` en `OperationalDashboardPostgresIntegrationTest` y en los nuevos tests de integración Spring/H2.
- **Sincronizaciones `afterCommit` duplicadas entre métodos V1 y V2** — Mitigación: invocar `evictAfterCommit()` únicamente en los métodos core V1 donde delegan los `*V2`.
- **Valores inválidos (`<= 0`) en variables de entorno de caché** — Mitigación: `OperationalDashboardCacheProperties.resolveTtlSeconds()` y `resolveMaxSize()` aplican fallback automático a `60` y `500` registrando `WARN` (`RF-20`).
- **Pruebas lentas o frágiles por expiración de 60 segundos** — Mitigación: inyectar un `Ticker` configurable en `OperationalDashboardCacheConfig` y usar un `FakeTicker` en tests para avanzar 60 segundos en 0 ms de tiempo real.
- **Invalidación perdida si una escritura se revierte o se ejecuta fuera de transacción** — Mitigación: `evictAfterCommit()` comprueba `TransactionSynchronizationManager.isSynchronizationActive()` para diferir al `afterCommit` en transacciones reales (no ejecutándose en rollback) y ejecutar inmediatamente cuando no hay transacción activa.

## Estrategia de tests
- **Tests unitarios de clave canónica (`OperationalDashboardKpisCacheKeyTest`):** normalización de espacios/mayúsculas/tildes/prefijo `"distrito "`, equivalencia de `OffsetDateTime` en distinto offset, ámbito `"GLOBAL"` para `OPERATOR`/`ADMIN`, aislamiento `"TECH:<id>"` e ignorado de departamento para `TECHNICIAN`.
- **Tests unitarios del motor de caché, configuración y resiliencia (`OperationalDashboardKpisCacheTest`):**
  - Acierto/fallo de búsqueda (`RF-1`, `RF-2`), caducidad exacta tras 60 s con `Ticker` simulado (`RF-11`), expulsión al superar `maxSize` (`RF-5`), desactivación con `NoOpCacheManager` (`RF-19`), fallback seguro a 60 s / 500 entradas ante valores `<= 0` (`RF-20`), fallback transparente ante `RuntimeException` en `get(key, Callable)` (antes y después de ejecutar el `loader`) y `clear` (`RF-18`), coalescencia de *misses* concurrentes con 4 hilos y `CountDownLatch` (*thundering herd*, `RF-22`) y propagación/recuperación ante excepción del `loader` (`RF-23`).
- **Tests unitarios en `OperationalDashboardServiceTest`:**
  - Dos llamadas consecutivas con filtros equivalentes solo invocan `incidenciaRepository.findAll` una vez (`RF-1`, `RF-2`, `RF-3`).
  - `OPERATOR` y `ADMIN` comparten entrada; `TECHNICIAN A` y `TECHNICIAN B` tienen entradas aisladas y el técnico que envía `departmentPublicId` reutiliza su entrada sin departamento (`RF-7`, `RF-8`, `RF-9`).
  - Consulta con texto libre no vacío omite caché; texto de solo espacios sí usa caché (`RF-4`).
  - Rango de fechas invertido (400) y usuario inexistente/vacío (403) no tocan la caché (`RF-10`).
- **Tests de invalidación, rollback y métricas Actuator en contexto Spring/H2 (`OperationalDashboardCacheInvalidationTest`):**
  - Verificar la invocación de invalidación en los cuatro servicios de escritura (`createIncident`, `updateIncidentStatus`, triaje incluyendo `startIntervention` y `rejectIncident`/`markIncidentAsDuplicateV2`, asignaciones y `unlinkReport`, `RF-12`..`RF-16`).
  - Verificar en contexto Spring Boot real con H2 y Actuator: (a) una escritura confirmada invalida la caché y la siguiente lectura recalcula los KPIs actualizados; (b) una escritura que lanza excepción y hace rollback **no** deja datos inconsistentes (`RF-17`); (c) `MeterRegistry` expone exactamente una serie de `cache.gets` (`hit`/`miss`), `cache.evictions` y `cache.size` para `operationalDashboardKpis` sin doble registro (`RF-21`).
- **Aislamiento y regresión completa:** limpiar la caché en `@BeforeEach` de `OperationalDashboardPostgresIntegrationTest` y ejecutar `cd Backend && mvn clean test` para confirmar que toda la suite existente + nueva pasa en verde con cobertura JaCoCo.
