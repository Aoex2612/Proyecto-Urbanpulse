# Feature 021 — T02: Backend, validador de secretos de producción y tests

**Fecha:** 2026-12-31
**Rama:** `chore/125-12-factor-dockerfiles`
**Estado:** implementación completada y suite en verde; validación de criterios de aceptación de `spec.md` pendiente (reservada a fase posterior).

## Alcance ejecutado

Se ha implementado exclusivamente la tarea **T02** del plan de la feature 021 (`features/021-12-factor-y-dockerfiles/tasks.md`), sin tocar tareas posteriores (external-data-service, frontend, Dockerfiles, Compose ni documentación de despliegue). La casilla principal de T02 queda sin marcar hasta la validación reservada a fase posterior, y la casilla "Validar contra los criterios de aceptación de `spec.md`" permanece sin marcar.

## Cambios por subtarea

### 1. `Backend/src/main/java/org/bulbaseros/config/ProductionSecretsValidator.java`

Componente nuevo `@Component` con `@Profile("prod")` que implementa `InitializingBean`:

- **Momento de validación:** `afterPropertiesSet()` ejecuta `validateSecrets()` durante la inicialización del bean (fase de refresco del contexto de Spring), lo que aborta el arranque con perfil `prod` antes de completar el inicio de la aplicación. Es más temprano que `ApplicationRunner`/`ApplicationReadyEvent` y, al ser un método público, resulta directamente testeable sin reflexión.
- **Propiedades inyectadas:** constructor con `@Value` para `jwt.secret` (default `change-me-jwt-secret-min-32-chars`) y `spring.datasource.password` (default `database`). Al usar los mismos defaults de desarrollo en `@Value`, el caso de variable de entorno ausente también llega al validador como valor por defecto y es rechazado (RF-7/RF-8).
- **Constantes centralizadas:** `DEFAULT_JWT_SECRET`, `DEFAULT_DATASOURCE_PASSWORD`, `JWT_SECRET_ENV_VAR`, `DATASOURCE_PASSWORD_ENV_VAR`, `JWT_SECRET_PROPERTY` y `DATASOURCE_PASSWORD_PROPERTY`. Los defaults están alineados con `Backend/src/main/resources/application.properties`:
  - `jwt.secret=${JWT_SECRET:change-me-jwt-secret-min-32-chars}`
  - `spring.datasource.password=${SPRING_DATASOURCE_PASSWORD:database}`
- **Regla de rechazo:** un secreto es inválido si es `null`, está vacío o compuesto solo por espacios (`isBlank()`), o coincide con el default de desarrollo tras recortar espacios extremos (`defaultValue.equals(value.trim())`).
- **Mensaje y logs:** si hay fallos se acumulan todos los mensajes y se lanza `IllegalStateException` con un texto que identifica las variables de entorno (`JWT_SECRET` y/o `SPRING_DATASOURCE_PASSWORD`) y sus propiedades (`jwt.secret`, `spring.datasource.password`), sin incluir en ningún caso el valor recibido ni el default. Antes de lanzar la excepción se registra con `LOG.error(...)` el mismo mensaje seguro. Si todo es válido se registra un `INFO` sin valores.
- **Perfil `prod` y datasource:** no existe `application-prod.properties`, por lo que el perfil `prod` hereda `application.properties` con PostgreSQL y los placeholders `${SPRING_DATASOURCE_PASSWORD:database}` y `${JWT_SECRET:change-me-jwt-secret-min-32-chars}`. Si las variables no se definen se resuelven a los defaults y el validador rechaza el arranque; si se definen con valores seguros, el validador pasa. En `dev`/`test` (y en el perfil `postgres` de tests de integración) el bean no existe, por lo que la suite existente no se ve afectada.

### 2. `Backend/src/test/java/org/bulbaseros/config/ProductionSecretsValidatorTest.java`

Tests nuevos (21 en total):

- **Validación unitaria:**
  - `jwt.secret` nulo, vacío, con espacios/saltos de línea, igual al default o con el default rodeado de espacios: falla con `IllegalStateException` indicando `JWT_SECRET`, sin mencionar `SPRING_DATASOURCE_PASSWORD` ni contener el valor/default del secreto.
  - `spring.datasource.password` nula, vacía, en blanco, igual al default (`database`) o con espacios alrededor del default: falla indicando `SPRING_DATASOURCE_PASSWORD`, sin mencionar `JWT_SECRET` ni contener el valor/default.
  - Ambos secretos por defecto: mensaje con ambas variables y sin ninguno de los dos valores.
  - Valores seguros: `afterPropertiesSet()` y `validateSecrets()` no lanzan excepción.
  - Alineación de defaults: lee `Backend/src/main/resources/application.properties` y verifica que contiene `${JWT_SECRET:<DEFAULT_JWT_SECRET>}` y `${SPRING_DATASOURCE_PASSWORD:<DEFAULT_DATASOURCE_PASSWORD>}`.
  - Log seguro: captura eventos Logback y verifica que se registra a nivel `ERROR` con los nombres de las variables y sin los valores de los secretos.
- **Contexto ligero con `ApplicationContextRunner`** (sin cargar JPA/PostgreSQL, solo `PropertySourcesPlaceholderConfigurer` y el validador):
  - Sin perfil `prod`: el bean no se registra y el contexto no falla.
  - Con perfil `prod` y secretos seguros: el bean se registra y el contexto arranca.
  - Con perfil `prod` y secretos ausentes (defaults): falla el arranque con causa raíz `IllegalStateException` identificando ambas variables sin filtrar valores.
  - Con perfil `prod` y solo `jwt.secret` por defecto: falla identificando solo `JWT_SECRET` sin filtrar el valor.
  - Con perfil `prod` y solo `spring.datasource.password` por defecto: falla identificando solo `SPRING_DATASOURCE_PASSWORD` sin filtrar el valor.

### 3. Revisión de `SecurityConfigTest`

Se revisó `Backend/src/test/java/org/bulbaseros/config/SecurityConfigTest.java`: ya incluía de T01 los tests de CORS por defecto (`shouldConfigureCorsCorrectly`), lista separada por comas con espacios (`shouldConfigureCorsWithCommaSeparatedOrigins`) y fallback con valor en blanco (`shouldUseDefaultCorsOriginWhenAllowedOriginsIsBlank`). No se añadieron casos duplicados ni se modificó `SecurityConfig`.

## Decisiones de diseño

- **`InitializingBean` frente a `@PostConstruct`/`ApplicationRunner`:** falla lo antes posible dentro del ciclo de vida de Spring (creación del bean) y expone un método público simple de invocar en tests unitarios.
- **Validación acumulativa:** si ambos secretos son inválidos, el error informa de ambos en un único arranque fallido, facilitando el diagnóstico operativo.
- **Defaults duplicados centralizados y testeados:** las constantes del validador replican los defaults de `application.properties` (el plan exige centralizarlas en el validador); un test lee el `application.properties` principal para detectar desalineaciones futuras.
- **Contexto de test sin PostgreSQL:** se usó `ApplicationContextRunner` con una configuración mínima en lugar de `@SpringBootTest` con `@ActiveProfiles("prod")` para evitar dependencias de datasource/JPA/RabbitMQ y mantener los tests rápidos y aislados; sigue verificando el registro condicional por `@Profile("prod")`, la resolución de `@Value`/placeholders y el fallo de arranque.

## Problemas encontrados y solución

- **Rutas relativas en el test de alineación:** el test lee `src/main/resources/application.properties` relativo al directorio del módulo `Backend` (directorio de trabajo de Maven Surefire). Si en el futuro se ejecutase desde otra ubicación, habría que ajustar la ruta o cargar el recurso de otra forma; en el flujo estándar `cd Backend && mvn clean test` funciona.
- **Logs durante los tests:** las pruebas de fallo registran errores esperados en consola; no afectan al resultado y sirven como evidencia de que el mensaje no contiene secretos.
- **Sin cambios en `application.properties`:** T01 ya dejó los placeholders y defaults alineados; no fue necesario modificarlo.

## Verificación

- Comando ejecutado: `cd Backend && mvn clean test`
- Resultado: **BUILD SUCCESS**, `Tests run: 931, Failures: 0, Errors: 0, Skipped: 0`, sin variables de entorno adicionales.
- Test aislado previo: `mvn -q -Dtest=ProductionSecretsValidatorTest test` en verde.
- Casilla principal de T02 y casilla de validación contra criterios de aceptación de `spec.md` permanecen sin marcar.

## Siguiente paso

T03: revisión y externalización de `external-data-service` (`application.yml`, `application-dev.yml`, cliente/servicios y suite de tests).
