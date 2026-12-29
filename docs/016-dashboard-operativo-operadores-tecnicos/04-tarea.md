# Tarea 04 — Servicio cliente HTTP `operationalDashboardService` (Frontend)

**Feature:** `016-dashboard-operativo-operadores-tecnicos`  
**Requisitos:** `RF-10`–`RF-17`, `RF-19`–`RF-20`, `RF-22`–`RF-23`, `RF-26`–`RF-31`, `RF-34`–`RF-39` | **RNF:** Consistencia, Lecturas acotadas

## Cambios realizados

1. **Servicio cliente HTTP (`frontend/src/services/operationalDashboardService.js`):**
   - Implementado con JSDoc completo en español consumiendo la API dedicada `/api/v2/dashboard/operational` mediante la instancia común `api`.
   - Helpers internos `cleanParams` y `buildFilterParams` para eliminar parámetros vacíos (`undefined`, `null`, `''`) y traducir `department === 'unassigned'` a `unassignedDepartment: true` o cualquier otro identificador de departamento a `departmentId` (manteniendo compatibilidad si ya se envían mapeados).
   - `getOperationalKpis(filters = {}, options = {})`: `GET /api/v2/dashboard/operational/kpis` con filtros limpios y `signal: options?.signal`.
   - `getOperationalMapClusters(viewport = {}, filters = {}, options = {})`: `GET /api/v2/dashboard/operational/map/clusters` enviando `minLat`, `maxLat`, `minLng`, `maxLng`, `zoom`, filtros activos limpios y `signal: options?.signal`.
   - `getOperationalIncidentsPage(filters = {}, page = 0, size = 10, options = {})`: `GET /api/v2/dashboard/operational/incidents` con `page`, `size` (por defecto `10`), filtros limpios, `signal: options?.signal` y normalización de la respuesta con `normalizeIncidentPage(response.data, resolvedPage, resolvedSize)` importada de `incidentService.js`.
   - `getOperationalIncidentById(incidentId, options = {})`: `GET /api/v2/dashboard/operational/incidents/${incidentId}` con `signal: options?.signal`.
   - Exportadas las cuatro funciones nombradas y el objeto por defecto `operationalDashboardService`.

2. **Pruebas unitarias (`frontend/src/services/operationalDashboardService.test.js`):**
   - Verifica las cuatro rutas (`/kpis`, `/map/clusters`, `/incidents`, `/incidents/{id}`).
   - Verifica la limpieza de parámetros vacíos/nulos/indefinidos, la traducción de `department` (`'unassigned'` -> `unassignedDepartment: true`, UUID -> `departmentId`) y la conservación de `departmentId` / `unassignedDepartment` ya mapeados.
   - Verifica el tamaño de página por defecto `10` (`page: 0, size: 10`), la normalización de páginas mediante `normalizeIncidentPage` (incluyendo respuestas legacy en array) y la propagación de `signal` (`AbortController`) y errores `ERR_CANCELED`.

## Verificación ejecutada

Comandos ejecutados en `frontend/`:

```bash
npx vitest run src/services/operationalDashboardService.test.js
npm run lint
```

Resultados:
- **Vitest (`src/services/operationalDashboardService.test.js`):** `Test Files 1 passed (1)`, `Tests 8 passed (8)` (`exit code 0`).
- **ESLint (`npm run lint`):** `eslint .` sin errores ni advertencias (`exit code 0`).
