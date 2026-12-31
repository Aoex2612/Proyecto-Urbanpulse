# Guía de desarrollo — UrbanPulse

Esta guía técnica describe el proceso para configurar el entorno de trabajo, ejecutar la aplicación, pasar las pruebas de calidad y colaborar mediante el flujo de trabajo con Git y GitHub en el proyecto **UrbanPulse**.

---

## 1. Requisitos

Para trabajar en el desarrollo de UrbanPulse es necesario disponer en el equipo local de las siguientes herramientas:

- **Java Development Kit (JDK):** Versión 21 (LTS).
- **Apache Maven:** Versión 3.9 o superior.
- **Node.js:** Versión 20 LTS recomendada (mínimo v18).
- **npm:** Gestor de paquetes de Node (incluido con Node.js).
- **Docker & Docker Compose:** Versión 2+ (para el servicio de base de datos PostgreSQL).
- **Git:** Control de versiones.

> [!NOTE]
> No es necesario instalar PostgreSQL 16 directamente en el sistema operativo local si se ejecuta el servicio de base de datos mediante Docker Compose.

---

## 2. Preparar el entorno

### 2.1. Clonar el repositorio

Clonar el repositorio remoto y situarse en la raíz del proyecto:

```bash
git clone https://github.com/Aoex2612/Proyecto-Urbanpulse.git
cd Proyecto-Urbanpulse
```

### 2.2. Configuración de variables de entorno

Siguiendo las recomendaciones de *12-factor apps*, los valores sensibles y dependientes del entorno no deben subirse al repositorio Git y se inyectan mediante variables de entorno.

1. Crear el fichero local `.env` a partir de la plantilla de ejemplo:
   ```bash
   cp .env.example .env
   ```
2. Revisar las variables definidas en `.env` (puertos, PostgreSQL, Backend, `external-data-service`, RabbitMQ, Cloudinary, auditoría y frontend) y ajustar los valores si fuera necesario. El catálogo completo con propósito y valores por defecto está en la [sección 9](#9-variables-de-entorno-y-seguridad).
3. El fichero `.env` está en `.gitignore` y nunca debe subirse al repositorio. En Docker Compose sus valores se inyectan en los contenedores; los tests y el arranque local sin `.env` siguen funcionando gracias a los valores por defecto de desarrollo.

> [!NOTE]
> Si una variable contiene caracteres especiales, entrecomilla su valor en `.env`; si incluye el símbolo `$`, escápaló como `$$` para evitar interpolaciones no deseadas de Compose.

### 2.3. Arranque del stack completo con Docker Compose

El `docker-compose.yml` de la raíz orquesta la infraestructura y los tres servicios desplegables: PostgreSQL 16 (`postgres`), MongoDB externo (`external-mongo`), RabbitMQ (`rabbitmq`), `external-data-service`, `backend` y `frontend` (servido con Nginx). `audit-service` y el stack de observabilidad (Prometheus, Grafana, node-exporter) solo se despliegan si se solicita el perfil `audit` o se levantan explícitamente.

Con `.env` ya creado, construir y arrancar todo el stack en segundo plano:

```bash
docker compose up -d --build
```

Comprobar que todos los contenedores alcanzan estado `healthy` (el arranque espera a que PostgreSQL, RabbitMQ y `external-mongo` estén saludables antes de iniciar los servicios, y a que `backend` lo esté antes de `frontend`):

```bash
docker compose ps
```

Verificar los endpoints principales:

```bash
# Salud del Backend y del microservicio de datos externos
curl -f http://localhost:8080/actuator/health
curl -f http://localhost:8081/actuator/health

# Aplicación web (por defecto en el puerto 5173)
curl -I http://localhost:5173/
```

La configuración runtime del frontend se genera al arrancar el contenedor en `/config.js` a partir de `VITE_API_URL` y `VITE_AUDIT_API_URL` (por defecto `http://localhost:8080` y `http://localhost:8082`), sin necesidad de reconstruir la imagen.

Para consultar logs o detener el entorno:

```bash
docker compose logs -f backend
docker compose down
```

> [!NOTE]
> Para trabajar en local con hot reload, levanta solo la infraestructura y ejecuta los servicios con sus runtimes locales (secciones 3 y 4): `docker compose up -d postgres external-mongo rabbitmq`. Los tests (`mvn test`, `npm test`) no requieren contenedores ni variables de entorno adicionales.

---

## 3. Ejecutar la aplicación

UrbanPulse consta de una arquitectura desacoplada con backend en Spring Boot y frontend en React con Vite.

### 3.1. Backend (Spring Boot)

Con la base de datos PostgreSQL levantada y lista para recibir conexiones:

```bash
cd Backend
mvn spring-boot:run
```

La aplicación backend arrancará por defecto en `http://localhost:8080` utilizando la configuración definida para el entorno local y las variables de entorno correspondientes.

### 3.2. Frontend (React + Vite)

En una terminal independiente, acceder a la carpeta del cliente web:

```bash
cd frontend
npm install
npm run dev
```

El servidor de desarrollo de Vite arrancará en `http://localhost:5173`. Las URLs de API se resuelven con `frontend/src/config/runtimeConfig.js`: primero `window.__URBANPULSE_CONFIG__` (generado en `/config.js` por el contenedor), después las variables `VITE_API_URL`/`VITE_AUDIT_API_URL` de build y, si faltan, los valores locales `http://localhost:8080` y `http://localhost:8082`.

---

## 4. Ejecutar pruebas

Antes de integrar cualquier cambio es imprescindible verificar que la suite de pruebas del proyecto se ejecuta con éxito.

### 4.1. Pruebas del Backend

Para ejecutar los tests unitarios y de integración de la aplicación Java:

```bash
cd Backend
mvn test
```

Este comando ejecuta las pruebas asociadas a la fase `test` del ciclo de vida de Maven (JUnit 5, Spring Boot Starter Test, Spring Security Test) y genera el informe de cobertura de código con **JaCoCo** en `Backend/target/site/jacoco/index.html`.

### 4.2. Pruebas del Frontend

Para ejecutar la suite de pruebas unitarias y de componentes en el frontend (Vitest + Testing Library):

```bash
cd frontend
npm test
```

Para generar además el reporte de cobertura de código en el cliente:

```bash
npm run test:coverage
```

---

## 5. Ejecutar validación y análisis de calidad

Para ejecutar todas las fases del ciclo de vida de Maven hasta `verify`:

```bash
cd Backend
mvn verify
```

Este comando:
1. Compila el código fuente con el JDK 21.
2. Ejecuta las pruebas unitarias y de integración.
3. Ejecuta comprobaciones adicionales de calidad, validación y plugins configurados en `pom.xml`.

Para validar el estilo y buenas prácticas de código en el frontend con ESLint:

```bash
cd frontend
npm run lint
```

---

## 6. Flujo de trabajo con Git (GitHub Flow)

En este repositorio seguimos una variante estructurada de **GitHub Flow**. **No se debe trabajar ni hacer push directamente sobre las ramas protegidas (`main` o `develop`)**. Dichas ramas representan versiones estables del proyecto.

### 6.1. Ciclo de trabajo por funcionalidad

1. **Actualizar la rama base local:**
   Antes de comenzar una nueva tarea, asegurar que la base local está sincronizada con el repositorio remoto:
   ```bash
   git switch develop
   git pull
   ```

2. **Crear una rama específica para el cambio:**
   Crear la rama partiendo del estado actualizado:
   ```bash
   git switch -c feature/nombre-funcionalidad
   ```

3. **Tipos de ramas recomendadas:**
   El nombre de la rama debe incluir como prefijo la tipología del trabajo:

   | Tipo de rama | Uso | Ejemplo |
   | :--- | :--- | :--- |
   | `feature/...` | Nueva funcionalidad | `feature/user-authentication`, `feature/incident-filters` |
   | `fix/...` | Corrección de bug | `fix/token-expiration-validation` |
   | `docs/...` | Cambios en la documentación | `docs/update-development-guide` |
   | `refactor/...` | Refactorización de código sin alterar comportamiento | `refactor/auth-service-logic` |
   | `test/...` | Adición o modificación de pruebas | `test/user-repository-tests` |
   | `hotfix/...` | Corrección urgente y crítica en producción | `hotfix/security-bypass` |

4. **Realizar commits atómicos y claros:**
   ```bash
   git add .
   git commit -m "feat: add user registration endpoint"
   ```

5. **Subir la rama al repositorio remoto:**
   ```bash
   git push -u origin feature/nombre-funcionalidad
   ```

6. **Abrir un Pull Request (PR)** en GitHub para que el equipo revise e integre los cambios.

---

## 7. Convención de commits (Conventional Commits)

Los mensajes de commit deben seguir la especificación [Conventional Commits](https://www.conventionalcommits.org/es/v1.0.0/). Esta práctica mantiene un historial limpio, trazable y posibilita la generación automática de changelogs y versionado semántico.

### 7.1. Estructura del mensaje

```text
<tipo>: <descripción corta en imperativo>
```

### 7.2. Tipos de commits habituales

| Tipo | Propósito | Ejemplo |
| :--- | :--- | :--- |
| `feat` | Nueva funcionalidad | `git commit -m "feat: add JWT authentication"` |
| `fix` | Corrección de error o bug | `git commit -m "fix: handle expired tokens"` |
| `docs` | Cambios exclusivos en documentación | `git commit -m "docs: add development guide"` |
| `style` | Formato, espacios, punto y coma, linting (sin cambios en lógica) | `git commit -m "style: format java service classes"` |
| `refactor` | Cambio interno de código sin alterar comportamiento externo | `git commit -m "refactor: simplify incident service mapping"` |
| `test` | Añadir o corregir pruebas unitarias o de integración | `git commit -m "test: add unit tests for auth controller"` |
| `chore` | Tareas de mantenimiento o configuración auxiliar | `git commit -m "chore: update gitignore for temp files"` |
| `ci` | Cambios en pipelines o flujos de integración continua | `git commit -m "ci: add GitHub Actions workflow"` |
| `build` | Cambios que afectan al sistema de compilación o dependencias | `git commit -m "build: bump spring-boot version to 3.4.3"` |

### 7.3. Buenas vs malas prácticas en commits

| Mala estrategia | Buena estrategia |
| :--- | :--- |
| `git commit -m "cambios"` | `git commit -m "feat: add user registration endpoint"` |
| `git commit -m "arreglos"` | `git commit -m "fix: validate empty task title"` |
| `git commit -m "cosas varias"` | `git commit -m "docs: update installation guide"` |

---

## 8. Pull Requests (PR)

Un Pull Request es una unidad de revisión y control de calidad; no consiste solo en solicitar la subida de código al repositorio.

### 8.1. Requisitos antes de abrir un Pull Request

Antes de abrir el PR en GitHub, verificar localmente:
- [ ] El código compila sin errores.
- [ ] La suite de pruebas de backend pasa con éxito (`mvn test`).
- [ ] La suite de pruebas de frontend pasa con éxito (`npm test`).
- [ ] Las validaciones completas son satisfactorias (`mvn verify` y `npm run lint`).
- [ ] No se incluyen secretos, contraseñas, tokens ni ficheros `.env`.
- [ ] La documentación técnica ha sido actualizada si el cambio lo requiere.

### 8.2. Plantilla de Pull Request

El PR debe seguir la estructura recomendada:

```markdown
## Descripción
Explica brevemente qué cambios introduce este Pull Request.

## Tipo de cambio
- [ ] Nueva funcionalidad
- [ ] Corrección de bug
- [ ] Refactorización
- [ ] Documentación
- [ ] Tests
- [ ] CI/CD

## Cómo se ha probado
Describe las pruebas realizadas (unitarias, integración, manuales).

## Checklist
- [ ] El código compila correctamente.
- [ ] Los tests pasan.
- [ ] Se ha actualizado la documentación.
- [ ] No se han incluido secretos ni credenciales.
- [ ] El cambio no rompe compatibilidad hacia atrás.

## Issue relacionado
Closes #12
```

### 8.3. Vinculación con Issues

GitHub permite cerrar automáticamente el Issue asociado al fusionar el PR utilizando palabras clave:
- `Closes #<numero-issue>`
- `Fixes #<numero-issue>`
- `Resolves #<numero-issue>`

---

## 9. Variables de entorno y seguridad

- **Datos sensibles:** Las contraseñas, claves privadas y secretos jamás deben almacenarse en el control de versiones ni compilarse estáticamente dentro de imágenes de contenedor.
- **Fichero `.env.example`:** Catálogo completo de variables consumidas por los servicios y por Docker Compose, con valores por defecto de desarrollo o vacíos para credenciales opcionales.
- **Fichero `.env`:** Fichero local con los valores reales para la máquina de desarrollo. Debe permanecer siempre en `.gitignore`.
- **Frontend en runtime:** el contenedor del frontend genera `/config.js` al arrancar con `VITE_API_URL` y `VITE_AUDIT_API_URL`; la misma imagen sirve para cualquier entorno sin reconstruirla.
- **Secretos en producción:** con el perfil `prod` activo, el Backend rechaza el arranque si `JWT_SECRET` o `SPRING_DATASOURCE_PASSWORD` faltan o conservan el valor de desarrollo (ver `docs/deployment.md`).

### 9.1. Puertos y orquestación

| Variable | Descripción | Valor por defecto |
| :--- | :--- | :--- |
| `BACKEND_PORT` | Puerto publicado del Backend en el host | `8080` |
| `EXTERNAL_DATA_SERVICE_PORT` | Puerto publicado de `external-data-service` en el host | `8081` |
| `FRONTEND_PORT` | Puerto publicado del frontend en el host | `5173` |
| `POSTGRES_PORT` | Puerto publicado de PostgreSQL | `5432` |
| `EXTERNAL_MONGO_PORT` | Puerto publicado de `external-mongo` | `27017` |
| `RABBITMQ_PORT` | Puerto AMQP publicado de RabbitMQ | `5672` |
| `RABBITMQ_MANAGEMENT_PORT` | Puerto de la consola de gestión de RabbitMQ | `15672` |
| `AUDIT_MONGO_PORT` | Puerto publicado de `mongo-audit` | `27018` |
| `AUDIT_SERVICE_PORT` | Puerto publicado de `audit-service` (perfil `audit`) | `8082` |

> [!NOTE]
> Los servicios Java aceptan además `SERVER_PORT` (`8080` en Backend y `8081` en `external-data-service` por defecto) para ejecución directa. En Docker Compose el puerto interno es fijo y se publica en el host mediante `BACKEND_PORT` y `EXTERNAL_DATA_SERVICE_PORT`.

### 9.2. PostgreSQL y conexión del Backend

| Variable | Descripción | Valor por defecto |
| :--- | :--- | :--- |
| `POSTGRES_DB` | Nombre de la base de datos | `urban_pulse_db` |
| `POSTGRES_USER` | Usuario de PostgreSQL | `admin` |
| `POSTGRES_PASSWORD` | Contraseña de PostgreSQL | `database` |
| `SPRING_DATASOURCE_URL` | URL JDBC para ejecución local fuera de Compose | `jdbc:postgresql://localhost:5432/urban_pulse_db` |
| `SPRING_DATASOURCE_USERNAME` | Usuario JDBC local | `admin` |
| `SPRING_DATASOURCE_PASSWORD` | Contraseña JDBC local | `database` |

> [!NOTE]
> En Docker Compose, el Backend construye `SPRING_DATASOURCE_URL` apuntando a `postgres:5432` y toma usuario y contraseña de `POSTGRES_USER` y `POSTGRES_PASSWORD`.

### 9.3. Backend

| Variable | Descripción | Valor por defecto |
| :--- | :--- | :--- |
| `JWT_SECRET` | Secreto de firma de JWT (mínimo 32 caracteres en producción) | `change-me-jwt-secret-min-32-chars` |
| `JWT_EXPIRATION` | Expiración del token en milisegundos | `86400000` |
| `CORS_ALLOWED_ORIGINS` | Orígenes permitidos separados por comas | `http://localhost:5173` |
| `APP_UPLOAD_DIR` | Directorio de archivos multimedia | `uploads` |
| `MAX_FILE_SIZE` | Tamaño máximo por archivo | `5MB` |
| `MAX_REQUEST_SIZE` | Tamaño máximo por petición | `5MB` |
| `MALAGA_OPENDATA_BASE_URL` | URL base de Datos Abiertos de Málaga | `https://datosabiertos.malaga.eu` |
| `MALAGA_OPENDATA_ENDPOINT_PATH` | Ruta del endpoint CKAN | `/api/action/datastore_search` |
| `MALAGA_OPENDATA_TIMEOUT_MS` | Timeout de Datos Abiertos en ms | `3000` |
| `NOMINATIM_BASE_URL` | URL de geocodificación inversa | `https://nominatim.openstreetmap.org/reverse` |
| `EXTERNAL_DATA_SERVICE_URL` | URL de `external-data-service` (en Compose: `http://external-data-service:8081`) | `http://localhost:8081` |
| `EXTERNAL_INTERNAL_API_KEY` | Clave interna compartida con `external-data-service` | vacío en la app / `change-me` en `.env.example` |
| `EXTERNAL_DATA_TIMEOUT_MS` | Timeout hacia `external-data-service` en ms | `3000` |
| `EXTERNAL_CONTEXT_TRAFFIC_URL` | URL de datos de tráfico | `https://datosabiertos.malaga.eu/recursos/transporte/trafico/tramos/lineasTrafico.geojson` |
| `EXTERNAL_CONTEXT_TIMEOUT_MS` | Timeout del contexto externo en ms | `3000` |
| `AUDIT_OUTBOX_CONFIRM_TIMEOUT_MS` | Timeout de confirmación del outbox en ms | `5000` |
| `AUDIT_OUTBOX_PUBLISH_DELAY_MS` | Retardo de publicación del outbox en ms | `5000` |
| `CLOUDINARY_CLOUD_NAME` | Cloud name de Cloudinary (opcional) | vacío |
| `CLOUDINARY_API_KEY` | API key de Cloudinary (opcional) | vacío |
| `CLOUDINARY_API_SECRET` | API secret de Cloudinary (opcional) | vacío |
| `CLOUDINARY_FOLDER` | Carpeta de almacenamiento en Cloudinary | `urbanpulse/incidents` |
| `CLOUDINARY_TIMEOUT_MS` | Timeout de Cloudinary en ms | `5000` |
| `RABBITMQ_HOST` | Host de RabbitMQ (en Compose: `rabbitmq`) | `localhost` |
| `RABBITMQ_USER` | Usuario de RabbitMQ | `urbanpulse` |
| `RABBITMQ_PASSWORD` | Contraseña de RabbitMQ | `change-me` en `.env.example` / `urbanpulse_dev` en la app |

### 9.4. external-data-service (AEMET y EMT)

| Variable | Descripción | Valor por defecto |
| :--- | :--- | :--- |
| `EXTERNAL_DATA_MONGO_URI` | URI de MongoDB (en Compose: `mongodb://external-mongo:27017/urbanpulse_external`) | `mongodb://localhost:27017/urbanpulse_external` |
| `AEMET_API_KEY` | Clave de la API de AEMET (opcional; arranque degradado sin ella) | vacío |
| `AEMET_MUNICIPIO` | Código de municipio de AEMET | `29067` |
| `AEMET_BASE_URL` | URL base de AEMET | `https://opendata.aemet.es/opendata` |
| `AEMET_CONNECT_TIMEOUT_MS` | Timeout de conexión con AEMET en ms | `3000` |
| `AEMET_READ_TIMEOUT_MS` | Timeout de lectura de AEMET en ms | `3000` |
| `AEMET_REFRESH_MS` | Intervalo de refresco de AEMET en ms | `3600000` |
| `EMT_CATALOG_URL` | URL del catálogo de líneas y paradas de EMT | `https://datosabiertos.malaga.eu/recursos/transporte/EMT/EMTlineasYParadas/lineasyparadas.geojson` |
| `EMT_ARRIVALS_URL` | Plantilla de llegadas de EMT (debe incluir `{stopCode}`) | `https://www.emtmalaga.es/emt-no-oficial-api/api/GetEstimacionesByStopCode?stopCode={stopCode}` |
| `EMT_CONNECT_TIMEOUT_MS` | Timeout de conexión con EMT en ms | `3000` |
| `EMT_READ_TIMEOUT_MS` | Timeout de lectura de EMT en ms | `3000` |
| `EMT_REFRESH_MS` | Intervalo de refresco de EMT en ms | `180000` |
| `EMT_MAX_AGE_MS` | Antigüedad máxima de datos EMT en ms | `300000` |
| `EMT_MAX_CONCURRENCY` | Concurrencia máxima de peticiones EMT | `4` |
| `CONTEXT_DEFAULT_RADIUS_METERS` | Radio por defecto de búsqueda de paradas en metros | `1000` |

### 9.5. Auditoría y frontend

| Variable | Descripción | Valor por defecto |
| :--- | :--- | :--- |
| `AUDIT_MONGO_DB` | Base de datos de auditoría | `urbanpulse_audit` |
| `AUDIT_MONGO_USER` | Usuario de MongoDB de auditoría | `audit_user` |
| `AUDIT_MONGO_PASSWORD` | Contraseña de MongoDB de auditoría | `change-me` |
| `AUDIT_MONGO_URI` | URI de MongoDB de auditoría para ejecución local | `mongodb://audit_user:change-me@localhost:27018/urbanpulse_audit?authSource=admin` |
| `AUDIT_CORS_ALLOWED_ORIGINS` | Orígenes permitidos para `audit-service` | `http://localhost:5173` |
| `VITE_API_URL` | URL base del Backend inyectada al arrancar el contenedor del frontend | `http://localhost:8080` |
| `VITE_AUDIT_API_URL` | URL base del servicio de auditoría inyectada al arrancar el contenedor | `http://localhost:8082` |

---

## 10. Gestión de versiones y roles

### 10.1. Versionado semántico (SemVer)

El proyecto sigue el esquema `MAJOR.MINOR.PATCH`:
- **MAJOR:** Cambios incompatibles con versiones anteriores (breaking changes).
- **MINOR:** Nuevas funcionalidades compatibles hacia atrás.
- **PATCH:** Correcciones de errores compatibles hacia atrás.

### 10.2. Flujo completo: Issue → Rama → Commit → PR → Tag → Release

```text
  [ Issue ]
      │
      ▼
  [ Rama (feature/...) ]
      │
      ▼
  [ Commits (feat: ...) ]
      │
      ▼
  [ Pull Request (#PR) ]
      │
      ▼
  [ Merge en develop / main ]
      │
      ▼
  [ Tag (v1.0.0) ]
      │
      ▼
  [ Release en GitHub ]
      │
      ▼
  [ CHANGELOG.md actualizado ]
```

### 10.3. Roles del equipo

| Rol | Responsabilidad principal |
| :--- | :--- |
| **Maintainer** | Gestiona el repositorio, ramas principales, releases y configuración CI/CD. |
| **Developer** | Diseña e implementa nuevas funcionalidades y pruebas asociadas. |
| **Reviewer** | Revisa código en Pull Requests comprobando estándares y calidad. |
| **Tester** | Valida el correcto funcionamiento de las funcionalidades y casos de prueba. |
| **Product Owner / Leader** | Define requisitos y prioriza issues en los milestones. |

---

## 11. Resumen de buenas prácticas

1. **Ramas protegidas siempre estables:** No realizar commits directos sobre `main` o `develop`.
2. **Ramas independientes y de ciclo corto:** Crear una rama por cada funcionalidad, arreglo o cambio relevante.
3. **Commits atómicos y descriptivos:** Hacer commits pequeños con mensajes claros bajo Conventional Commits.
4. **Verificación previa:** Ejecutar `mvn verify`, `npm test` y `npm run lint` antes de solicitar revisión.
5. **Revisión obligatoria:** Toda integración debe pasar por Pull Request y revisión cruzada.
6. **Seguridad rigurosa:** Cero credenciales o secretos en Git.
7. **Documentación viva:** Mantener actualizada la documentación (`README.md`, `docs/`, especificaciones) con cada cambio significativo.
