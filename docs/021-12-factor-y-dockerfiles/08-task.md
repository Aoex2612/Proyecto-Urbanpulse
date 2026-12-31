# Feature 021 — T08: Documentación de desarrollo, despliegue y cierre documental

**Fecha:** 2026-12-31
**Rama:** `chore/125-12-factor-dockerfiles`
**Estado:** documentación actualizada y verificada; validación de criterios de aceptación de `spec.md` y verificación integral pendientes (reservadas a T09).

## Alcance ejecutado

Se ha implementado exclusivamente la tarea **T08** del plan de la feature 021 (`features/021-12-factor-y-dockerfiles/tasks.md`), sin modificar código de aplicación, Dockerfiles, `docker-compose.yml` ni `.env.example`.

## Cambios por subtarea

### 1. `docs/development.md`

- **2.2 Configuración de variables de entorno:** creación de `.env` desde `.env.example`, referencia al catálogo completo y nota sobre valores especiales y escape de `$` como `$$`.
- **2.3 Arranque del stack completo con Docker Compose:** descripción de los servicios orquestados, `docker compose up -d --build`, comprobación de salud con `docker compose ps`, `/actuator/health` de Backend y `external-data-service`, frontend en `localhost:5173`, generación runtime de `/config.js`, logs y parada. Se mantiene explícito el flujo local con infraestructura en contenedores y runtimes locales, y que los tests no requieren variables adicionales.
- **3.2 Frontend:** explicación de la resolución de URLs en runtime (`window.__URBANPULSE_CONFIG__` > `VITE_*` de build > defaults locales).
- **9 Variables de entorno y seguridad:** catálogo completo de las 62 variables de `.env.example` agrupadas por puertos/Compose, PostgreSQL y datasource, Backend, `external-data-service`, auditoría y frontend, con propósito y valor por defecto; notas sobre `SERVER_PORT` y sobre secretos en producción.

### 2. `docs/deployment.md`

- **4 Imágenes Docker:** construcción independiente de las tres imágenes (`Backend`, `external-data-service`, `frontend`), prueba local de cada una con verificación de salud y `/config.js`, y publicación en registro.
- **5 Variables de entorno:** eliminadas las referencias obsoletas (`PORT`, `DB_*`, perfil `production`) y sustituidas por el catálogo real con propósito, valor por defecto y obligatoriedad en producción, agrupado por componente.
- **5.6 Perfil de producción:** requisitos de `SPRING_PROFILES_ACTIVE=prod`, rechazo de arranque de `ProductionSecretsValidator` con `JWT_SECRET` o `SPRING_DATASOURCE_PASSWORD` vacíos o por defecto sin exponer valores, y ejemplo de ejecución.
- **6 Docker Compose:** eliminado el YAML desactualizado; documentados los servicios reales, puertos publicados (`BACKEND_PORT`, `EXTERNAL_DATA_SERVICE_PORT`, `FRONTEND_PORT`), healthchecks, dependencias saludables, volumen `backend_uploads`, puesta en marcha con `docker compose up -d --build`, configuración runtime del frontend (`/config.js`, `Cache-Control: no-store`, fallback SPA) y diagnóstico.
- **7–8 Actualización, rollback y post-despliegue:** actualizados a los servicios y endpoints reales (`/actuator/health` en 8080/8081, `/`, ruta interna y `/config.js` del frontend), manteniendo volúmenes persistentes.

### 3. `README.md` y ADR

- Añadido arranque rápido con Docker Compose (`cp .env.example .env`, `docker compose up -d --build`, comprobación de salud y parada) y actualizado el Paso 1 del flujo local para levantar solo la infraestructura.
- Actualizada la estructura del repositorio con `external-data-service`, Dockerfiles, `nginx.conf`, `docker-compose.yml` como orquestación completa y serie ADR-01 a ADR-27.
- Actualizada la referencia de ADRs de ADR-26 a ADR-27.
- Comprobado `docs/ADR/README.md`: ADR-27 figura indexado como `Propuesto`, en coherencia con el estado de `ADR-27-12-factor-contenedores-y-configuracion-por-entorno.md`; no procede cambio de estado hasta la validación final (T09).

## Verificación

- Todas las variables definidas en `.env.example` (62) aparecen documentadas en `docs/development.md` y `docs/deployment.md`.
- Sin referencias obsoletas a `PORT`, `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` ni perfil `production` en `docs/deployment.md`.
- `docker compose config --quiet`: OK.
- Cambios exclusivamente documentales; la ejecución completa de suites (`mvn clean test` en Backend y `external-data-service`, `npm test`, `npm run lint`, `npm run build`) y la verificación integral con Docker corresponden a T09.
- Casilla principal de T08 y casilla de validación contra criterios de aceptación de `spec.md` permanecen sin marcar.

## Siguiente paso

T09: Verificación integral y cierre de la feature.
