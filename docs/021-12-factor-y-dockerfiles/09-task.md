# Feature 021 — T09: Verificación integral y cierre de la feature

**Fecha:** 2026-12-31
**Rama:** `chore/125-12-factor-dockerfiles`
**Estado:** verificada e implementada.

## Resumen de verificación

### 1. Suites automatizadas y build (sin variables de entorno adicionales)
- **Backend (`cd Backend && mvn clean test`):** `931` tests ejecutados, `0` fallos, `0` errores, `0` omitidos — `BUILD SUCCESS`.
- **external-data-service (`cd external-data-service && mvn clean test`):** `50` tests ejecutados, `0` fallos, `0` errores, `5` omitidos — `BUILD SUCCESS`.
- **Frontend (`cd frontend && npm test && npm run lint && npm run build`):** `50` archivos de test (`482` tests) en verde, ESLint sin errores y `vite build` completado correctamente (`built in 950ms`).

### 2. Contenedorización y Docker Compose
- **`docker compose config --quiet`:** exit code `0`.
- **`docker compose build`:** las tres imágenes (`backend`, `external-data-service`, `frontend`) construidas correctamente con Dockerfiles multi-stage.
- **Stack activo de prueba (`up-t09-*` con puertos sin colisión):**
  - `up-t09-postgres`, `up-t09-rabbitmq`, `up-t09-external-mongo`, `up-t09-backend`, `up-t09-external-data-service` y `up-t09-frontend` en estado `healthy`.
  - Backend `/actuator/health` (`http://localhost:58080/actuator/health`): `{"status":"UP"}`.
  - `external-data-service` `/actuator/health` (`http://localhost:58081/actuator/health`): `{"status":"UP"}`.
  - Frontend raíz (`http://localhost:55173/`): HTTP `200`.
  - Frontend ruta interna SPA (`http://localhost:55173/mapa`): HTTP `200` sirviendo `index.html` (`id="root"`).
  - Frontend `/config.js` (`http://localhost:55173/config.js`): HTTP `200`, cabecera `Cache-Control: no-store`, contenido con `window.__URBANPULSE_CONFIG__`.
- **Paridad `.env` / `.env.example`:** idénticos (`Compare-Object` sin diferencias).
- **Seguridad de imágenes:** sin archivos `.env*` en `/app` ni `/usr/share/nginx/html`; `backend` y `external-data-service` ejecutan como usuario no root (`app`).

### 3. Configuración runtime del frontend (sin reconstruir imagen)
- Ejecución de `/docker-entrypoint.d/40-urbanpulse-config.sh` sobre la imagen `chore-125-12-factor-dockerfiles-frontend:latest` con `VITE_API_URL=https://api.staging.example.com` y `VITE_AUDIT_API_URL=https://audit.staging.example.com`: genera correctamente `window.__URBANPULSE_CONFIG__` con los nuevos valores sin rebuild.

### 4. Validación de secretos en perfil de producción (`SPRING_PROFILES_ACTIVE=prod`)
- **Con secretos por defecto/ausentes** (conectado a `urbanpulse-t09_urbanpulse_network` para alcanzar PostgreSQL): `ProductionSecretsValidator` rechaza el arranque con `IllegalStateException`, identificando `JWT_SECRET` y `SPRING_DATASOURCE_PASSWORD` sin exponer ningún valor.
- **Con `JWT_SECRET` válido y `SPRING_DATASOURCE_PASSWORD` por defecto:** `ProductionSecretsValidator` rechaza el arranque con `IllegalStateException`, identificando únicamente `SPRING_DATASOURCE_PASSWORD` sin exponer ningún valor.
- **Con secretos válidos:** verificado en la suite unitaria `ProductionSecretsValidatorTest` incluida en `mvn clean test` (`BUILD SUCCESS`).

## Cierre documental
- Marcadas como completadas las tareas T01–T09 en `features/021-12-factor-y-dockerfiles/tasks.md`.
- Marcados los 10 criterios de aceptación en `features/021-12-factor-y-dockerfiles/spec.md` y actualizado el estado a `implementada`.
