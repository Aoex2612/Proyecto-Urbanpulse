# Feature 021 — T06: Frontend, Dockerfile, Nginx y configuración en arranque

**Fecha:** 2026-12-31
**Rama:** `chore/125-12-factor-dockerfiles`
**Estado:** implementación completada e imagen construida y verificada; validación de criterios de aceptación de `spec.md` pendiente (reservada a fase posterior).

## Alcance ejecutado

Se ha implementado exclusivamente la tarea **T06** del plan de la feature 021 (`features/021-12-factor-y-dockerfiles/tasks.md`), sin tocar `docker-compose.yml`, `.env.example` ni documentación de despliegue.

## Cambios por subtarea

### 1. `frontend/Dockerfile`

- Build multi-stage con `node:20-alpine`: `npm ci` usando `package.json` y `package-lock.json`, copia del código y `npm run build` (genera `dist/`).
- Runtime con `nginx:1.27-alpine`: copia `dist/` a `/usr/share/nginx/html`, `nginx.conf` a `/etc/nginx/conf.d/default.conf` y el script de entrada a `/docker-entrypoint.d/40-urbanpulse-config.sh` con permisos de ejecución.
- `EXPOSE 80`.
- `HEALTHCHECK` con `wget -q -O /dev/null http://localhost/ || exit 1` (`--interval=30s --timeout=5s --start-period=10s --retries=5`).
- Mantiene el `CMD ["nginx", "-g", "daemon off;"]` de la imagen base.
- Nota: durante `npm ci` aparecen avisos `EBADENGINE` de devDependencies (`vitest@5`, `@testing-library/jest-dom@7`) que declaran Node >= 22; con `node:20-alpine` (`v20.20.2`) la instalación y el build terminan correctamente.

### 2. Script de entrada en `/docker-entrypoint.d/`

Creado `frontend/docker-entrypoint.d/40-urbanpulse-config.sh`:

- Se ejecuta en cada arranque del contenedor mediante el entrypoint oficial de Nginx y sobrescribe `/usr/share/nginx/html/config.js`.
- Genera `window.__URBANPULSE_CONFIG__` con `VITE_API_URL` y `VITE_AUDIT_API_URL`.
- Usa los valores locales por defecto `http://localhost:8080` y `http://localhost:8082` si las variables faltan o están vacías.
- Escapa `\`, `"`, `<` y `>` y elimina saltos de línea para producir JavaScript válido ante valores especiales.
- Se añade `frontend/.gitattributes` (`*.sh text eol=lf`) para evitar finales de línea CRLF en Windows.

### 3. `frontend/nginx.conf`

- Fallback SPA con `try_files $uri $uri/ /index.html` para servir la aplicación en cualquier ruta interna (RF-21).
- `location = /config.js` con cabecera `Cache-Control: no-store` y `try_files $uri =404`.

### 4. `frontend/.dockerignore`

Excluye `node_modules/`, `dist/`, `coverage/`, `.git/`, `.gitignore`, `.env`, `.env.*`, `*.log`, `.idea/` y `.vscode/`.

## Verificación

- `cd frontend && npm test`: **50 archivos y 482 tests en verde** (`Test Files 50 passed`, `Tests 482 passed`), con los `AggregateError` de XHR en jsdom ya conocidos de la suite existente.
- `cd frontend && npm run lint`: sin errores.
- `cd frontend && npm run build`: build de producción correcto.
- `docker build -t urbanpulse-frontend:t06 frontend`: **BUILD SUCCESS**.
- Inspección de imagen:
  - `ExposedPorts`: `80/tcp`.
  - `HEALTHCHECK` registrado con `wget -q -O /dev/null http://localhost/ || exit 1`.
  - `CMD`: `["nginx", "-g", "daemon off;"]`.
- Contenedor con configuración por defecto:
  - `/config.js` devuelve `VITE_API_URL=http://localhost:8080` y `VITE_AUDIT_API_URL=http://localhost:8082`.
  - Cabecera `Cache-Control: no-store` presente en `/config.js`.
  - `/` y la ruta interna `/incidencias/123` responden `200` con `Content-Type: text/html`.
  - Estado de salud `healthy`.
- Contenedor con `VITE_API_URL=http://api.example.com:9000` y `VITE_AUDIT_API_URL=http://audit.example.com:9002`: `/config.js` refleja ambos valores y el contenedor alcanza estado `healthy`.
- Sin archivos `.env*` en `/usr/share/nginx/html` ni en `/etc/nginx`.
- Casilla principal de T06 y casilla de validación contra criterios de aceptación de `spec.md` permanecen sin marcar.

## Siguiente paso

T07: Docker Compose y `.env.example` alineados.
