# Feature 021 — T04: Frontend, configuración en runtime y cliente

**Fecha:** 2026-12-31
**Rama:** `chore/125-12-factor-dockerfiles`
**Estado:** implementación completada y suite/lint/build en verde; validación de criterios de aceptación de `spec.md` pendiente (reservada a fase posterior).

## Alcance ejecutado

Se ha implementado exclusivamente la tarea **T04** del plan de la feature 021 (`features/021-12-factor-y-dockerfiles/tasks.md`), sin tocar Dockerfiles, Nginx, Compose ni documentación de despliegue.

## Cambios por subtarea

### 1. `frontend/src/config/runtimeConfig.js`

Nuevo módulo con JSDoc que resuelve las URLs de los servicios con la precedencia:

1. `window.__URBANPULSE_CONFIG__` (configuración inyectada por el contenedor al arrancar).
2. `import.meta.env.VITE_API_URL` / `import.meta.env.VITE_AUDIT_API_URL` (compatibilidad con build/desarrollo actual).
3. Valores por defecto locales: `http://localhost:8080` y `http://localhost:8082`.

- `getApiUrl()`: devuelve la URL base del Backend.
- `getAuditApiUrl()`: devuelve la URL base del servicio de auditoría.
- Un valor de runtime vacío o ausente cae al siguiente nivel; si `window` no está disponible o `__URBANPULSE_CONFIG__` no es un objeto, se usan los fallbacks.

### 2. Sustitución de accesos directos a `import.meta.env`

Se reemplazaron los 5 accesos directos por las funciones de runtime manteniendo el JSDoc:

- `frontend/src/services/api.js`: `baseURL: getApiUrl()`.
- `frontend/src/services/notificationService.js`: `API_BASE = getApiUrl()`.
- `frontend/src/services/auditService.js`: `AUDIT_API_BASE_URL = getAuditApiUrl()`.
- `frontend/src/components/Map/IncidentDetailModal.jsx`: `baseUrl = getApiUrl()`.
- `frontend/src/components/Map/IncidentReportsSection.jsx`: `baseUrl = getApiUrl()`.

No queda ningún acceso directo a `import.meta.env` fuera de `runtimeConfig.js`.

### 3. Carga de `/config.js`

- `frontend/index.html`: se añade `<script src="/config.js"></script>` en `<head>`, antes del script principal de módulo.
- `frontend/public/config.js`: archivo vacío por defecto para que `npm run dev`, los tests y el build funcionen sin configuración runtime inyectada.

### 4. `frontend/src/config/runtimeConfig.test.js`

8 tests nuevos que verifican:

- Defaults locales cuando no hay configuración runtime ni de build (API y auditoría).
- Uso de `VITE_API_URL`/`VITE_AUDIT_API_URL` de build sin configuración runtime.
- Prioridad de la configuración runtime sobre build y default.
- Caída a build cuando la clave runtime está vacía.
- Caída al default cuando `__URBANPULSE_CONFIG__` no es un objeto.

## Verificación

- `cd frontend && npm test`: **50 archivos y 482 tests en verde** (`Test Files 50 passed`, `Tests 482 passed`). Se aprecian errores `AggregateError` de XHR en jsdom provenientes de tests existentes con peticiones de red no simuladas, sin afectar al resultado de la suite.
- `cd frontend && npm run lint`: sin errores.
- `cd frontend && npm run build`: build de producción correcto.
- Casilla principal de T04 y casilla de validación contra criterios de aceptación de `spec.md` permanecen sin marcar.

## Siguiente paso

T05: Dockerfiles y `.dockerignore` de Backend y `external-data-service`.
