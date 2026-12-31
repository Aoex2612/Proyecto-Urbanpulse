# 021 — Externalización 12-Factor y contenedorización de Backend, external-data-service y frontend — Plan

_Cómo se implementa lo descrito en `spec.md`. Respeta la `constitution/` y se sustenta en [ADR-27](../../docs/ADR/ADR-27-12-factor-contenedores-y-configuracion-por-entorno.md)._

## Enfoque

Se externaliza toda la configuración sensible o dependiente del entorno mediante variables de entorno con valores por defecto de desarrollo (`${VARIABLE:default}`), añadiendo un validador de arranque en el perfil `prod` exclusivo del Backend. Se crean Dockerfiles multi-stage para Backend, `external-data-service` y frontend; el frontend genera su configuración de API en tiempo de arranque del contenedor para reutilizar la misma imagen. Docker Compose incorpora los tres servicios en el arranque por defecto con healthchecks y dependencias saludables, y se alinean `.env.example` y la documentación (`docs/development.md` y `docs/deployment.md`).

## Implementación

### 1. Backend: externalización de configuración

- Modificar `Backend/src/main/resources/application.properties` para sustituir valores fijados por placeholders `${VARIABLE:default}`:
  - Servidor: `server.port=${SERVER_PORT:8080}`.
  - Datasource: `spring.datasource.url=${SPRING_DATASOURCE_URL:jdbc:postgresql://localhost:5432/urban_pulse_db}`, `spring.datasource.username=${SPRING_DATASOURCE_USERNAME:admin}`, `spring.datasource.password=${SPRING_DATASOURCE_PASSWORD:database}`.
  - JWT: `jwt.secret=${JWT_SECRET:change-me-jwt-secret-min-32-chars}`, `jwt.expiration=${JWT_EXPIRATION:86400000}`.
  - CORS: `cors.allowed-origins=${CORS_ALLOWED_ORIGINS:http://localhost:5173}`.
  - Carga de archivos: `app.upload.dir=${APP_UPLOAD_DIR:uploads}`, `spring.servlet.multipart.max-file-size=${MAX_FILE_SIZE:5MB}`, `spring.servlet.multipart.max-request-size=${MAX_REQUEST_SIZE:5MB}`.
  - Integraciones externas: `malaga.opendata.base-url=${MALAGA_OPENDATA_BASE_URL:...}`, `malaga.opendata.endpoint-path=${MALAGA_OPENDATA_ENDPOINT_PATH:...}`, `malaga.opendata.timeout-ms=${MALAGA_OPENDATA_TIMEOUT_MS:3000}`, `nominatim.base-url=${NOMINATIM_BASE_URL:...}`, `external-data.service-url=${EXTERNAL_DATA_SERVICE_URL:http://localhost:8081}`, `external-data.internal-api-key=${EXTERNAL_INTERNAL_API_KEY:}`, `external-data.timeout-ms=${EXTERNAL_DATA_TIMEOUT_MS:3000}`, `urbanpulse.external-context.traffic-url=${EXTERNAL_CONTEXT_TRAFFIC_URL:...}`, `urbanpulse.external-context.timeout-ms=${EXTERNAL_CONTEXT_TIMEOUT_MS:3000}`.
  - Outbox de auditoría: `audit.outbox.confirm-timeout-ms=${AUDIT_OUTBOX_CONFIRM_TIMEOUT_MS:5000}`, `audit.outbox.publish-delay-ms=${AUDIT_OUTBOX_PUBLISH_DELAY_MS:5000}`.
  - Mantener ya externalizados RabbitMQ y Cloudinary, y `application-dev.properties` con H2 local (permitiendo override por entorno sin romper el perfil `dev`).
- `Backend/src/main/java/org/bulbaseros/config/SecurityConfig.java`: leer `cors.allowed-origins` (lista separada por comas) con valor por defecto `http://localhost:5173`; inicializar el campo con el valor por defecto para no romper los tests unitarios que instancian `SecurityConfig` directamente.
- `Backend/src/main/java/org/bulbaseros/client/ExternalDataClient.java`, `service/MalagaOpenDataService.java` y `service/ExternalContextService.java`: inyectar los timeouts configurables en los constructores principales, conservando los constructores sobrecargados usados por tests y los valores por defecto actuales.
- Crear `Backend/src/main/java/org/bulbaseros/config/ProductionSecretsValidator.java` con `@Profile("prod")`: al arrancar, comprobar que `jwt.secret` y `spring.datasource.password` no estén vacíos ni coincidan con los valores por defecto de desarrollo; en caso contrario lanzar `IllegalStateException` con un mensaje que identifique la variable (`JWT_SECRET` o `SPRING_DATASOURCE_PASSWORD`) sin mostrar su valor.

### 2. external-data-service: revisión y externalización

- Revisar `external-data-service/src/main/resources/application.yml` y `application-dev.yml` para que toda la configuración use `${VARIABLE:default}`; añadir `external-data.aemet.municipio: ${AEMET_MUNICIPIO:29067}` y alinear los defaults duplicados del perfil `dev`.
- Verificar que los clientes y servicios (`AemetClient`, `EmtClient`, `ContextService`, `EmtFreshnessPolicy`, configuraciones de clientes y filtro de clave interna) consumen propiedades ya externalizadas; no se modifica lógica de negocio.
- El servicio sigue arrancando con credenciales opcionales ausentes (modo degradado actual).

### 3. Frontend: configuración en runtime y cliente

- Crear `frontend/src/config/runtimeConfig.js` con funciones `getApiUrl()` y `getAuditApiUrl()` que resuelven, en orden: `window.__URBANPULSE_CONFIG__` (configuración inyectada por el contenedor), `import.meta.env.VITE_API_URL`/`VITE_AUDIT_API_URL` (compatibilidad con desarrollo/build actual) y los valores por defecto `http://localhost:8080` y `http://localhost:8082`.
- Sustituir los accesos directos a `import.meta.env` en `frontend/src/services/api.js`, `services/notificationService.js`, `services/auditService.js`, `components/Map/IncidentDetailModal.jsx` y `components/Map/IncidentReportsSection.jsx` por las funciones anteriores, manteniendo JSDoc.
- Cargar `/config.js` en `frontend/index.html` antes del script principal y crear `frontend/public/config.js` por defecto (vacío) para que `npm run dev` y los tests no fallen.
- Añadir `frontend/src/config/runtimeConfig.test.js` para verificar la precedencia configuración runtime > variables de build > defaults.

### 4. Dockerfiles y artefactos de imagen

- Crear `Backend/Dockerfile` multi-stage: build con `maven:3.9.9-eclipse-temurin-21` (`mvn clean package -DskipTests`), runtime con `eclipse-temurin:21-jre-alpine`, usuario no root, `EXPOSE 8080`, `HEALTHCHECK` con `wget` sobre `/actuator/health` usando `${SERVER_PORT:-8080}` y `ENTRYPOINT ["java","-jar","app.jar"]`.
- Crear `external-data-service/Dockerfile` multi-stage equivalente (artefacto `external-data-service-0.1.0.jar`), puerto `8081`, healthcheck sobre `/actuator/health`.
- Crear `frontend/Dockerfile` multi-stage: build con `node:20-alpine` (`npm ci` y `npm run build`), runtime con `nginx:1.27-alpine`; copiar `dist` y configuración de Nginx; añadir script de entrada en `/docker-entrypoint.d/` que genere `/usr/share/nginx/html/config.js` a partir de `VITE_API_URL` y `VITE_AUDIT_API_URL` con defaults locales; `EXPOSE 80` y healthcheck con `wget`.
- Crear `frontend/nginx.conf` con fallback SPA (`try_files $uri $uri/ /index.html`) y cabeceras `no-cache` para `/config.js`.
- Crear `.dockerignore` en `Backend/`, `external-data-service/` y `frontend/` para excluir `target`, `node_modules`, `dist`, `coverage`, `.git`, `.env`, `uploads` y artefactos de desarrollo.

### 5. Docker Compose y `.env.example`

- Modificar `docker-compose.yml`:
  - Añadir healthcheck a `external-mongo` (ping con `mongosh`) para poder usar `condition: service_healthy`.
  - Añadir servicio `external-data-service` (`build: ./external-data-service`), con variables de entorno externalizadas, puerto `${EXTERNAL_DATA_SERVICE_PORT:-8081}:8081`, dependencia de `external-mongo` saludable y red `urbanpulse_network`.
  - Añadir servicio `backend` (`build: ./Backend`), con datasource apuntando a `postgres:5432`, credenciales desde `${POSTGRES_*}`, JWT, CORS, RabbitMQ, Cloudinary, integraciones externas y `EXTERNAL_DATA_SERVICE_URL` apuntando a `external-data-service:8081`; puerto `${BACKEND_PORT:-8080}:8080`, dependencias saludables de `postgres` y `rabbitmq`, volumen `backend_uploads:/app/uploads`.
  - Añadir servicio `frontend` (`build: ./frontend`), con `VITE_API_URL` y `VITE_AUDIT_API_URL` en runtime, puerto `${FRONTEND_PORT:-5173}:80` y dependencia de `backend` saludable.
  - Mantener sin cambios `audit-service` (perfil `audit`) y el stack de observabilidad.
- Actualizar `.env.example` como catálogo completo y alineado: puertos publicados (`BACKEND_PORT`, `EXTERNAL_DATA_SERVICE_PORT`, `FRONTEND_PORT`), PostgreSQL (fuente única para Compose), variables del Backend (`SPRING_DATASOURCE_*` para ejecución local, `JWT_SECRET`, `JWT_EXPIRATION`, `CORS_ALLOWED_ORIGINS`, `APP_UPLOAD_DIR`, `MAX_FILE_SIZE`, `MAX_REQUEST_SIZE`, `MALAGA_OPENDATA_*`, `NOMINATIM_BASE_URL`, `EXTERNAL_CONTEXT_TRAFFIC_URL`, `EXTERNAL_CONTEXT_TIMEOUT_MS`, `EXTERNAL_DATA_TIMEOUT_MS`, `AUDIT_OUTBOX_*`), variables de `external-data-service` (`EXTERNAL_DATA_MONGO_URI`, `EXTERNAL_INTERNAL_API_KEY`, `AEMET_API_KEY`, `AEMET_MUNICIPIO`, `AEMET_BASE_URL`, `AEMET_CONNECT_TIMEOUT_MS`, `AEMET_READ_TIMEOUT_MS`, `AEMET_REFRESH_MS`, `EMT_CATALOG_URL`, `EMT_ARRIVALS_URL`, `EMT_CONNECT_TIMEOUT_MS`, `EMT_READ_TIMEOUT_MS`, `EMT_REFRESH_MS`, `EMT_MAX_AGE_MS`, `EMT_MAX_CONCURRENCY`, `CONTEXT_DEFAULT_RADIUS_METERS`), Cloudinary, RabbitMQ, auditoría y frontend (`VITE_API_URL`, `VITE_API_URL` por defecto local además del existente `VITE_AUDIT_API_URL`), sin secretos reales.

### 6. Documentación

- Actualizar `docs/development.md`: catálogo de variables de entorno, creación de `.env`, arranque del stack completo con `docker compose up -d --build`, comprobación de salud y convivencia con el flujo local (`mvn spring-boot:run`, `npm run dev`, tests).
- Actualizar `docs/deployment.md`: corregir el catálogo de variables obsoletas (`PORT`, `DB_*`, etc.) por las variables reales, documentar construcción individual de las tres imágenes (`docker build`), ejecución con Compose, perfil `prod` y requisitos de secretos, puertos, healthchecks y configuración runtime del frontend.
- Crear `docs/ADR/ADR-27-12-factor-contenedores-y-configuracion-por-entorno.md` (ya redactado) y actualizar el índice `docs/ADR/README.md`; revisar `README.md` para alinear la referencia a Docker Compose si procede.

### 7. Verificación

- Ejecutar `cd Backend && mvn clean test` y `cd external-data-service && mvn clean test`.
- Ejecutar `cd frontend && npm test`, `npm run lint` y `npm run build`.
- Validar imágenes y arranque con `docker compose config`, `docker compose build`, `docker compose up -d` y `docker compose ps` (estado `healthy`), comprobando `/actuator/health` de Backend y external-data-service, la raíz y una ruta interna del frontend, y que `/config.js` refleja las variables runtime.
- Verificar el rechazo de arranque del Backend con `SPRING_PROFILES_ACTIVE=prod` y secretos por defecto/ausentes, y el arranque correcto con secretos válidos.

## Decisiones

- **Variables de entorno con defaults de desarrollo y validador de producción** — sigue 12-Factor y mantiene el flujo local/tests sin configuración; se descarta configuración centralizada o gestor de secretos por complejidad fuera de alcance. Reflejado en [ADR-27](../../docs/ADR/ADR-27-12-factor-contenedores-y-configuracion-por-entorno.md).
- **Frontend con configuración inyectada al arrancar el contenedor** — permite una única imagen reutilizable por entorno; se descarta hornear `VITE_*` en el build por entorno (obligaría a reconstruir imágenes) y se mantiene `import.meta.env` como fallback de desarrollo.
- **Dockerfiles multi-stage con build Maven/Node y runtime Alpine/Nginx** — construcciones autocontenidas, imágenes ligeras y coherentes con `audit-service`; se descarta copiar artefactos precompilados desde el host (dependería de tener Java/Node instalados y rompería la reproducibilidad).
- **Compose con arranque por defecto de los tres servicios y healthchecks** — cumple el alcance acordado y evita arranques prematuros; se descarta el uso de perfiles para estos servicios.
- **Puertos publicados por variables `BACKEND_PORT`, `EXTERNAL_DATA_SERVICE_PORT` y `FRONTEND_PORT`** — permiten cambiar el puerto expuesto sin tocar archivos; los servicios Java mantienen `SERVER_PORT` configurable para ejecución directa y Compose fija el puerto interno por defecto (`8080`/`8081`) y Nginx escucha en `80`.
- **Validación estricta solo en Backend con perfil `prod`** — acordado en spec; `external-data-service` mantiene su degradación controlada y el frontend usa defaults locales si faltan URLs.

## Riesgos

- **Tests existentes acoplados a constructores o valores por defecto** — mitigación: conservar constructores sobrecargados, inicializar campos `@Value` con el default y ejecutar las suites completas tras cada cambio.
- **Healthcheck basado en `wget` en imágenes Alpine** — mitigación: usar utilidades de BusyBox presentes en `eclipse-temurin:jre-alpine` y `nginx:alpine` y verificarlo durante la construcción de imágenes; si faltara, instalar `curl` o usar alternativa disponible.
- **Cacheo de `/config.js` en navegador** — mitigación: cabecera `Cache-Control: no-store` en Nginx para ese archivo.
- **Variables con caracteres especiales en `.env`/Compose** — mitigación: documentar el entrecomillado/escape necesario y evitar interpolaciones innecesarias en `docker-compose.yml`.
- **Docker no disponible en el entorno de ejecución** — mitigación: validar al menos `docker compose config` y los tests; si el daemon está activo, ejecutar build/up y documentar evidencias. Si no, dejar constancia explícita en la entrega.
- **Duplicación de defaults entre `application.properties` y el validador de producción** — mitigación: centralizar las constantes de defaults de desarrollo en el validador y mantenerlas alineadas con las propiedades; cubrirlas con tests.

## Cobertura de requisitos

| Requisito | Dónde se cubre |
| --- | --- |
| RF-1, RF-2 | `application.properties`, `SecurityConfig`, clientes/servicios con timeouts inyectados |
| RF-3 | `external-data-service/application.yml` y `application-dev.yml` |
| RF-4, RF-10 | `runtimeConfig.js`, `index.html`, `public/config.js` y script de entrada de la imagen frontend |
| RF-5 | Placeholders `${VARIABLE:default}` en propiedades y variables en Compose |
| RF-6 | Defaults de desarrollo y suites de tests existentes |
| RF-7, RF-8, RF-9 | `ProductionSecretsValidator` con `@Profile("prod")` y tests asociados |
| RF-11 | Arranque sin credenciales opcionales en `external-data-service` |
| RF-12 | Tres Dockerfiles multi-stage |
| RF-13, RF-14, RF-15, RF-16 | Servicios y puertos en `docker-compose.yml` |
| RF-17, RF-18, RF-19, RF-20 | Healthchecks en Dockerfiles y `depends_on` con `service_healthy` |
| RF-21 | `frontend/nginx.conf` con fallback SPA |
| RF-22 | `.dockerignore` y variables inyectadas en runtime |
| RF-23, RF-24, RF-25 | `.env.example` y servicios de `docker-compose.yml` alineados |
| RF-26, RF-27, RF-28 | `docs/development.md`, `docs/deployment.md` y revisión de `README.md` |

## Estrategia de tests

- **Backend (`mvn clean test`)**: toda la suite existente sin variables de entorno adicionales; nuevos tests unitarios de `ProductionSecretsValidator` (perfil `prod` con secreto/contraseña ausentes o por defecto falla con mensaje que no filtra el valor; con valores seguros arranca) y de CORS configurable en `SecurityConfigTest` (valor por defecto y lista separada por comas).
- **external-data-service (`mvn clean test`)**: suite existente completa; verificación de que los placeholders y defaults de `application.yml` mantienen el comportamiento actual.
- **Frontend (`npm test`, `npm run lint`, `npm run build`)**: tests de `runtimeConfig` (precedencia runtime > build > default), suite existente y lint; build de producción correcto.
- **Contenedores (verificación manual/CLI)**: `docker compose config`, construcción de las tres imágenes, `docker compose up -d` con `.env` copiado de `.env.example`, comprobación de `healthy` en `docker compose ps`, endpoints de salud, raíz y ruta interna del frontend, contenido de `/config.js` con variables runtime, y prueba de fallo/arranque del Backend con `SPRING_PROFILES_ACTIVE=prod`.
