# Feature 021 — T07: Docker Compose y `.env.example` alineados

**Fecha:** 2026-12-31
**Rama:** `chore/125-12-factor-dockerfiles`
**Estado:** implementación completada, configuración validada y stack aislado verificado en estado saludable; validación de criterios de aceptación de `spec.md` pendiente (reservada a fase posterior).

## Alcance ejecutado

Se ha implementado exclusivamente la tarea **T07** del plan de la feature 021 (`features/021-12-factor-y-dockerfiles/tasks.md`), sin tocar `audit-service`, el stack de observabilidad ni los Dockerfiles de los servicios.

## Cambios por subtarea

### 1. Healthcheck de `external-mongo`

- Añadido healthcheck con `mongosh --eval "db.adminCommand('ping').ok" --quiet` (`interval: 10s`, `timeout: 5s`, `retries: 5`), igual que `mongo-audit`, para permitir `depends_on` con `condition: service_healthy`.

### 2. Servicio `external-data-service`

- `build: ./external-data-service`, `container_name: urbanpulse_external_data_service` y red `urbanpulse_network`.
- `EXTERNAL_DATA_MONGO_URI` apuntando a `mongodb://external-mongo:27017/urbanpulse_external`.
- Variables de AEMET, EMT, clave interna y contexto inyectadas desde entorno con sus valores por defecto.
- Puerto `${EXTERNAL_DATA_SERVICE_PORT:-8081}:8081`.
- `depends_on` de `external-mongo` con `condition: service_healthy`.

### 3. Servicio `backend`

- `build: ./Backend`, `container_name: urbanpulse_backend` y red `urbanpulse_network`.
- Datasource `jdbc:postgresql://postgres:5432/${POSTGRES_DB:-urban_pulse_db}` con credenciales tomadas de `POSTGRES_USER` y `POSTGRES_PASSWORD`.
- Variables externalizadas del Backend: JWT, CORS, carga de archivos, Málaga Open Data, Nominatim, contexto externo, outbox de auditoría, Cloudinary y RabbitMQ, con sus defaults.
- `EXTERNAL_DATA_SERVICE_URL=http://external-data-service:8081` y RabbitMQ apuntando a `rabbitmq:5672`.
- Puerto `${BACKEND_PORT:-8080}:8080`, volumen `backend_uploads:/app/uploads` y `depends_on` saludable de `postgres` y `rabbitmq`.

### 4. Servicio `frontend`

- `build: ./frontend`, `container_name: urbanpulse_frontend` y red `urbanpulse_network`.
- `VITE_API_URL` y `VITE_AUDIT_API_URL` inyectadas en runtime al arrancar el contenedor.
- Puerto `${FRONTEND_PORT:-5173}:80` y `depends_on` de `backend` con `condition: service_healthy`.

### 5. `.env.example`

- Reorganizado como catálogo completo y alineado con Compose: puertos publicados (`BACKEND_PORT`, `EXTERNAL_DATA_SERVICE_PORT`, `FRONTEND_PORT`), PostgreSQL, `SPRING_DATASOURCE_*` para ejecución local, variables del Backend, Cloudinary, RabbitMQ, `external-data-service` (AEMET y EMT completos, incluida `AEMET_MUNICIPIO`, timeouts, `EMT_MAX_AGE_MS`, `EMT_MAX_CONCURRENCY` y `CONTEXT_DEFAULT_RADIUS_METERS`), auditoría y frontend (`VITE_API_URL`, `VITE_AUDIT_API_URL`).
- Corregido `EMT_ARRIVALS_URL` para incluir la plantilla `?stopCode={stopCode}`.
- Sin secretos reales; credenciales opcionales vacías.

## Verificación

- `docker compose config --quiet` sin `.env`: OK.
- `docker compose --env-file .env.example config --quiet`: OK.
- Comprobación de valores interpolados: `EMT_ARRIVALS_URL` conserva `?stopCode={stopCode}`, `SPRING_DATASOURCE_URL` apunta a `postgres:5432`, `EXTERNAL_DATA_SERVICE_URL` a `external-data-service:8081`, `EXTERNAL_DATA_MONGO_URI` a `external-mongo:27017`, `RABBITMQ_HOST` a `rabbitmq`, `VITE_API_URL` a `http://localhost:8080` y los puertos publicados son `8080`, `8081` y `5173`.
- `docker compose build backend external-data-service frontend`: **BUILD SUCCESS** para las tres imágenes.
- Arranque con `.env` copiado de `.env.example` en proyecto aislado `urbanpulse-t07` (con override temporal de nombres y puertos para no alterar el stack local ya existente): `docker compose ps` muestra estado `healthy` en `postgres`, `rabbitmq`, `external-mongo`, `backend`, `external-data-service` y `frontend`.
- `/actuator/health` de Backend y `external-data-service`: HTTP 200.
- Raíz `/` y ruta interna `/incidencias/123` del frontend: HTTP 200 con `Content-Type: text/html`.
- `/config.js` del frontend devuelve las URLs runtime por defecto y la cabecera `Cache-Control: no-store`.
- Recursos de prueba eliminados (`docker compose down -v`, `.env` temporal, override temporal e imágenes `urbanpulse-t07-*`); el stack local preexistente no se modificó.
- Casilla principal de T07 y casilla de validación contra criterios de aceptación de `spec.md` permanecen sin marcar.

## Siguiente paso

T08: Documentación de desarrollo, despliegue y cierre documental.
