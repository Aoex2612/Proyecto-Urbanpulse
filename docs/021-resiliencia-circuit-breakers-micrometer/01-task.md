# 021 — T1: Extender `CircuitBreaker` con identificador y métricas Micrometer

## Cambios realizados
- Se eliminó la anotación `@Component` global de `CircuitBreaker` (y su import asociado).
- Se añadió el campo `name` (valor por defecto `"default"`, tag `dependency` en Micrometer) y el soporte opcional para `MeterRegistry`.
- Se mantuvieron los constructores previos por retrocompatibilidad en modo no-op cuando `meterRegistry == null`.
- Se añadió el constructor completo `(String name, int windowSize, double failureRateThreshold, long cooldownMillis, MeterRegistry meterRegistry)`.
- Se registraron las métricas Micrometer cuando `meterRegistry != null`:
  - `urbanpulse_circuit_breaker_state` (Gauge: `0` = `CLOSED`, `1` = `OPEN`, `2` = `HALF_OPEN`) con tag `dependency`.
  - `urbanpulse_circuit_breaker_calls_total` (Counter) con tags `dependency` y `outcome` (`success`, `failure`, `rejected`).
  - `urbanpulse_circuit_breaker_failure_rate` (Gauge: tasa de fallos `0.0..1.0` en la ventana deslizante) con tag `dependency`.
- Se incrementan los contadores en `allowExecution()` (`rejected` al devolver `false`), `recordSuccess()` (`success`) y `recordFailure()` (`failure`).
- Se añadieron los getters `getName()` y `getCurrentFailureRate()` y se documentó la clase y métodos con Javadoc en español.

## Verificación
- `cd Backend && mvn test -Dtest=CircuitBreakerTest`
