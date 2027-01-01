# Feature 021 — T01: Backend, externalización de configuración

**Fecha:** 2026-12-31
**Rama:** `chore/125-12-factor-dockerfiles`
**Estado:** implementación completada y suite en verde; validación de criterios de aceptación de `spec.md` pendiente (reservada a fase posterior).

## Alcance ejecutado

Se ha implementado exclusivamente la tarea **T01** del plan de la feature 021 (`features/021-12-factor-y-dockerfiles/tasks.md`), sin crear `ProductionSecretsValidator`, sin tocar frontend, Dockerfiles, Compose ni documentación de despliegue.

## Cambios por subtarea

### 1. `Backend/src/main/resources/application.properties`

Se sustituyeron los valores fijados por placeholders `${VARIABLE:default}`, conservando como defaults los valores reales previos:

- **Servidor:** `server.port=${SERVER_PORT:8080}`.
- **Datasource:** `spring.datasource.url=${SPRING_DATASOURCE_URL:jdbc:postgresql://localhost:5432/urban_pulse_db}`, `spring.datasource.username=${SPRING_DATASOURCE_USERNAME:admin}`, `spring.datasource.password=${SPRING_DATASOURCE_PASSWORD:database}`.
- **JWT:** `jwt.secret=${JWT_SECRET:change-me-jwt-secret-min-32-chars}` (ya existía), `jwt.expiration=${JWT_EXPIRATION:86400000}`.
- **CORS:** `cors.allowed-origins=${CORS_ALLOWED_ORIGINS:http://localhost:5173}`.
- **Carga de archivos:** `app.upload.dir=${APP_UPLOAD_DIR:uploads}`, `spring.servlet.multipart.max-file-size=${MAX_FILE_SIZE:5MB}`, `spring.servlet.multipart.max-request-size=${MAX_REQUEST_SIZE:5MB}`.
- **Datos abiertos de Málaga:** `malaga.opendata.base-url=${MALAGA_OPENDATA_BASE_URL:https://datosabiertos.malaga.eu}`, `malaga.opendata.endpoint-path=${MALAGA_OPENDATA_ENDPOINT_PATH:/api/action/datastore_search}`, `malaga.opendata.timeout-ms=${MALAGA_OPENDATA_TIMEOUT_MS:3000}`, `nominatim.base-url=${NOMINATIM_BASE_URL:https://nominatim.openstreetmap.org/reverse}`.
- **Microservicio de datos externos:** `external-data.service-url` y `external-data.internal-api-key` ya estaban externalizados; se añadió `external-data.timeout-ms=${EXTERNAL_DATA_TIMEOUT_MS:3000}`.
- **Contexto externo:** se añadieron `urbanpulse.external-context.traffic-url=${EXTERNAL_CONTEXT_TRAFFIC_URL:https://datosabiertos.malaga.eu/recursos/transporte/trafico/tramos/lineasTrafico.geojson}` y `urbanpulse.external-context.timeout-ms=${EXTERNAL_CONTEXT_TIMEOUT_MS:3000}`.
- **Outbox de auditoría:** se añadieron `audit.outbox.confirm-timeout-ms=${AUDIT_OUTBOX_CONFIRM_TIMEOUT_MS:5000}` y `audit.outbox.publish-delay-ms=${AUDIT_OUTBOX_PUBLISH_DELAY_MS:5000}`.
- Se mantuvieron intactas las propiedades ya externalizadas de RabbitMQ y Cloudinary.

**Decisión sobre propiedades no listadas:** no se externalizaron propiedades estructurales o de perfil como `spring.datasource.driver-class-name`, `spring.jpa.*`, niveles de `logging.*`, `management.*` ni `spring.rabbitmq.publisher-*`. No son secretos ni cambian entre entornos en el alcance de esta feature; si en una tarea posterior se necesita ajustarlas por entorno, podrán externalizarse entonces.

### 2. `Backend/src/main/resources/application-dev.properties`

El perfil `dev` mantiene H2 en memoria como valor por defecto, pero ahora permite override por variables de entorno sin romper el perfil:

- `spring.datasource.url=${SPRING_DATASOURCE_URL:jdbc:h2:mem:urban_pulse_db;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE;MODE=PostgreSQL}`
- `spring.datasource.driver-class-name=${SPRING_DATASOURCE_DRIVER_CLASS_NAME:org.h2.Driver}`
- `spring.datasource.username=${SPRING_DATASOURCE_USERNAME:sa}`
- `spring.datasource.password=${SPRING_DATASOURCE_PASSWORD:}`
- `app.upload.dir=${APP_UPLOAD_DIR:uploads}`, `spring.servlet.multipart.max-file-size=${MAX_FILE_SIZE:5MB}`, `spring.servlet.multipart.max-request-size=${MAX_REQUEST_SIZE:5MB}`.

### 3. `Backend/src/main/java/org/bulbaseros/config/SecurityConfig.java`

- Se añadió la constante `DEFAULT_ALLOWED_ORIGINS = "http://localhost:5173"`.
- El constructor principal `@Autowired` recibe `@Value("${cors.allowed-origins:http://localhost:5173}") String allowedOrigins`.
- Se conservaron los constructores sin argumentos y de 3 argumentos delegando en el nuevo constructor con el valor por defecto, de modo que los tests unitarios que instancian `SecurityConfig` directamente siguen funcionando.
- `corsConfigurationSource()` parsea la lista separada por comas, recorta espacios, descarta entradas vacías y, si la lista queda vacía, usa el origen por defecto. Se mantienen `allowCredentials=true`, métodos y cabeceras existentes.
- Se actualizó el Javadoc de clase, constructores y configuración CORS.

### 4. Timeouts configurables

- **`ExternalDataClient`:** constructor principal `@Autowired` con `@Value("${external-data.timeout-ms:3000}") int timeoutMs` y `configureRestTemplate(builder, timeoutMs)`. Se conservan los constructores sobrecargados `(RestTemplateBuilder, CircuitBreaker)` y `(RestTemplate, CircuitBreaker)` con el timeout por defecto, más un constructor `(RestTemplate, CircuitBreaker, int)` para tests. Se añadió `getTimeoutMillis()` y normalización a `TIMEOUT_MILLIS` si el valor no es positivo.
- **`MalagaOpenDataService`:** constructor principal con `@Value("${malaga.opendata.timeout-ms:3000}") int timeoutMs`; `createSecureClientHttpRequestFactory(int)` y `createCustomRestTemplate(builder, timeoutMs)` usan el timeout configurado. Se conservan todos los constructores sobrecargados previos (builder 3/4 args, RestTemplate 1/3/4 args, sin args) con los defaults actuales. Se añadió constructor `(RestTemplate, baseUrl, endpointPath, nominatimUrl, timeoutMs)`, `getTimeoutMillis()` y el log de timeout usa el valor efectivo en lugar de `3000` fijo.
- **`ExternalContextService`:** constructor principal con `@Value("${urbanpulse.external-context.timeout-ms:3000}") int timeoutMs` y `configureRestTemplate(builder, timeoutMs)`. Se conserva el constructor secundario de 7 argumentos con el timeout por defecto y se añade uno de 8 argumentos con timeout explícito; se añadió `getTimeoutMillis()` y normalización de valores no positivos.

### 5. Tests

- `SecurityConfigTest`: dos tests nuevos (lista CORS separada por comas con espacios y fallback al origen por defecto con valor en blanco).
- `ExternalDataClientTest`: test de timeout por defecto, configurable y normalización de valor no positivo.
- `MalagaOpenDataServiceTest`: tests de timeout por defecto/configurable en constructor con `RestTemplate` y en constructor con `RestTemplateBuilder`.
- `ExternalContextServiceTest`: test de timeout por defecto, configurable y normalización.

## Problemas encontrados y solución

- **Firma del constructor de `SecurityConfig`:** añadir el parámetro obligatorio habría roto `new SecurityConfig()` y `new SecurityConfig(filter, entryPoint, handler)` usados en tests. Se resolvió con sobrecargas que delegan en el constructor de 4 argumentos con el default.
- **Constructores de servicios usados por tests:** se mantuvieron todas las firmas existentes y se añadieron sobrecargas con timeout explícito y getters para poder verificar la configuración sin cambiar los tests existentes.
- **Normalización de timeouts:** valores nulos/0/negativos caen al valor por defecto (`3000` ms) para no dejar clientes HTTP sin timeout.

## Verificación

- Comando ejecutado: `cd Backend && mvn clean test`
- Resultado: **BUILD SUCCESS**, `Tests run: 910, Failures: 0, Errors: 0, Skipped: 0`, sin definir variables de entorno adicionales.
- No se marcó la casilla de validación contra criterios de aceptación de `spec.md`; tampoco se creó `ProductionSecretsValidator` ni se tocaron artefactos de tareas posteriores.

## Siguiente paso

T02: crear `ProductionSecretsValidator` con `@Profile("prod")`, centralizar defaults y ampliar tests (validador y CORS en `SecurityConfigTest` si se desea mayor cobertura de integración).
