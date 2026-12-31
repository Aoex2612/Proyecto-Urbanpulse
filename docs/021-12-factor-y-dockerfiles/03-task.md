# Feature 021 — T03: external-data-service, revisión y externalización

**Fecha:** 2026-12-31
**Rama:** `chore/125-12-factor-dockerfiles`
**Estado:** implementación completada y suite en verde; validación de criterios de aceptación de `spec.md` pendiente (reservada a fase posterior).

## Alcance ejecutado

Se ha implementado exclusivamente la tarea **T03** del plan de la feature 021 (`features/021-12-factor-y-dockerfiles/tasks.md`), sin tocar frontend, Dockerfiles, Compose ni documentación de despliegue y sin modificar lógica de negocio.

## Cambios por subtarea

### 1. `external-data-service/src/main/resources/application.yml`

- Se sustituyó el valor fijado `municipio: "29067"` por `municipio: ${AEMET_MUNICIPIO:29067}`, conservando `29067` como default de desarrollo y permitiendo el override mediante la variable de entorno `AEMET_MUNICIPIO`.
- El resto de propiedades dependientes del entorno ya estaban externalizadas con `${VARIABLE:default}`:
  - `server.port=${SERVER_PORT:8081}`.
  - `spring.data.mongodb.uri=${EXTERNAL_DATA_MONGO_URI:mongodb://localhost:27017/urbanpulse_external}`.
  - `external-data.internal-api-key=${EXTERNAL_INTERNAL_API_KEY:}`.
  - AEMET: `AEMET_API_KEY` (vacía), `AEMET_BASE_URL`, `AEMET_CONNECT_TIMEOUT_MS`, `AEMET_READ_TIMEOUT_MS` y `AEMET_REFRESH_MS`.
  - EMT: `EMT_CATALOG_URL`, `EMT_ARRIVALS_URL`, `EMT_CONNECT_TIMEOUT_MS`, `EMT_READ_TIMEOUT_MS`, `EMT_REFRESH_MS`, `EMT_MAX_AGE_MS` y `EMT_MAX_CONCURRENCY`.
  - Contexto: `CONTEXT_DEFAULT_RADIUS_METERS`.
- Las propiedades estructurales o de perfil (`spring.application.name`, `auto-index-creation`, `management.*`) se mantienen sin cambios, al no ser secretas ni dependientes del entorno en el alcance de la feature.

### 2. `external-data-service/src/main/resources/application-dev.yml`

- Se revisó el perfil `dev`: `spring.data.mongodb.uri` ya utilizaba exactamente el mismo placeholder y default que `application.yml` (`${EXTERNAL_DATA_MONGO_URI:mongodb://localhost:27017/urbanpulse_external}`), por lo que no fue necesario modificar el archivo.
- Se mantiene únicamente el nivel de log `DEBUG` propio del perfil de desarrollo.

### 3. Verificación del consumo de propiedades en código

Se revisó que los componentes consumen las propiedades ya externalizadas sin cambios de lógica de negocio:

- `AemetClient`: `external-data.aemet.base-url`, `external-data.aemet.municipio` y `external-data.aemet.api-key`.
- `AemetClientConfig`: timeouts `external-data.aemet.connect-timeout-ms` y `external-data.aemet.read-timeout-ms`.
- `EmtClient`: `external-data.emt.catalog-url` y `external-data.emt.arrivals-url` (sus defaults provienen de `application.yml`).
- `EmtClientConfig`: timeouts `external-data.emt.connect-timeout-ms`/`external-data.emt.read-timeout-ms` y `external-data.emt.max-concurrency`.
- `EmtFreshnessPolicy`: `external-data.emt.max-age-ms`.
- `ContextService`: `external-data.aemet.municipio` y `external-data.context.default-radius-meters`.
- `AemetIngestionService` y `EmtIngestionService`: `external-data.aemet.refresh-ms` y `external-data.emt.refresh-ms` vía `@Scheduled`.
- `InternalApiKeyFilter`: `external-data.internal-api-key`; si está vacía el filtro queda desactivado, permitiendo el arranque local y en modo degradado.

### 4. `external-data-service/src/test/java/org/bulbaseros/externaldata/ExternalDataConfigurationTest.java`

Tests nuevos (2 en total) de alineación de configuración:

- `shouldExternalizeAllEnvironmentPropertiesWithDefaults`: carga `application.yml` con SnakeYAML y verifica que todas las propiedades dependientes del entorno usan `${VARIABLE:default}` con los valores esperados, incluida la nueva `external-data.aemet.municipio: ${AEMET_MUNICIPIO:29067}`.
- `shouldKeepDevProfileMongoDefaultAlignedWithMainConfig`: carga `application-dev.yml` y comprueba que el default de MongoDB coincide con el de `application.yml`.

## Modo degradado

`ExternalDataServiceApplicationTests.contextLoads` arranca el contexto sin variables de entorno adicionales: `AEMET_API_KEY` e `EXTERNAL_INTERNAL_API_KEY` quedan vacías, el filtro de clave interna se desactiva y las tareas programadas no requieren credenciales opcionales, manteniendo el comportamiento degradado actual (RF-11).

## Verificación

- Comando ejecutado: `cd external-data-service && mvn clean test`
- Resultado: **BUILD SUCCESS**, `Tests run: 50, Failures: 0, Errors: 0, Skipped: 5`, sin definir variables de entorno adicionales. Los 5 tests omitidos corresponden a `ExternalDataPersistenceTest`, que requiere Docker/Testcontainers y no está disponible en el entorno, por lo que se omiten limpiamente.
- Casilla principal de T03 y casilla de validación contra criterios de aceptación de `spec.md` permanecen sin marcar.

## Siguiente paso

T04: configuración en runtime del frontend (`runtimeConfig.js`, sustituciones de `import.meta.env`, `/config.js` y tests).
