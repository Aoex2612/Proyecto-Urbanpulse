# Guía de despliegue — UrbanPulse

Esta guía técnica describe el proceso y la estrategia recomendada para desplegar la plataforma **UrbanPulse** en diferentes entornos (pruebas, *staging* y producción), asegurando despliegues reproducibles, automatizables, consistentes y con tiempo de inactividad mínimo (*zero downtime*).

---

## 1. Objetivo

Establecer un flujo estandarizado para la compilación, empaquetado, contenerización, publicación y ejecución de los servicios de UrbanPulse (Backend Spring Boot, `external-data-service`, Frontend React/Vite servido con Nginx y su infraestructura asociada: PostgreSQL, MongoDB externo, RabbitMQ y auditoría opcional), permitiendo despliegues controlados, monitorizados y con capacidad de reversión (*rollback*).

---

## 2. Requisitos previos

Para construir y ejecutar con contenedores basta con disponer de:

- **Docker Engine & Docker Compose:** Versión 2+. Los Dockerfiles son multi-stage autocontenidos y no requieren tener instalados los runtimes en la máquina anfitriona.
- **Git:** Control de versiones para trazabilidad de tags y commits.

Para el flujo de desarrollo local o la publicación manual de imágenes también se requiere:

- **Java Development Kit (JDK):** Versión 21 (LTS).
- **Apache Maven:** Versión 3.9 o superior.
- **Node.js & npm:** Versión 20 LTS.
- **Acceso a un registro de contenedores:** Docker Hub o GitHub Container Registry (`ghcr.io`).
- **Acceso al entorno de despliegue:** Acceso SSH / VPS o servidor de despliegue.

---

## 3. Preparar la aplicación

Antes de construir las imágenes o generar una nueva versión de producción, es obligatorio sincronizar el código y superar el ciclo de validación:

### 3.1. Sincronizar el repositorio local
```bash
git switch develop
git pull
```

### 3.2. Ejecutar las pruebas unitarias y de integración
```bash
# Backend (JUnit + JaCoCo)
cd Backend
mvn test

# Microservicio de datos externos
cd ../external-data-service
mvn test

# Frontend (Vitest)
cd ../frontend
npm test
```

### 3.3. Ejecutar la validación completa del proyecto
```bash
# Backend (validación completa y verificación de plugins)
cd ../Backend
mvn verify

# Frontend (análisis estático y linter)
cd ../frontend
npm run lint
```

### 3.4. Generar los artefactos de la aplicación (opcional)

Los Dockerfiles construyen los artefactos dentro de sus propias etapas de build, por lo que no es obligatorio generarlos en el host. Si se desea una compilación local previa:

```bash
# Backend
cd Backend
mvn clean package -DskipTests
# Resultado: Backend/target/Backend-0.1.0.jar

# Microservicio de datos externos
cd ../external-data-service
mvn clean package -DskipTests
# Resultado: external-data-service/target/external-data-service-0.1.0.jar

# Frontend
cd ../frontend
npm run build
# Resultado: frontend/dist/
```

---

## 4. Construcción y publicación de imágenes Docker

Cada componente dispone de un `Dockerfile` multi-stage construible de forma independiente y de un `.dockerignore` que excluye artefactos de desarrollo, `.env*` y secretos.

### 4.1. Construir las imágenes

Se recomienda etiquetar siempre las imágenes con la versión semántica explícita del proyecto, evitando depender exclusivamente de la etiqueta `latest`:

```bash
# Imagen del Backend (Maven 3.9.9 / Temurin 21 JRE Alpine, usuario no root)
docker build -t ghcr.io/aoex2612/urbanpulse-backend:0.1.0 ./Backend

# Imagen de external-data-service (Maven 3.9.9 / Temurin 21 JRE Alpine, usuario no root)
docker build -t ghcr.io/aoex2612/urbanpulse-external-data-service:0.1.0 ./external-data-service

# Imagen del Frontend (Node 20 build / Nginx 1.27 Alpine con configuración runtime)
docker build -t ghcr.io/aoex2612/urbanpulse-frontend:0.1.0 ./frontend
```

> [!TIP]
> Ejemplos de versionado para trazabilidad:
> - `urbanpulse-backend:0.1.0`
> - `urbanpulse-external-data-service:0.1.0`
> - `urbanpulse-frontend:0.1.0`

### 4.2. Probar las imágenes localmente

Antes de publicar cualquier imagen en el registro, validar que arranca y responde correctamente:

```bash
# Backend (puerto interno 8080)
docker run --rm -p 8080:8080 \
  -e SPRING_DATASOURCE_URL=jdbc:postgresql://host.docker.internal:5432/urban_pulse_db \
  -e SPRING_DATASOURCE_USERNAME=admin \
  -e SPRING_DATASOURCE_PASSWORD=database \
  -e RABBITMQ_HOST=host.docker.internal \
  ghcr.io/aoex2612/urbanpulse-backend:0.1.0

# El endpoint de salud debe responder 200
curl -f http://localhost:8080/actuator/health
```

```bash
# external-data-service (puerto interno 8081)
docker run --rm -p 8081:8081 \
  -e EXTERNAL_DATA_MONGO_URI=mongodb://host.docker.internal:27017/urbanpulse_external \
  ghcr.io/aoex2612/urbanpulse-external-data-service:0.1.0

curl -f http://localhost:8081/actuator/health
```

```bash
# Frontend (Nginx escucha en el puerto 80)
docker run --rm -p 5173:80 \
  -e VITE_API_URL=http://localhost:8080 \
  -e VITE_AUDIT_API_URL=http://localhost:8082 \
  ghcr.io/aoex2612/urbanpulse-frontend:0.1.0

# Verificar la configuración runtime generada al arrancar
curl -f http://localhost:5173/config.js
```

### 4.3. Publicar las imágenes en el registro de contenedores

Autenticarse en el registro:

```bash
docker login ghcr.io
```

Subir las imágenes construidas:

```bash
docker push ghcr.io/aoex2612/urbanpulse-backend:0.1.0
docker push ghcr.io/aoex2612/urbanpulse-external-data-service:0.1.0
docker push ghcr.io/aoex2612/urbanpulse-frontend:0.1.0
```

---

## 5. Variables de entorno y configuración

La configuración sensible de cada entorno **no debe incluirse** en el código fuente ni quedar horneada dentro de las imágenes Docker. El mismo contenedor debe servir para todos los entornos ajustando únicamente sus variables externas. La plantilla `/.env.example` es el catálogo completo y alineado con `docker-compose.yml`.

> [!NOTE]
> En `.env`, entrecomilla los valores con caracteres especiales y escapa el símbolo `$` como `$$` para evitar interpolaciones no deseadas de Docker Compose.

### 5.1. Puertos y orquestación

| Variable | Propósito | Valor por defecto | Obligatoria en producción |
| :--- | :--- | :--- | :--- |
| `BACKEND_PORT` | Puerto host publicado del Backend | `8080` | No |
| `EXTERNAL_DATA_SERVICE_PORT` | Puerto host publicado de `external-data-service` | `8081` | No |
| `FRONTEND_PORT` | Puerto host publicado del frontend | `5173` | No |
| `POSTGRES_PORT` | Puerto host publicado de PostgreSQL | `5432` | No |
| `EXTERNAL_MONGO_PORT` | Puerto host publicado de `external-mongo` | `27017` | No |
| `RABBITMQ_PORT` | Puerto host AMQP de RabbitMQ | `5672` | No |
| `RABBITMQ_MANAGEMENT_PORT` | Puerto host de la consola de gestión de RabbitMQ | `15672` | No |
| `AUDIT_MONGO_PORT` | Puerto host publicado de `mongo-audit` | `27018` | No |
| `AUDIT_SERVICE_PORT` | Puerto host publicado de `audit-service` (perfil `audit`) | `8082` | No |

> [!NOTE]
> Los servicios Java aceptan además `SERVER_PORT` (`8080` en Backend y `8081` en `external-data-service` por defecto) para ejecución directa. En Docker Compose el puerto interno es fijo (`8080`/`8081`) y los healthchecks de los Dockerfiles lo consultan mediante `SERVER_PORT`; la publicación en el host se controla con `BACKEND_PORT` y `EXTERNAL_DATA_SERVICE_PORT`.

### 5.2. PostgreSQL y conexión del Backend

| Variable | Propósito | Valor por defecto | Obligatoria en producción |
| :--- | :--- | :--- | :--- |
| `POSTGRES_DB` | Nombre de la base de datos | `urban_pulse_db` | No |
| `POSTGRES_USER` | Usuario de PostgreSQL | `admin` | No |
| `POSTGRES_PASSWORD` | Contraseña de PostgreSQL | `database` | Sí |
| `SPRING_DATASOURCE_URL` | URL JDBC para ejecución local fuera de Compose | `jdbc:postgresql://localhost:5432/urban_pulse_db` | No (Compose fija `postgres:5432`) |
| `SPRING_DATASOURCE_USERNAME` | Usuario JDBC local | `admin` | No (Compose toma `POSTGRES_USER`) |
| `SPRING_DATASOURCE_PASSWORD` | Contraseña JDBC local; validada por el perfil `prod` | `database` | Sí |

### 5.3. Backend

| Variable | Propósito | Valor por defecto | Obligatoria en producción |
| :--- | :--- | :--- | :--- |
| `JWT_SECRET` | Secreto de firma de JWT (mínimo 32 caracteres); validado por el perfil `prod` | `change-me-jwt-secret-min-32-chars` | Sí |
| `JWT_EXPIRATION` | Expiración del token en milisegundos | `86400000` | No |
| `CORS_ALLOWED_ORIGINS` | Orígenes permitidos separados por comas | `http://localhost:5173` | Recomendada (origen real del frontend) |
| `APP_UPLOAD_DIR` | Directorio de archivos multimedia | `uploads` (`/app/uploads` en contenedor) | No |
| `MAX_FILE_SIZE` | Tamaño máximo por archivo | `5MB` | No |
| `MAX_REQUEST_SIZE` | Tamaño máximo por petición | `5MB` | No |
| `MALAGA_OPENDATA_BASE_URL` | URL base de Datos Abiertos de Málaga | `https://datosabiertos.malaga.eu` | No |
| `MALAGA_OPENDATA_ENDPOINT_PATH` | Ruta del endpoint CKAN | `/api/action/datastore_search` | No |
| `MALAGA_OPENDATA_TIMEOUT_MS` | Timeout de Datos Abiertos en ms | `3000` | No |
| `NOMINATIM_BASE_URL` | URL de geocodificación inversa | `https://nominatim.openstreetmap.org/reverse` | No |
| `EXTERNAL_DATA_SERVICE_URL` | URL de `external-data-service` | `http://localhost:8081` (Compose: `http://external-data-service:8081`) | No |
| `EXTERNAL_INTERNAL_API_KEY` | Clave interna compartida con `external-data-service` (`X-Internal-Api-Key`) | vacío en la app / `change-me` en `.env.example` | Recomendada |
| `EXTERNAL_DATA_TIMEOUT_MS` | Timeout hacia `external-data-service` en ms | `3000` | No |
| `EXTERNAL_CONTEXT_TRAFFIC_URL` | URL de datos de tráfico | `https://datosabiertos.malaga.eu/recursos/transporte/trafico/tramos/lineasTrafico.geojson` | No |
| `EXTERNAL_CONTEXT_TIMEOUT_MS` | Timeout del contexto externo en ms | `3000` | No |
| `AUDIT_OUTBOX_CONFIRM_TIMEOUT_MS` | Timeout de confirmación del outbox en ms | `5000` | No |
| `AUDIT_OUTBOX_PUBLISH_DELAY_MS` | Retardo de publicación del outbox en ms | `5000` | No |
| `CLOUDINARY_CLOUD_NAME` | Cloud name de Cloudinary | vacío | Opcional (necesaria para almacenamiento en Cloudinary) |
| `CLOUDINARY_API_KEY` | API key de Cloudinary | vacío | Opcional |
| `CLOUDINARY_API_SECRET` | API secret de Cloudinary | vacío | Opcional |
| `CLOUDINARY_FOLDER` | Carpeta de almacenamiento en Cloudinary | `urbanpulse/incidents` | No |
| `CLOUDINARY_TIMEOUT_MS` | Timeout de Cloudinary en ms | `5000` | No |
| `RABBITMQ_HOST` | Host de RabbitMQ | `localhost` (Compose: `rabbitmq`) | No |
| `RABBITMQ_USER` | Usuario de RabbitMQ | `urbanpulse` | Recomendada |
| `RABBITMQ_PASSWORD` | Contraseña de RabbitMQ | `change-me` en `.env.example` / `urbanpulse_dev` en la app | Recomendada |

### 5.4. external-data-service (AEMET y EMT)

| Variable | Propósito | Valor por defecto | Obligatoria en producción |
| :--- | :--- | :--- | :--- |
| `EXTERNAL_DATA_MONGO_URI` | URI de MongoDB | `mongodb://localhost:27017/urbanpulse_external` (Compose: `mongodb://external-mongo:27017/urbanpulse_external`) | No |
| `AEMET_API_KEY` | Clave de la API de AEMET (arranque degradado si falta) | vacío | Opcional |
| `AEMET_MUNICIPIO` | Código de municipio de AEMET | `29067` | No |
| `AEMET_BASE_URL` | URL base de AEMET | `https://opendata.aemet.es/opendata` | No |
| `AEMET_CONNECT_TIMEOUT_MS` | Timeout de conexión con AEMET en ms | `3000` | No |
| `AEMET_READ_TIMEOUT_MS` | Timeout de lectura de AEMET en ms | `3000` | No |
| `AEMET_REFRESH_MS` | Intervalo de refresco de AEMET en ms | `3600000` | No |
| `EMT_CATALOG_URL` | URL del catálogo de líneas y paradas de EMT | `https://datosabiertos.malaga.eu/recursos/transporte/EMT/EMTlineasYParadas/lineasyparadas.geojson` | No |
| `EMT_ARRIVALS_URL` | Plantilla de llegadas de EMT (debe incluir `{stopCode}`) | `https://www.emtmalaga.es/emt-no-oficial-api/api/GetEstimacionesByStopCode?stopCode={stopCode}` | No |
| `EMT_CONNECT_TIMEOUT_MS` | Timeout de conexión con EMT en ms | `3000` | No |
| `EMT_READ_TIMEOUT_MS` | Timeout de lectura de EMT en ms | `3000` | No |
| `EMT_REFRESH_MS` | Intervalo de refresco de EMT en ms | `180000` | No |
| `EMT_MAX_AGE_MS` | Antigüedad máxima de datos EMT en ms | `300000` | No |
| `EMT_MAX_CONCURRENCY` | Concurrencia máxima de peticiones EMT | `4` | No |
| `CONTEXT_DEFAULT_RADIUS_METERS` | Radio por defecto de búsqueda de paradas en metros | `1000` | No |

### 5.5. Auditoría y frontend

| Variable | Propósito | Valor por defecto | Obligatoria en producción |
| :--- | :--- | :--- | :--- |
| `AUDIT_MONGO_DB` | Base de datos de auditoría | `urbanpulse_audit` | No |
| `AUDIT_MONGO_USER` | Usuario de MongoDB de auditoría | `audit_user` | Recomendada |
| `AUDIT_MONGO_PASSWORD` | Contraseña de MongoDB de auditoría | `change-me` | Recomendada |
| `AUDIT_MONGO_URI` | URI de MongoDB de auditoría para ejecución local | `mongodb://audit_user:change-me@localhost:27018/urbanpulse_audit?authSource=admin` | No (Compose la construye) |
| `AUDIT_CORS_ALLOWED_ORIGINS` | Orígenes permitidos para `audit-service` | `http://localhost:5173` | Recomendada |
| `VITE_API_URL` | URL pública del Backend inyectada al arrancar el contenedor del frontend | `http://localhost:8080` | Sí |
| `VITE_AUDIT_API_URL` | URL pública del servicio de auditoría inyectada al arrancar el contenedor | `http://localhost:8082` | Recomendada (si se despliega auditoría) |

### 5.6. Perfil de producción y requisitos de secretos

- Activar el perfil de producción con `SPRING_PROFILES_ACTIVE=prod` (el perfil `dev` usa H2 en memoria y el perfil por defecto usa PostgreSQL con valores de desarrollo).
- Con el perfil `prod` activo, `ProductionSecretsValidator` rechaza el arranque del Backend si `JWT_SECRET` o `SPRING_DATASOURCE_PASSWORD` están vacíos o coinciden con los defaults de desarrollo (`change-me-jwt-secret-min-32-chars` y `database`). El error identifica la variable (`JWT_SECRET` o `SPRING_DATASOURCE_PASSWORD`) sin exponer su valor.
- En Docker Compose, el Backend recibe `SPRING_DATASOURCE_PASSWORD` a partir de `POSTGRES_PASSWORD` y `JWT_SECRET` desde `.env`; asegúrate de definir valores seguros en ambos. Para activar el perfil `prod` en Compose, añadir un override que declare `SPRING_PROFILES_ACTIVE: prod` en el servicio `backend`.

Ejemplo de arranque en producción con el perfil activo:

```bash
docker run --rm -p 8080:8080 \
  -e SPRING_PROFILES_ACTIVE=prod \
  -e JWT_SECRET="<secreto-largo-y-aleatorio>" \
  -e SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/urban_pulse_db \
  -e SPRING_DATASOURCE_USERNAME=admin \
  -e SPRING_DATASOURCE_PASSWORD="<contraseña-segura>" \
  ghcr.io/aoex2612/urbanpulse-backend:0.1.0
```

Si los secretos faltan o son los de desarrollo, el proceso termina con error de arranque; si son válidos, el contenedor pasa a `healthy` a través de `/actuator/health`.

---

## 6. Despliegue con Docker Compose (Pruebas, Staging y Producción)

Actualmente, **UrbanPulse** utiliza **Docker Compose** como motor de orquestación y despliegue para todos sus entornos (desarrollo local, pruebas/staging y servidores de producción en VPS o instancias cloud). El archivo `docker-compose.yml` de la raíz es la fuente de verdad de la orquestación.

### 6.1. Servicios definidos

| Servicio | Construcción / Imagen | Puerto host por defecto | Healthcheck | Depende de |
| :--- | :--- | :--- | :--- | :--- |
| `postgres` | `postgres:16-alpine` | `${POSTGRES_PORT:-5432}:5432` | `pg_isready` | — |
| `external-mongo` | `mongo:7` | `${EXTERNAL_MONGO_PORT:-27017}:27017` | `mongosh` ping | — |
| `rabbitmq` | `rabbitmq:3.13-management-alpine` | `${RABBITMQ_PORT:-5672}:5672` y `${RABBITMQ_MANAGEMENT_PORT:-15672}:15672` | `rabbitmq-diagnostics -q ping` | — |
| `external-data-service` | `build: ./external-data-service` | `${EXTERNAL_DATA_SERVICE_PORT:-8081}:8081` | `wget` sobre `/actuator/health` | `external-mongo` saludable |
| `backend` | `build: ./Backend` | `${BACKEND_PORT:-8080}:8080` | `wget` sobre `/actuator/health` | `postgres` y `rabbitmq` saludables |
| `frontend` | `build: ./frontend` | `${FRONTEND_PORT:-5173}:80` | `wget` sobre `/` | `backend` saludable |

- `backend` monta el volumen `backend_uploads:/app/uploads` para persistir archivos multimedia.
- `audit-service` (perfil `audit`), `mongo-audit` y el stack de observabilidad (Prometheus, Grafana, node-exporter) se mantienen disponibles sin cambios y no se inician en el arranque por defecto.
- Los tres servicios desplegables se construyen desde su código fuente; alternativamente pueden sustituirse por imágenes etiquetadas del registro mediante un archivo override.

### 6.2. Puesta en marcha en el servidor

1. **Configurar el entorno en el servidor:**

   Clonar el repositorio y crear `.env` a partir de la plantilla, ajustando los valores reales del entorno:

   ```bash
   cp .env.example .env
   # Editar .env con las claves y contraseñas reales
   nano .env
   ```

2. **Construir y levantar los servicios en segundo plano:**

   ```bash
   docker compose up -d --build
   ```

   `--build` construye las imágenes de `backend`, `external-data-service` y `frontend`. Si se usan imágenes ya publicadas en un registro, configurar su etiqueta en un override y ejecutar `docker compose pull` antes de `docker compose up -d`.

3. **Comprobar que todos los servicios están saludables:**

   ```bash
   docker compose ps
   ```

### 6.3. Configuración runtime del frontend

El contenedor del frontend ejecuta el script `/docker-entrypoint.d/40-urbanpulse-config.sh` al arrancar y genera `/usr/share/nginx/html/config.js` con `window.__URBANPULSE_CONFIG__` a partir de `VITE_API_URL` y `VITE_AUDIT_API_URL` (si faltan o están vacías, usa `http://localhost:8080` y `http://localhost:8082`). Por tanto:

- La misma imagen sirve para cualquier entorno sin reconstruirla; solo cambian las variables de entorno al iniciar el contenedor.
- `VITE_API_URL` debe ser una URL accesible desde el navegador del usuario (no un nombre interno de la red de Compose como `backend`).
- `CORS_ALLOWED_ORIGINS` del Backend debe incluir el origen público del frontend.
- Nginx añade `Cache-Control: no-store` a `/config.js` para evitar configuraciones cacheadas.
- Nginx aplica el fallback SPA (`try_files $uri $uri/ /index.html`), por lo que las recargas directas de rutas internas devuelven la aplicación.

Comprobación rápida:

```bash
curl -f http://localhost:5173/config.js
```

### 6.4. Comprobaciones y diagnóstico

```bash
# Estado y salud de los contenedores
docker compose ps

# Logs en tiempo real (todos los servicios)
docker compose logs -f

# Logs de un servicio concreto (por ejemplo backend)
docker compose logs -f backend

# Detener los servicios conservando volúmenes de datos
docker compose down
```

---

## 7. Estrategia de actualización y reversión (*Rollback*)

### 7.1. Actualización de versión

Con construcción local desde el repositorio:

```bash
git pull
docker compose build backend external-data-service frontend
docker compose up -d
docker compose ps
```

Con imágenes publicadas en un registro y etiquetadas por versión (mediante un override que sustituya `build` por `image`):

```bash
# Actualizar la etiqueta de versión en el override/entorno y descargar la nueva imagen
docker compose pull backend
docker compose up -d --no-deps backend
```

> Docker Compose sustituye el contenedor actualizado manteniendo intactos los volúmenes persistentes (`postgres_data`, `external_mongo_data`, `rabbitmq_data`, `backend_uploads`).

### 7.2. Rollback (Reversión ante fallos)

Si la nueva versión presenta anomalías o fallos críticos tras el despliegue, revertir a la versión estable anterior:

1. Restaurar la etiqueta de imagen anterior (o volver al commit previo y reconstruir con `docker compose build`) y reaplicar el servicio afectado:
   ```bash
   docker compose up -d --no-deps backend
   ```
2. Comprobar que los servicios responden con normalidad:
   ```bash
   docker compose ps
   docker compose logs --tail=50 backend
   ```

---

## 8. Comprobaciones posteriores al despliegue (*Post-Deployment*) y Health Checks

Tras finalizar el despliegue o actualización, el operador o el pipeline de CI/CD debe verificar:

1. **Disponibilidad:** Todos los contenedores se encuentran en estado `Up` y con estado de salud `healthy`:
   ```bash
   docker compose ps
   ```
2. **Conectividad a base de datos:** El backend conecta correctamente con PostgreSQL sin excepciones en el pool HikariCP.
3. **Respuesta de endpoints principales:**
   - Salud del Backend: `curl -f http://localhost:8080/actuator/health`
   - Salud de `external-data-service`: `curl -f http://localhost:8081/actuator/health`
   - Frontend: `curl -I http://localhost:5173/` y recarga directa de una ruta interna (por ejemplo `http://localhost:5173/incidencias/123`) devuelve `200` con `text/html`.
   - Configuración runtime del frontend: `curl -f http://localhost:5173/config.js` refleja las URLs configuradas y `Cache-Control: no-store`.
   - API: la API responde en `/api/auth/login` y endpoints de incidencias.
4. **Logs limpios:** No aparecen excepciones no controladas ni errores `FATAL` en los registros:
   ```bash
   docker compose logs --tail=100 backend
   docker compose logs --tail=100 external-data-service
   docker compose logs --tail=100 frontend
   ```
5. **Health checks:** Los Dockerfiles de Backend, `external-data-service` y frontend definen `HEALTHCHECK` con `wget`; Docker Compose espera a que las dependencias estén saludables (`condition: service_healthy`) antes de arrancar cada servicio. Una comprobación en estado `unhealthy` debe investigarse con los logs del contenedor.

---

## 9. Flujo general de despliegue

```text
  [ Nueva versión (release/0.1.0) ]
                 │
                 ▼
  [ Compilación y tests (mvn verify, mvn test, npm test, npm run lint) ]
                 │
                 ▼
  [ Construcción de las 3 imágenes Docker (backend, external-data-service, frontend) ]
                 │
                 ▼
  [ Publicación opcional en registro (docker push) ]
                 │
                 ▼
  [ Configuración de .env y secretos del entorno ]
                 │
                 ▼
  [ Despliegue con Docker Compose (up -d --build o pull + up -d) ]
                 │
                 ▼
  [ Comprobaciones posteriores (ps healthy, actuator/health, /config.js) ]
                 │
          ┌──────┴────────────────┐
          │ ¿Correcto?            │
          ▼                       ▼
   [ Producción OK ]      [ Problema detectado ]
                                  │
                                  ▼
                        [ Rollback inmediato ]
                        (versión anterior y up -d)
                                  │
                                  ▼
                        [ Versión anterior estable ]
```

---

## 10. Resumen de buenas prácticas de despliegue

1. **Nunca desplegar desde código sin revisar:** Solo desplegar código validado y fusionado mediante Pull Requests a las ramas principales.
2. **Imágenes inmutables con versión explícita:** Usar números de versión semánticos (ej. `:0.1.0`) y no depender exclusivamente de la etiqueta `:latest`.
3. **Cero secretos en imágenes o repositorios:** Inyectar claves y credenciales exclusivamente mediante variables de entorno en archivos `.env` protegidos en el servidor o gestores de secretos. Los `.dockerignore` excluyen `.env*`.
4. **Separación estricta de entornos:** El mismo binario/imagen Docker debe poder ejecutarse en desarrollo, pruebas y producción sin recompilar el código; en el frontend la configuración se inyecta al arrancar el contenedor.
5. **Automatización:** Delegar la validación, construcción y pruebas a pipelines de CI/CD (GitHub Actions).
6. **Health checks activos:** Configurar y verificar las comprobaciones de salud de los tres servicios (`/actuator/health` en Backend y `external-data-service`, raíz del frontend servido por Nginx).
7. **Estrategia de Rollback siempre definida:** Mantener las imágenes anteriores disponibles en el registro para una reversión inmediata cambiando la etiqueta.

> [!NOTE]
> **Evolución futura hacia orquestadores:** Aunque actualmente UrbanPulse se despliega íntegramente mediante **Docker y Docker Compose** por ajustarse de forma óptima a las necesidades de la fase actual y mantener la infraestructura simple, la arquitectura modular y desacoplada de microservicios contenerizados (OCI) está preparada para una transición limpia a plataformas como Kubernetes si en el futuro se requiere escalado horizontal masivo y alta disponibilidad multirregión.
