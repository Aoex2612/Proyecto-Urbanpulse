# Resiliencia: Circuit Breakers aislados y métricas Micrometer

Documentación técnica de la feature **021 — Aislamiento de Circuit Breakers por dependencia y métricas observables** (RF-14), alineada con [ADR-25](../ADR/ADR-25-observabilidad-integral-y-resiliencia-aislada.md).

## 1. Dependencias aisladas

Cada integración externa dispone de su propia instancia de `CircuitBreaker` (sin `@Component` global) registrada mediante `@Qualifier` y parametrizada desde `Backend/src/main/resources/application.properties`. Un fallo en una dependencia **no** afecta al estado ni a la disponibilidad de las demás.

| Dependencia (`tag dependency`) | Bean `@Qualifier` | Ventana (`window-size`) | Umbral de fallo (`failure-rate-threshold`) | Cooldown (`cooldown-millis`) | `connect-ms` | `read-ms` | Degradación controlada ante `OPEN` |
| --- | --- | ---: | ---: | ---: | ---: | ---: | --- |
| `cloudinary` | `cloudinaryCircuitBreaker` | `10` | `0.5` (50%) | `30000` (30 s) | `2000` | `5000` | `CloudinaryStorageService` rechaza la operación y lanza `ResponseStatusException` **HTTP 503 Service Unavailable**, registrando la llamada como `rejected`. |
| `external-data-service` | `externalDataCircuitBreaker` | `10` | `0.5` (50%) | `30000` (30 s) | `2000` | `3000` | `ExternalDataClient` evita invocar el microservicio externo y retorna `Optional.empty()`. |
| `malaga-open-data` | `malagaOpenDataCircuitBreaker` | `10` | `0.5` (50%) | `30000` (30 s) | `2000` | `3000` | `ExternalContextService` omite la consulta de tráfico y continúa la captura de contexto de forma degradada (fallback silencioso). |
| `nominatim` | `nominatimCircuitBreaker` | `10` | `0.5` (50%) | `30000` (30 s) | `2000` | `3000` | Circuito aislado inyectado en `ExternalContextService` para geocodificación inversa; ante apertura evita bloquear el flujo principal. |
| `open-meteo` | `weatherCircuitBreaker` | `10` | `0.5` (50%) | `30000` (30 s) | `2000` | `3000` | `ExternalContextService` omite la consulta meteorológica y continúa la captura de contexto sin interrumpir el reporte de la incidencia. |

## 2. Métricas Micrometer (`/actuator/prometheus`)

Las métricas se registran automáticamente en `MeterRegistry` cuando el `CircuitBreaker` se instancia con registro activo. Todas incluyen el tag `dependency` con el identificador de la tabla anterior.

| Métrica | Tipo | Tags | Descripción |
| --- | --- | --- | --- |
| `urbanpulse_circuit_breaker_state` | `Gauge` | `dependency` | Estado actual del circuito según el ordinal del enum `State` (`0` = `CLOSED`, `1` = `OPEN`, `2` = `HALF_OPEN`). |
| `urbanpulse_circuit_breaker_calls_total` | `Counter` | `dependency`, `outcome` | Contador acumulado de llamadas clasificadas por resultado: `outcome="success"`, `outcome="failure"` o `outcome="rejected"`. |
| `urbanpulse_circuit_breaker_failure_rate` | `Gauge` | `dependency` | Tasa actual de fallos en la ventana deslizante (valor en `[0.0, 1.0]`). |

> **Exposición:** `Backend/src/main/resources/application.properties` habilita `management.endpoints.web.exposure.include=health,info,metrics,prometheus`.

## 3. Propiedades de configuración (`application.properties`)

```properties
# Resiliencia: Circuit Breakers aislados y timeouts por dependencia externa
resilience.circuit-breaker.cloudinary.window-size=10
resilience.circuit-breaker.cloudinary.failure-rate-threshold=0.5
resilience.circuit-breaker.cloudinary.cooldown-millis=30000
resilience.timeouts.cloudinary.connect-ms=2000
resilience.timeouts.cloudinary.read-ms=5000

resilience.circuit-breaker.external-data-service.window-size=10
resilience.circuit-breaker.external-data-service.failure-rate-threshold=0.5
resilience.circuit-breaker.external-data-service.cooldown-millis=30000
resilience.timeouts.external-data-service.connect-ms=2000
resilience.timeouts.external-data-service.read-ms=3000

resilience.circuit-breaker.malaga-open-data.window-size=10
resilience.circuit-breaker.malaga-open-data.failure-rate-threshold=0.5
resilience.circuit-breaker.malaga-open-data.cooldown-millis=30000
resilience.timeouts.malaga-open-data.connect-ms=2000
resilience.timeouts.malaga-open-data.read-ms=3000

resilience.circuit-breaker.nominatim.window-size=10
resilience.circuit-breaker.nominatim.failure-rate-threshold=0.5
resilience.circuit-breaker.nominatim.cooldown-millis=30000
resilience.timeouts.nominatim.connect-ms=2000
resilience.timeouts.nominatim.read-ms=3000

resilience.circuit-breaker.open-meteo.window-size=10
resilience.circuit-breaker.open-meteo.failure-rate-threshold=0.5
resilience.circuit-breaker.open-meteo.cooldown-millis=30000
resilience.timeouts.open-meteo.connect-ms=2000
resilience.timeouts.open-meteo.read-ms=3000
```

### Semántica de propiedades

- `resilience.circuit-breaker.<dependencia>.window-size`: número máximo de resultados recientes usados para calcular la tasa de fallo.
- `resilience.circuit-breaker.<dependencia>.failure-rate-threshold`: proporción mínima de fallos (`0.0`–`1.0`) para abrir el circuito cuando la ventana está completa.
- `resilience.circuit-breaker.<dependencia>.cooldown-millis`: tiempo mínimo en milisegundos que el circuito permanece en estado `OPEN` antes de permitir la transición a `HALF_OPEN`.
- `resilience.timeouts.<dependencia>.connect-ms`: timeout de establecimiento de conexión TCP en milisegundos.
- `resilience.timeouts.<dependencia>.read-ms`: timeout de lectura de respuesta HTTP en milisegundos.

## 4. Clases relacionadas

- [`CircuitBreaker.java`](../../Backend/src/main/java/org/bulbaseros/service/resilience/CircuitBreaker.java)
- [`ResilienceConfig.java`](../../Backend/src/main/java/org/bulbaseros/config/ResilienceConfig.java)
- [`CloudinaryConfig.java`](../../Backend/src/main/java/org/bulbaseros/config/CloudinaryConfig.java)
- [`ExternalDataClient.java`](../../Backend/src/main/java/org/bulbaseros/client/ExternalDataClient.java)
- [`ExternalContextService.java`](../../Backend/src/main/java/org/bulbaseros/service/ExternalContextService.java)
- [`CloudinaryStorageService.java`](../../Backend/src/main/java/org/bulbaseros/service/CloudinaryStorageService.java)
