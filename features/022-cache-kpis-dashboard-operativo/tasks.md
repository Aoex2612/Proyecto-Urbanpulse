# 022 — Caché de KPIs del dashboard operativo — Tareas

_Checklist accionable derivada de `plan.md` y `spec.md` (con decisión arquitectónica en [ADR-023](../../docs/ADR/ADR-023-cache-kpis-dashboard-operativo-caffeine.md)). Tareas principales en orden de dependencia (≤ 30 min cada una); marca `[x]` al completarlas._

## [x] Tarea 01: Añadir dependencias Maven y configuración externalizada 12-Factor - RF: 5-11-19-20-21 | RNF: Control de memoria, Transparencia operativa
- [x] Añadir `spring-boot-starter-cache` y `com.github.ben-manes.caffeine:caffeine` en `Backend/pom.xml`.
- [x] Añadir las propiedades configurables `app.cache.operational-dashboard.{enabled,ttl-seconds,max-size}` en `Backend/src/main/resources/application.properties` y documentar sus variables de entorno en `.env.example`.
- [x] Crear `Backend/src/main/java/org/bulbaseros/config/OperationalDashboardCacheProperties.java` con Javadoc, valores por defecto (`enabled=true`, `ttlSeconds=60`, `maxSize=500`) y resolución segura a valores por defecto con aviso `WARN` ante valores `<= 0`.
- [x] Validar contra los criterios de aceptación de `spec.md` (`RF-5`, `RF-11`, `RF-19`, `RF-20`).

## [x] Tarea 02: Configurar Spring Cache con Caffeine, resiliencia y métricas Micrometer - depende de Tarea 01 - RF: 5-11-18-19-20-21 | RNF: Control de memoria, Transparencia operativa
- [x] Crear `Backend/src/main/java/org/bulbaseros/config/OperationalDashboardCacheConfig.java` con Javadoc completo, `@EnableCaching`, constante `OPERATIONAL_DASHBOARD_KPIS_CACHE = "operationalDashboardKpis"` y bean `Ticker` inyectable (`Ticker.systemTicker()`).
- [x] Configurar `CacheManager`: `CaffeineCacheManager` con caché pre-registrada `operationalDashboardKpis`, `maximumSize`, `expireAfterWrite`, `recordStats()` y `ticker` cuando `enabled=true` (delegando el enlace único de métricas al `CacheMetricsRegistrar` de Spring Boot Actuator sin doble registro), o `NoOpCacheManager` cuando `enabled=false`.
- [x] Implementar `CachingConfigurer#errorHandler()` con un `CacheErrorHandler` tolerante a fallos que registre `WARN` sin propagar excepciones.
- [x] Validar contra los criterios de aceptación de `spec.md` (`RF-5`, `RF-11`, `RF-18`, `RF-19`, `RF-20`, `RF-21`).

## [x] Tarea 03: Implementar clave canónica normalizada y componente `OperationalDashboardKpisCache` - depende de Tarea 02 - RF: 1-2-3-5-7-8-9-11-17-18-19 | RNF: Seguridad y confidencialidad por rol, Control de memoria, Coherencia temporal
- [x] Exponer el método reutilizable `IncidentSpecifications.canonicalDistrictKey(String)` en `Backend/src/main/java/org/bulbaseros/specification/IncidentSpecifications.java` reutilizando la normalización de espacios, minúsculas, diacríticos y prefijo `"distrito "`.
- [x] Crear `Backend/src/main/java/org/bulbaseros/service/cache/OperationalDashboardKpisCacheKey.java` con Javadoc, ámbito `"GLOBAL"` (`OPERATOR`/`ADMIN`) o `"TECH:<id>"` (`TECHNICIAN`), anulación de `departmentPublicId`/`unassignedDepartment` para `TECHNICIAN`, normalización de `category` y `district` y conversión de `start`/`end` a `Instant`.
- [x] Crear `Backend/src/main/java/org/bulbaseros/service/cache/OperationalDashboardKpisCache.java` con Javadoc, `getOrCompute(key, loader)` (con fallback transparente en caso de excepción), `evictAfterCommit()` (sincronizado con `TransactionSynchronizationManager.afterCommit` si hay transacción activa o ejecución directa en caso contrario) y `evictNow()`.
- [x] Validar contra los criterios de aceptación de `spec.md` (`RF-1`, `RF-2`, `RF-3`, `RF-7`, `RF-8`, `RF-9`, `RF-17`, `RF-18`).

## [x] Tarea 04: Integrar la lectura cacheada en `OperationalDashboardService` - depende de Tarea 03 - RF: 1-2-3-4-6-7-8-9-10 | RNF: Seguridad y confidencialidad por rol, Transparencia operativa
- [x] Inyectar `OperationalDashboardKpisCache` con `@Autowired(required = false)` en `Backend/src/main/java/org/bulbaseros/service/OperationalDashboardService.java` manteniendo compatibilidad total con los constructores existentes.
- [x] Extraer la lógica actual de cálculo a `computeOperationalKpis(...)` manteniendo intacto el contrato `OperationalDashboardKpisResponseV2`.
- [x] En `getOperationalKpis(...)`, ejecutar primero `validateDateRange(start, end)` y `resolveCallerScope(userEmail)`, omitir caché si `text` contiene caracteres distintos de espacio, y delegar el resto en `kpisCache.getOrCompute(...)`.
- [x] Validar contra los criterios de aceptación de `spec.md` (`RF-1`, `RF-2`, `RF-3`, `RF-4`, `RF-6`, `RF-7`, `RF-8`, `RF-9`, `RF-10`).

## [x] Tarea 05: Integrar invalidación `afterCommit` en todos los flujos de escritura de incidencias - depende de Tarea 03 - RF: 12-13-14-15-16-17 | RNF: Coherencia temporal, Transparencia operativa
- [x] Inyectar `OperationalDashboardKpisCache` (`@Autowired(required = false)`) e invocar `evictAfterCommit()` en los métodos core de `IncidentService` (`createIncident` y `updateIncidentStatus`, cubriendo v1 y v2 sin duplicar sincronizaciones).
- [x] Inyectar e invocar `evictAfterCommit()` en los métodos core de `IncidentTriageService` (`updatePriority`, `validateIncident`, `rejectIncident` —que cubre también `markIncidentAsDuplicateV2`—, `reevaluateIncident`, `startIntervention` —que cubre `startWorkV2`—, `resolveIncident`, `closeIncident` y `reopenIncident`).
- [x] Inyectar e invocar `evictAfterCommit()` en los métodos core de `AssignmentService` (`assignDepartmentsAndTechnicians`, `deactivateAssignments` y `deactivateAllActiveAssignments`, cubriendo v1 y v2).
- [x] Inyectar e invocar `evictAfterCommit()` en `CitizenReportService.unlinkReport(...)` (sin invalidar en `confirmReport` al no alterar los KPIs).
- [x] Validar contra los criterios de aceptación de `spec.md` (`RF-12`, `RF-13`, `RF-14`, `RF-15`, `RF-16`, `RF-17`).

## [x] Tarea 06: Crear pruebas automatizadas completas, aislar integración y verificar regresión - depende de Tarea 02, Tarea 03, Tarea 04, Tarea 05 - RF: 1-2-3-4-5-6-7-8-9-10-11-12-13-14-15-16-17-18-19-20-21 | RNF: Seguridad y confidencialidad por rol, Control de memoria, Coherencia temporal, Transparencia operativa, Verificabilidad
- [x] Crear `OperationalDashboardKpisCacheKeyTest` verificando normalización de categoría/distrito (tildes y prefijo `"distrito "`)/fechas en distintos husos horarios, ámbito global y aislamiento de `TECHNICIAN` ignorando departamento.
- [x] Crear `OperationalDashboardKpisCacheTest` verificando hits/misses, expiración determinista a 60 s con `Ticker` simulado, expulsión al superar `maxSize`, comportamiento desactivado (`NoOpCacheManager`), fallback seguro ante valores `<= 0` y fallback transparente ante excepciones en `get`/`put`/`clear`.
- [x] Ampliar `OperationalDashboardServiceTest` verificando aciertos/fallos de caché, exclusión de texto libre no vacío frente a texto de solo espacios, compartición `OPERATOR`/`ADMIN`, aislamiento entre dos `TECHNICIAN` y no uso de caché ante 400/403.
- [x] Crear `OperationalDashboardCacheInvalidationTest` verificando la invocación de invalidación en los cuatro servicios de escritura, el recálculo tras commit en contexto Spring/H2, la coherencia tras rollback de una transacción fallida y la presencia de métricas en `MeterRegistry` (Actuator) sin doble registro (`cache.gets`, `cache.evictions`, `cache.size`).
- [x] Revisar `Backend/src/test/resources/application.properties` y añadir limpieza de caché en `@BeforeEach` de `OperationalDashboardPostgresIntegrationTest` para evitar contaminación entre tests `@SpringBootTest` + `@Transactional`.
- [x] Ejecutar `cd Backend && mvn clean test` confirmando que toda la suite pasa en verde sin regresiones y revisar la cobertura JaCoCo.
- [x] Validar contra todos los criterios de aceptación de `spec.md`.

## [x] Tarea 07: Evitar *thundering herd* mediante carga atómica `cache.get(key, Callable)` (revisión PR #137) - depende de Tarea 06 - RF: 18-19-22-23 | RNF: Coherencia temporal, Transparencia operativa, Verificabilidad
- [x] Refactorizar `OperationalDashboardKpisCache.getOrCompute(...)` para usar `cache.get(key, Callable)` (omitiendo `NoOpCache`), desenvolviendo `Cache.ValueRetrievalException` y preservando el fallback transparente ante fallos internos de caché (`RF-18`, `RF-19`, `RF-22`, `RF-23`).
- [x] Actualizar y ampliar `OperationalDashboardKpisCacheTest` con pruebas de *misses* concurrentes (4 hilos con `CountDownLatch` → 1 único cálculo), fallo interno de caché tras ejecutar el `loader` y propagación/recuperación ante excepción del `loader`.
- [x] Ejecutar `mvn -f Backend/pom.xml clean test` verificando toda la suite en verde y actualizar métricas JaCoCo, `spec.md`, `plan.md`, `ADR-023`, `07-tarea.md`, `qa-note.md` y `constitution/roadmap.md`.
- [x] Validar contra los criterios de aceptación actualizados de `spec.md` (`RF-22`, `RF-23`).

---
## Mantenimiento (checklist recurrente)

- [ ] Si se añade en el futuro cualquier nueva operación de escritura que modifique incidencias, estados, prioridades, asignaciones o reportes vinculados, invocar `operationalDashboardKpisCache.evictAfterCommit()` en dicha operación.
- [ ] Si se añaden nuevos filtros estructurados a `OperationalDashboardService.getOperationalKpis(...)`, incluirlos normalizados en `OperationalDashboardKpisCacheKey`.
