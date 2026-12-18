# 012 — Mapa de rendimiento — Tarea 06

## Resumen de implementacion

Se han ampliado y actualizado las pruebas de integracion del cliente HTTP `incidentService` y de la pagina `MapPage` para validar el contrato unificado de `getMapClusters`, el aislamiento de componentes y la ausencia de PII (`ADR-14`):

- **`frontend/src/services/incidentService.test.js`**:
  - Anadida la suite `getMapClusters` verificando la limpieza de parametros vacios/nulos, el envio de `minLat`, `maxLat`, `minLng`, `maxLng`, `zoom`, filtros RBAC, fechas (`start`/`end`) y `signal` de `AbortController` a `/api/v2/incidents/map/clusters`.
  - Verificada la disponibilidad en la exportacion `default`, el comportamiento con parametros por defecto y la propagacion de errores de cancelacion (`ERR_CANCELED`).
  - Conservadas intactas todas las pruebas existentes de `getMapIncidents` (no regresion).
- **`frontend/src/pages/MapPage.test.jsx`**:
  - Adaptado el mock de `../components/Map` (`IncidentsMap` envuelto en `React.memo` con contador de renders, `CreateIncidentModal` y `MapDateFilter` interactivos) y el mock de `incidentService.getMapClusters`.
  - Verificado el envio de viewport (`minLat`, `maxLat`, `minLng`, `maxLng`, `zoom`), fechas combinadas (`start`/`end`) y filtros RBAC hacia `getMapClusters` sin invocar `searchIncidents` ni `getMapIncidents`.
  - Verificado el aviso controlado ante rango de fechas invertido sin lanzar peticion al servidor.
  - Verificada la cancelacion silenciosa en vuelo (`AbortController` / `ERR_CANCELED`) sin mostrar alerta de error al usuario.
  - Verificado el contador de cabecera reflejando `totalElements` («X incidencias visibles») y su propagacion a `MapDateFilter`.
  - Verificado mediante conteo de renders sobre `React.memo` que los cambios en `toastMessage` no provocan re-render de `IncidentsMap`.
  - Verificado el flujo completo de alta (`handleIncidentCreated`) retirando el marcador temporal (`selectedLocation`), fijando `focusCoords` y recargando desde `getMapClusters`.
  - Preservadas explicitamente las pruebas de ausencia de PII (`citizenEmail`, `description`, `urbanAssets`, `activeAssignments`) tanto en la carga inicial como tras aplicar filtros (`ADR-14`).

## Verificacion

- `cd frontend; npx vitest run src/services/incidentService.test.js src/pages/MapPage.test.jsx`: **2 archivos, 43 tests pasados** (`incidentService.test.js`: 26, `MapPage.test.jsx`: 17).
- `cd frontend; npm run lint`: **0 errores, 0 warnings** (codigo de salida `0`).
