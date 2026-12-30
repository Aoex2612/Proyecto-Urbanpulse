# T3 — Inyectar circuitos aislados en clientes y servicios manteniendo fallbacks

## Cambios realizados
- [`ExternalDataClient.java`](../../Backend/src/main/java/org/bulbaseros/client/ExternalDataClient.java): se añadió `@Qualifier("externalDataCircuitBreaker")` en el constructor principal inyectado por Spring, manteniendo el fallback (`Optional.empty()`) cuando el circuito está abierto.
- [`ExternalContextService.java`](../../Backend/src/main/java/org/bulbaseros/service/ExternalContextService.java):
  - Se sustituyó el campo único `circuitBreaker` por los tres circuitos aislados: `@Qualifier("malagaOpenDataCircuitBreaker")`, `@Qualifier("nominatimCircuitBreaker")` y `@Qualifier("weatherCircuitBreaker")`.
  - Se mantuvo el constructor legacy de 7 parámetros delegando a los tres campos para preservar compatibilidad de compilación con las pruebas existentes hasta T4.
  - Se eliminó la guarda global en `captureAndSaveContext` y se aisló cada llamada externa (`fetchWeatherObservations` usa `weatherCircuitBreaker` y `fetchTrafficObservations` usa `malagaOpenDataCircuitBreaker`), manteniendo los fallbacks silenciosos existentes.
- [`CloudinaryStorageService.java`](../../Backend/src/main/java/org/bulbaseros/service/CloudinaryStorageService.java): verificado sin cambios necesarios. Ya inyecta `@Qualifier("cloudinaryCircuitBreaker")`, invoca `circuitBreaker.allowExecution()` en `ensureAvailable()` (registrando llamadas `rejected` en Micrometer) y devuelve HTTP 503 controlado ante indisponibilidad.
- [`tasks.md`](../../features/021-resiliencia-circuit-breakers-micrometer/tasks.md): marcada T3 y sus subtareas como `[x]`.

## Verificación
- Compilación de código principal y tests con `cd Backend && JAVA_HOME=/home/alejandro/.jdks/corretto-21.0.12.1 mvn test-compile -DskipTests` -> `BUILD SUCCESS`.
