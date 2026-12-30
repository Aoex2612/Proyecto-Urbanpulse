# T4 — Añadir y actualizar pruebas unitarias de métricas y aislamiento

## Cambios realizados
- [`CircuitBreakerTest.java`](../../Backend/src/test/java/org/bulbaseros/service/resilience/CircuitBreakerTest.java):
  - Se añadieron pruebas con `SimpleMeterRegistry` verificando `urbanpulse_circuit_breaker_state` (`0.0` = `CLOSED`, `1.0` = `OPEN`, `2.0` = `HALF_OPEN`), `urbanpulse_circuit_breaker_calls_total` (`success`, `failure`, `rejected`) y `urbanpulse_circuit_breaker_failure_rate` con el tag `dependency`.
  - Se añadió prueba de ventana deslizante incompleta (< 10 llamadas no abre el circuito).
  - Se amplió la validación de parámetros inválidos en el constructor completo con `MeterRegistry`.
  - Se añadió prueba de aislamiento de métricas entre múltiples circuitos (`weather` vs `malaga-open-data`).
- [`ExternalDataClientTest.java`](../../Backend/src/test/java/org/bulbaseros/client/ExternalDataClientTest.java):
  - Se verificó el incremento del contador `rejected` con tag `dependency="external-data"` cuando el circuito está `OPEN`.
  - Se añadió prueba de aislamiento comprobando que abrir `malaga-open-data` no afecta al funcionamiento de `ExternalDataClient`.
- [`ExternalContextServiceTest.java`](../../Backend/src/test/java/org/bulbaseros/service/ExternalContextServiceTest.java):
  - Se añadió prueba de aislamiento comprobando que abrir `weatherCircuitBreaker` no impide consultar tráfico mediante `malagaOpenDataCircuitBreaker`.
- [`CloudinaryStorageServiceTest.java`](../../Backend/src/test/java/org/bulbaseros/service/CloudinaryStorageServiceTest.java):
  - Se configuró `SimpleMeterRegistry` en `cloudinaryCircuitBreaker` verificando que se incrementa el contador `rejected` con tag `dependency="cloudinary"` al devolver HTTP 503 con el circuito abierto.
- [`tasks.md`](../../features/021-resiliencia-circuit-breakers-micrometer/tasks.md): marcada T4 y sus subtareas como `[x]`.

## Verificación
- Suite dirigida ejecutada con:
  `cd Backend && JAVA_HOME=/home/alejandro/.jdks/corretto-21.0.12.1 mvn test -Dtest=CircuitBreakerTest,ExternalDataClientTest,ExternalContextServiceTest,CloudinaryStorageServiceTest`
- Resultado: **30 tests ejecutados, 0 fallos, 0 errores, 0 omitidos**.
