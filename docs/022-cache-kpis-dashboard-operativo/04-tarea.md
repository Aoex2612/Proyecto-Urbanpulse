# 04 — Tarea 04: Integrar la lectura cacheada en `OperationalDashboardService`

**Feature:** 022 — Caché de KPIs del dashboard operativo  
**Rama:** `feature/022-cache-kpis-dashboard-operativo`  
**Referencia arquitectónica:** [ADR-023](../ADR/ADR-023-cache-kpis-dashboard-operativo-caffeine.md)

## Resumen global

Se ha integrado `OperationalDashboardKpisCache` de forma opcional en `OperationalDashboardService` manteniendo 100% de retrocompatibilidad con los constructores existentes. El flujo de `getOperationalKpis(...)` valida ahora el rango temporal y resuelve el ámbito operativo (`CallerScope`) antes de interactuar con la caché, omite la caché cuando existe texto libre no vacío y delega el resto en `getOrCompute(...)` mediante `OperationalDashboardKpisCacheKey`. El cálculo original se ha extraído intacto a `computeOperationalKpis(...)` y se ha añadido una prueba smoke básica en `OperationalDashboardServiceTest`.

La subtarea de validación contra los criterios de aceptación de `spec.md` queda pendiente para la fase `sdd-validate`.

## Detalle por subtarea

1. **Inyección opcional de `OperationalDashboardKpisCache`:**
   - Añadido el campo `operationalDashboardKpisCache` y el setter `setOperationalDashboardKpisCache(OperationalDashboardKpisCache)` anotado con `@Autowired(required = false)` y Javadoc en español en `Backend/src/main/java/org/bulbaseros/service/OperationalDashboardService.java`.
   - Conservados intactos los constructores públicos existentes para evitar rupturas en pruebas unitarias sin caché.

2. **Extracción de `computeOperationalKpis(...)`:**
   - Extraída la lógica completa de cálculo de KPIs (incluyendo la captura de `OffsetDateTime.now(clock)`) al método privado `computeOperationalKpis(...)` con Javadoc en español, preservando intactas todas las reglas de negocio y el contrato `OperationalDashboardKpisResponseV2`.

3. **Integración de lectura cacheada en `getOperationalKpis(...)`:**
   - Ejecuta `validateDateRange(start, end)` y `resolveCallerScope(userEmail)` antes de consultar la caché (`RF-10`).
   - Evalúa `hasFreeText = text != null && !text.trim().isEmpty()`. Si la caché no está inyectada o hay texto libre no vacío, ejecuta directamente `computeOperationalKpis(...)` (`RF-4`).
   - En caso contrario, construye `OperationalDashboardKpisCacheKey.from(...)` y delega en `operationalDashboardKpisCache.getOrCompute(...)` (`RF-1`, `RF-2`, `RF-3`, `RF-6`, `RF-7`, `RF-8`, `RF-9`).

4. **Prueba smoke de caché:**
   - Añadido `shouldReuseCachedKpisOnEquivalentCalls` en `Backend/src/test/java/org/bulbaseros/service/OperationalDashboardServiceTest.java` verificando que dos llamadas equivalentes (con normalización de texto en blanco, categoría y distrito) invocan `incidenciaRepository.findAll` una sola vez.
   - La ampliación exhaustiva de escenarios de caché en `OperationalDashboardServiceTest` se reserva para la Tarea 06.
