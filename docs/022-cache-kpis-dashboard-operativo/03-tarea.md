# 03 — Tarea 03: Implementar clave canónica normalizada y componente `OperationalDashboardKpisCache`

**Feature:** 022 — Caché de KPIs del dashboard operativo  
**Rama:** `feature/022-cache-kpis-dashboard-operativo`  
**Referencia arquitectónica:** [ADR-023](../ADR/ADR-023-cache-kpis-dashboard-operativo-caffeine.md)

## Resumen global

Se ha expuesto la normalización canónica de distritos en `IncidentSpecifications.canonicalDistrictKey(String)` reutilizándola en `hasDistrict(String)` para garantizar coherencia total entre el filtrado SQL y las claves de caché. Además, se han implementado la clave inmutable `OperationalDashboardKpisCacheKey`, el componente `OperationalDashboardKpisCache` tolerante a fallos con invalidación diferida al `afterCommit`, y sus pruebas unitarias mínimas (`OperationalDashboardKpisCacheKeyTest` y `OperationalDashboardKpisCacheTest`).

La subtarea de validación contra los criterios de aceptación de `spec.md` queda pendiente para la fase `sdd-validate`.

## Detalle por subtarea

1. **Normalización canónica reutilizable de distritos (`IncidentSpecifications`):**
   - Añadido el método estático público `canonicalDistrictKey(String district)` con Javadoc en español en `Backend/src/main/java/org/bulbaseros/specification/IncidentSpecifications.java`, reutilizando `normalizeDistrictName(...)`, eliminando el prefijo inicial `"distrito "` y devolviendo `null` cuando el valor es nulo, vacío, solo espacios o queda vacío tras retirar el prefijo.
   - Refactorizado `hasDistrict(String district)` para reutilizar `canonicalDistrictKey(district)` y evitar duplicidad o divergencias entre la consulta SQL y la clave de caché.

2. **Clave canónica inmutable (`OperationalDashboardKpisCacheKey`):**
   - Creado `Backend/src/main/java/org/bulbaseros/service/cache/OperationalDashboardKpisCacheKey.java` como `record` inmutable con Javadoc completo en español.
   - Implementado el método fábrica `from(...)` con:
     - `scopeKey`: `"TECH:" + scope.technicianId()` cuando `scope != null && scope.technician()`, o `"GLOBAL"` en caso contrario.
     - Aislamiento RBAC (`RF-9`): para el ámbito `TECHNICIAN`, fuerza `departmentPublicId = null` y `unassignedDepartment = false`.
     - Normalización de `category` (`trim().toLowerCase(Locale.ROOT)`, vacío/nulo a `null`), `district` (vía `IncidentSpecifications.canonicalDistrictKey`) y conversión de `start`/`end` de `OffsetDateTime` a `Instant`.

3. **Componente de caché e invalidación (`OperationalDashboardKpisCache`):**
   - Creado `Backend/src/main/java/org/bulbaseros/service/cache/OperationalDashboardKpisCache.java` anotado con `@Component` y `@Slf4j`, inyectando `CacheManager`.
   - `getOrCompute(key, loader)`: consulta la caché `operationalDashboardKpis`; si no existe o falla `get`, ejecuta `loader.get()` sin propagar excepciones (`RF-18`); en miss almacena el resultado no nulo protegiendo `put` con captura de `RuntimeException` y `log.warn`.
   - `evictAfterCommit()`: registra una `TransactionSynchronization#afterCommit` cuando hay sincronización transaccional activa (`RF-17`), o ejecuta `evictNow()` directamente en caso contrario.
   - `evictNow()`: limpia la caché (`cache.clear()`) capturando cualquier `RuntimeException` con `log.warn`.

4. **Pruebas unitarias:**
   - Creados `OperationalDashboardKpisCacheKeyTest` y `OperationalDashboardKpisCacheTest` cubriendo normalización de distrito/categoría/fechas entre husos horarios, aislamiento `TECH:<id>` frente a `GLOBAL`, aciertos/fallos de caché, `evictNow`, `evictAfterCommit` (con y sin sincronización transaccional activa) y degradación transparente ante caché ausente o excepciones en `get`/`put`/`clear`.
