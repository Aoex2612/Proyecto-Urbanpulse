# 07 — Tarea 07: Carga atómica `cache.get(key, Callable)` para evitar *thundering herd* (revisión PR #137)

**Feature:** 022 — Caché de KPIs del dashboard operativo  
**Rama:** `feature/022-cache-kpis-dashboard-operativo`  
**Referencia arquitectónica:** [ADR-023](../ADR/ADR-023-cache-kpis-dashboard-operativo-caffeine.md)  
**Requisitos cubiertos:** `RF-18`, `RF-19`, `RF-22`, `RF-23`

## Resumen global

Tras la revisión de la PR #137 (`CHANGES_REQUESTED`), se ha priorizado la mitigación del **cálculo duplicado ante *misses* concurrentes (*thundering herd*)** sustituyendo la secuencia no atómica `get` → `loader` → `put` en `OperationalDashboardKpisCache` por la carga atómica nativa **`cache.get(key, Callable)`** de Spring Cache / Caffeine.

Respecto a la carrera poco frecuente lector-escritor tras un `evictNow()` concurrente, se ha documentado explícitamente en `spec.md`, `plan.md` y `ADR-023` el compromiso de **consistencia eventual acotada al TTL configurable (60 s por defecto)**, evitando introducir bloqueos de lectura/escritura, generaciones globales y futuros manuales para un indicador informativo que ya tolera hasta 60 s de desfase por reloj.

## Detalle por subtarea

1. **Refactor de `OperationalDashboardKpisCache.getOrCompute(...)`:**
   - Añadido fast-path para `cache == null || cache instanceof NoOpCache` (`RF-19`).
   - Sustituida la lectura/escritura separada por `cache.get(key, () -> ...)` garantizando coalescencia atómica por clave en Caffeine (`RF-22`).
   - Añadido manejo explícito de `Cache.ValueRetrievalException` para desenvolver y relanzar la excepción original del `loader` (`RuntimeException` / `Error`) sin almacenarla en caché ni bloquear intentos posteriores (`RF-23`).
   - Preservado el fallback transparente ante cualquier otra `RuntimeException` interna de caché con registro `WARN`, evitando reejecutar el `loader` si ya se ejecutó (`RF-18`).
   - Actualizado Javadoc documentando el comportamiento de concurrencia y consistencia eventual de 60 s.

2. **Pruebas unitarias actualizadas y nuevas (`OperationalDashboardKpisCacheTest`):**
   - Adaptados los mocks de error de caché a `cache.get(any(), any(Callable.class))`, incluyendo el escenario en el que la caché falla después de haberse ejecutado el `loader` (verifica 1 sola ejecución).
   - Añadido `getOrComputeExecutesLoaderOnlyOnceOnConcurrentMisses`: 4 hilos simultáneos coordinados con `CountDownLatch` sobre `CaffeineCacheManager` verifican que el `loader` se ejecuta exactamente **1 vez** y todos reciben la misma instancia (`RF-22`).
   - Añadido `getOrComputePropagatesLoaderExceptionWithoutBlockingSubsequentCalls`: verifica propagación de la excepción original del `loader` sin reejecutarlo y recuperación correcta en la siguiente llamada (`RF-23`).

3. **Regresión completa Backend y cobertura JaCoCo:**
   - Comando: `mvn -f Backend/pom.xml clean test`
   - Resultado: **`BUILD SUCCESS` — 941 tests ejecutados, 0 fallos, 0 errores, 3 omitidos** (`@EnabledIfPostgresAvailable`).
   - Cobertura JaCoCo de `OperationalDashboardKpisCache`: **125 / 136 instrucciones (91,9%)**, **34 / 38 líneas (89,5%)**, **10 / 14 ramas (71,4%)**.
   - Global Backend: **20.789 / 25.217 instrucciones (82,4%)**, **4.459 / 5.297 líneas (84,2%)**, **1.885 / 2.934 ramas (64,2%)**.
