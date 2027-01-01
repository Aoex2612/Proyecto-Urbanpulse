# 02 — Configuración aislada de Circuit Breakers y timeouts por dependencia (T2)

## Objetivo
Configurar instancias independientes de `CircuitBreaker` con registro de métricas en Micrometer (`MeterRegistry`) y propiedades externalizadas de umbrales y timeouts para cada integración externa del backend.

## Cambios realizados
- **`Backend/src/main/resources/application.properties`**:
  - Añadidas propiedades `resilience.circuit-breaker.<dependencia>.{window-size,failure-rate-threshold,cooldown-millis}` (valores por defecto: `10`, `0.5`, `30000`) para `cloudinary`, `external-data-service`, `malaga-open-data`, `nominatim` y `open-meteo`.
  - Añadidas propiedades `resilience.timeouts.<dependencia>.{connect-ms,read-ms}` (por defecto `2000`/`3000`, ajustando `cloudinary.read-ms=5000` para mantener coherencia con `cloudinary.timeout-ms`).
- **`Backend/src/main/java/org/bulbaseros/config/ResilienceConfig.java`** *(nuevo)*:
  - Definidos los beans `@Qualifier` independientes inyectando `MeterRegistry` y las propiedades correspondientes:
    - `externalDataCircuitBreaker` (`dependency = "external-data-service"`)
    - `malagaOpenDataCircuitBreaker` (`dependency = "malaga-open-data"`)
    - `nominatimCircuitBreaker` (`dependency = "nominatim"`)
    - `weatherCircuitBreaker` (`dependency = "open-meteo"`)
- **`Backend/src/main/java/org/bulbaseros/config/CloudinaryConfig.java`**:
  - Actualizado el bean `cloudinaryCircuitBreaker` (`dependency = "cloudinary"`) para recibir `MeterRegistry` y las propiedades `resilience.circuit-breaker.cloudinary.*`.
- **`features/021-resiliencia-circuit-breakers-micrometer/tasks.md`**:
  - Marcada la tarea T2 y sus subtareas como completadas.

## Verificación
- Compilación ejecutada con:
  `cd Backend && JAVA_HOME=/home/alejandro/.jdks/corretto-21.0.12.1 mvn test-compile -DskipTests`
