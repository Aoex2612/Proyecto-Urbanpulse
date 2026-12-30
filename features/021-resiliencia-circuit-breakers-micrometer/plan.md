# 021 — Aislamiento de Circuit Breakers por dependencia y métricas observables — Plan

_Cómo se implementa lo descrito en [spec.md](spec.md). Alineado con [ADR-25](../../docs/ADR/ADR-25-observabilidad-integral-y-resiliencia-aislada.md) y la `constitution/`._

## Enfoque

Extender la clase propia `CircuitBreaker` en `Backend` para identificar cada instancia con un nombre (`dependency`) y registrar sus métricas en `MeterRegistry` de Micrometer, eliminando el `@Component` global compartido. En su lugar, una configuración dedicada (`ResilienceConfig` junto con `CloudinaryConfig`) creará beans `@Qualifier` independientes para cada dependencia externa (**Cloudinary**, **`external-data-service`**, **Málaga Open Data**, **Nominatim** y **Open-Meteo/clima**) con sus umbrales, cooldown y timeouts HTTP parametrizables vía `application.properties`. Así se cumple el aislamiento estricto entre integraciones, se conservan los fallbacks existentes y las métricas quedan expuestas en `/actuator/prometheus`.

## Implementación

1. **Extender `CircuitBreaker` con nombre y métricas Micrometer** (`RF-2`, `RF-4`, `RF-5`, `RF-7`, `RF-8`, `RF-9`, `RF-11`, `RF-12`, `RF-13`) — `Backend/src/main/java/org/bulbaseros/service/resilience/CircuitBreaker.java`:
   - Añadir campo `name` (tag `dependency`) y `MeterRegistry` opcional.
   - Mantener constructores existentes (modo no-op de métricas) para no romper tests actuales, y añadir constructor completo `(name, windowSize, failureRateThreshold, cooldownMillis, meterRegistry)`.
   - Registrar métricas con prefijo `urbanpulse_circuit_breaker_`:
     - `urbanpulse_circuit_breaker_state` (Gauge: `0` = `CLOSED`, `1` = `OPEN`, `2` = `HALF_OPEN`) con tag `dependency`.
     - `urbanpulse_circuit_breaker_calls_total` (Counter) con tags `dependency` y `outcome` (`success`, `failure`, `rejected`).
     - `urbanpulse_circuit_breaker_failure_rate` (Gauge: tasa de fallos actual en la ventana deslizante) con tag `dependency`.
   - Quitar `@Component` para impedir la inyección accidental de un singleton compartido.

2. **Configuración centralizada de Circuit Breakers y timeouts** (`RF-1`, `RF-2`, `RF-3`) — `Backend/src/main/java/org/bulbaseros/config/ResilienceConfig.java` (nuevo) y `Backend/src/main/java/org/bulbaseros/config/CloudinaryConfig.java`:
   - Definir beans `@Qualifier` independientes con valores por defecto (`window=10`, `failureRateThreshold=0.50`, `cooldownMillis=30000`) configurables mediante propiedades `resilience.circuit-breaker.<dependencia>.*`:
     - `cloudinaryCircuitBreaker` (`dependency = "cloudinary"`) en `CloudinaryConfig` inyectando `MeterRegistry`.
     - `externalDataCircuitBreaker` (`dependency = "external-data-service"`) en `ResilienceConfig`.
     - `malagaOpenDataCircuitBreaker` (`dependency = "malaga-open-data"`) en `ResilienceConfig`.
     - `nominatimCircuitBreaker` (`dependency = "nominatim"`) en `ResilienceConfig`.
     - `weatherCircuitBreaker` (`dependency = "open-meteo"`) en `ResilienceConfig`.
   - Configurar timeouts cortos de conexión y lectura (`connectTimeout`, `readTimeout`) mediante `resilience.timeouts.*` en los `RestTemplate` de `ExternalDataClient` y `ExternalContextService`.

3. **Inyectar circuitos aislados manteniendo fallbacks** (`RF-1`, `RF-4`, `RF-5`, `RF-6`, `RF-10`) —
   - `Backend/src/main/java/org/bulbaseros/client/ExternalDataClient.java`: inyectar `@Qualifier("externalDataCircuitBreaker") CircuitBreaker` y registrar llamadas rechazadas cuando el circuito esté `OPEN`.
   - `Backend/src/main/java/org/bulbaseros/service/ExternalContextService.java`: sustituir el circuito único por los beans aislados (`malagaOpenDataCircuitBreaker`, `nominatimCircuitBreaker`, `weatherCircuitBreaker`), aplicando cada uno exclusivamente a su integración externa y manteniendo la degradación controlada existente.
   - `Backend/src/main/java/org/bulbaseros/service/CloudinaryStorageService.java`: verificar que `@Qualifier("cloudinaryCircuitBreaker")` sigue devolviendo HTTP 503 controlado cuando está `OPEN`.

4. **Propiedades y documentación técnica** (`RF-3`, `RF-14`) —
   - `Backend/src/main/resources/application.properties`: añadir las propiedades de ventana, umbral, cooldown y timeouts por dependencia con sus valores por defecto.
   - `docs/observabilidad/resiliencia-circuit-breakers.md` (nuevo): documentar cada dependencia, su tag `dependency`, métricas expuestas, umbrales, timeouts y comportamiento de degradación controlada.

## Decisiones

- **Reutilizar y extender el `CircuitBreaker` propio con Micrometer (en lugar de migrar a Resilience4j)** — Decisión alineada con `ADR-25`. La clase actual es ligera, thread-safe (`ReentrantLock`) y solo necesita aislamiento por bean y exportación de métricas; añadir Resilience4j aumentaría la complejidad sin aportar valor necesario en esta fase.
- **Un bean `@Qualifier` por dependencia sin `@Component` global** — Garantiza en tiempo de arranque que ningún servicio comparta estado de circuito por error. Alternativa descartada: usar `@Primary`, porque oculta dependencias mal inyectadas.
- **Convención de métricas `urbanpulse_circuit_breaker_*` con tag `dependency`** — Facilita las consultas PromQL y el panel unificado de Grafana que se implementará en la Issue #133.

## Riesgos

- **Tests existentes que instancian `new CircuitBreaker(...)` sin `MeterRegistry`** — Mitigación: conservar sobrecargas de constructor sin `MeterRegistry` (modo no-op).
- **Llamadas HTTP dentro de `ExternalContextService`** — Mitigación: revisar al implementar cada llamada externa en `ExternalContextService` para asociarle el circuito exacto (`malaga-open-data`, `nominatim` o `open-meteo`) sin cambiar los contratos ni respuestas actuales.
- **Actualización de `ADR-25`** — Mitigación: al finalizar la PR de #136, actualizar el estado de la parte de resiliencia en `ADR-25` dejando pendientes #133 y #134.

## Estrategia de tests

- **Unitarios de `CircuitBreakerTest`** — Transiciones `CLOSED -> OPEN -> HALF_OPEN -> CLOSED`, ventana incompleta (<10 llamadas), validación de parámetros inválidos y verificación de gauges/counters en `SimpleMeterRegistry` (`state`, `failure_rate`, `calls_total` con `success`/`failure`/`rejected`).
- **Unitarios de aislamiento entre dependencias** — Abrir el circuito de una dependencia (por fallos o timeouts) y verificar que el resto de circuitos permanecen `CLOSED` y permiten ejecución.
- **Unitarios de clientes/servicios** (`ExternalDataClientTest`, `ExternalContextServiceTest`, `CloudinaryStorageServiceTest`) — Comprobar que el comportamiento degradado existente se mantiene cuando el circuito correspondiente está `OPEN` y que los timeouts se contabilizan como fallos.
- **Verificación de exportación de métricas** — Comprobar mediante `MeterRegistry` que todas las series `urbanpulse_circuit_breaker_*` incluyen el tag `dependency` esperado.
