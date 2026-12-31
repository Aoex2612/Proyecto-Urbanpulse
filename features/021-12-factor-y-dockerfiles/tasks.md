# 021 — Externalización 12-Factor y contenedorización de Backend, external-data-service y frontend — Tareas

_Checklist accionable derivada del `plan.md`. Tareas principales y subtareas pequeñas y concretas; marca `[x]` al completarlas._

## [ ] T01 — Backend: externalización de configuración — RF-1, RF-2, RF-5, RF-6 · RNF: Seguridad, Compatibilidad
- [x] Sustituir en `Backend/src/main/resources/application.properties` los valores fijados por placeholders `${VARIABLE:default}` de servidor, datasource, JWT, CORS, carga de archivos, integraciones externas y outbox de auditoría.
- [x] Mantener ya externalizados RabbitMQ y Cloudinary, y `application-dev.properties` con H2 local permitiendo override por entorno sin romper el perfil `dev`.
- [x] Leer `cors.allowed-origins` (lista separada por comas) en `SecurityConfig.java` con default `http://localhost:5173` e inicializar el campo con el default para no romper tests unitarios existentes.
- [x] Inyectar timeouts configurables en `ExternalDataClient`, `MalagaOpenDataService` y `ExternalContextService`, conservando constructores sobrecargados y valores por defecto actuales.
- [x] Ejecutar `cd Backend && mvn clean test` y confirmar que la suite existente pasa sin variables de entorno adicionales.
- [ ] Validar contra los criterios de aceptación de `spec.md`.

## [ ] T02 — Backend: validador de secretos de producción y tests — depende de T01 — RF-7, RF-8, RF-9 · RNF: Seguridad
- [x] Crear `Backend/src/main/java/org/bulbaseros/config/ProductionSecretsValidator.java` con `@Profile("prod")` que rechace el arranque si `jwt.secret` o `spring.datasource.password` están vacíos o coinciden con los defaults de desarrollo, lanzando `IllegalStateException` con el nombre de la variable (`JWT_SECRET` o `SPRING_DATASOURCE_PASSWORD`) sin exponer su valor.
- [x] Centralizar las constantes de defaults de desarrollo en el validador y mantenerlas alineadas con `application.properties`.
- [x] Añadir tests unitarios de `ProductionSecretsValidator` (ausentes, default y valores seguros, verificando que el mensaje no filtra el valor) y de CORS configurable en `SecurityConfigTest` (default y lista separada por comas).
- [ ] Validar contra los criterios de aceptación de `spec.md`.

## [ ] T03 — external-data-service: revisión y externalización — RF-3, RF-11 · RNF: Compatibilidad
- [x] Revisar `external-data-service/src/main/resources/application.yml` y `application-dev.yml` para que toda la configuración use `${VARIABLE:default}`; añadir `external-data.aemet.municipio: ${AEMET_MUNICIPIO:29067}` y alinear defaults duplicados del perfil `dev`.
- [x] Verificar que `AemetClient`, `EmtClient`, `ContextService`, `EmtFreshnessPolicy`, configuraciones de clientes y filtro de clave interna consumen propiedades ya externalizadas, sin modificar lógica de negocio.
- [x] Confirmar que el servicio arranca sin credenciales opcionales de proveedores externos en modo degradado.
- [x] Ejecutar `cd external-data-service && mvn clean test` y confirmar la suite en verde.
- [ ] Validar contra los criterios de aceptación de `spec.md`.

## [ ] T04 — Frontend: configuración en runtime y cliente — RF-4, RF-10 · RNF: Reusabilidad, Compatibilidad
- [x] Crear `frontend/src/config/runtimeConfig.js` con `getApiUrl()` y `getAuditApiUrl()` resolviendo `window.__URBANPULSE_CONFIG__` > `import.meta.env.VITE_*` > defaults locales (`http://localhost:8080`, `http://localhost:8082`), con JSDoc.
- [x] Sustituir accesos directos a `import.meta.env` en `services/api.js`, `services/notificationService.js`, `services/auditService.js`, `components/Map/IncidentDetailModal.jsx` y `components/Map/IncidentReportsSection.jsx` por las funciones anteriores, manteniendo JSDoc.
- [x] Cargar `/config.js` en `frontend/index.html` antes del script principal y crear `frontend/public/config.js` por defecto vacío.
- [x] Añadir `frontend/src/config/runtimeConfig.test.js` verificando la precedencia runtime > build > defaults.
- [x] Ejecutar `cd frontend && npm test && npm run lint` y confirmar en verde.
- [ ] Validar contra los criterios de aceptación de `spec.md`.

## [ ] T05 — Dockerfiles y `.dockerignore` de Backend y external-data-service — RF-12, RF-14, RF-15, RF-17, RF-22 · RNF: Reproducibilidad, Seguridad
- [x] Crear `Backend/Dockerfile` multi-stage (`maven:3.9.9-eclipse-temurin-21` / `eclipse-temurin:21-jre-alpine`), usuario no root, `EXPOSE 8080`, `HEALTHCHECK` con `wget` sobre `/actuator/health` y `ENTRYPOINT ["java","-jar","app.jar"]`.
- [x] Crear `external-data-service/Dockerfile` multi-stage equivalente para `external-data-service-0.1.0.jar`, puerto `8081` y healthcheck sobre `/actuator/health`.
- [x] Crear `.dockerignore` en `Backend/` y `external-data-service/` excluyendo `target`, `.git`, `.env`, `uploads` y artefactos de desarrollo.
- [x] Validar que las imágenes no incluyen `.env` ni secretos reales.
- [ ] Validar contra los criterios de aceptación de `spec.md`.

## [ ] T06 — Frontend: Dockerfile, Nginx y configuración en arranque — depende de T04 — RF-12, RF-16, RF-17, RF-21, RF-22 · RNF: Reproducibilidad, Reusabilidad
- [ ] Crear `frontend/Dockerfile` multi-stage (`node:20-alpine` con `npm ci` y `npm run build` / `nginx:1.27-alpine`), `EXPOSE 80` y healthcheck con `wget`.
- [ ] Crear script de entrada en `/docker-entrypoint.d/` que genere `/usr/share/nginx/html/config.js` desde `VITE_API_URL` y `VITE_AUDIT_API_URL` con defaults locales.
- [ ] Crear `frontend/nginx.conf` con fallback SPA (`try_files $uri $uri/ /index.html`) y cabecera `Cache-Control: no-store` para `/config.js`.
- [ ] Crear `frontend/.dockerignore` excluyendo `node_modules`, `dist`, `coverage`, `.git`, `.env` y artefactos de desarrollo.
- [ ] Validar contra los criterios de aceptación de `spec.md`.

## [ ] T07 — Docker Compose y `.env.example` alineados — depende de T05, T06 — RF-13, RF-14, RF-15, RF-16, RF-18, RF-19, RF-20, RF-23, RF-24, RF-25 · RNF: Reproducibilidad, Observabilidad
- [ ] Añadir healthcheck a `external-mongo` en `docker-compose.yml`.
- [ ] Añadir servicio `external-data-service` con build, variables externalizadas, puerto `${EXTERNAL_DATA_SERVICE_PORT:-8081}:8081`, dependencia de `external-mongo` saludable y red `urbanpulse_network`.
- [ ] Añadir servicio `backend` con build, datasource a `postgres:5432`, variables de entorno, puerto `${BACKEND_PORT:-8080}:8080`, dependencias saludables de `postgres` y `rabbitmq` y volumen `backend_uploads:/app/uploads`.
- [ ] Añadir servicio `frontend` con build, `VITE_API_URL`/`VITE_AUDIT_API_URL` en runtime, puerto `${FRONTEND_PORT:-5173}:80` y dependencia de `backend` saludable; mantener sin cambios `audit-service` (perfil `audit`) y observabilidad.
- [ ] Actualizar `.env.example` como catálogo completo y alineado con Compose (puertos, PostgreSQL, Backend, external-data-service, Cloudinary, RabbitMQ, auditoría y frontend), sin secretos reales.
- [ ] Validar contra los criterios de aceptación de `spec.md`.

## [ ] T08 — Documentación de desarrollo, despliegue y cierre documental — depende de T07 — RF-26, RF-27, RF-28 · RNF: Compatibilidad
- [ ] Actualizar `docs/development.md`: creación de `.env`, catálogo de variables, arranque del stack con `docker compose up -d --build`, comprobación de salud y convivencia con el flujo local y tests.
- [ ] Actualizar `docs/deployment.md`: variables reales (eliminando `PORT`, `DB_*` obsoletas), construcción individual de las tres imágenes, ejecución con Compose, perfil `prod` con requisitos de secretos, puertos, healthchecks y configuración runtime del frontend.
- [ ] Revisar y alinear `README.md` si procede y comprobar el estado de ADR-27 en `docs/ADR/README.md`.
- [ ] Validar contra los criterios de aceptación de `spec.md`.

## [ ] T09 — Verificación integral y cierre de la feature — depende de T01, T02, T03, T04, T05, T06, T07, T08 — Todos los RF y RNF
- [ ] Ejecutar `cd Backend && mvn clean test` y `cd external-data-service && mvn clean test` en verde.
- [ ] Ejecutar `cd frontend && npm test && npm run lint && npm run build` en verde.
- [ ] Validar con Docker (`docker compose config`, `docker compose build`, `docker compose up -d`, `docker compose ps` en `healthy`, `/actuator/health`, raíz y ruta interna del frontend, `/config.js` con variables runtime). Si el daemon no está disponible, dejar constancia explícita.
- [ ] Verificar el rechazo de arranque del Backend con `SPRING_PROFILES_ACTIVE=prod` con secretos por defecto/ausentes y el arranque correcto con secretos válidos.
- [ ] Revisar los criterios de aceptación en `features/021-12-factor-y-dockerfiles/spec.md` y actualizarlos a `[x]` cuando corresponda; documentar la implementación en `docs/021-12-factor-y-dockerfiles/`.
