# 012 — Mapa de rendimiento — Tarea 05

## Resumen de implementacion

Se ha implementado el cliente HTTP `getMapClusters` con soporte de cancelacion y la orquestacion unificada de agrupaciones y marcadores en `MapPage.jsx`, siguiendo el Paso 5 de `features/012-mapa-rendimiento/plan.md`:

- **`frontend/src/services/incidentService.js`**:
  - Anadido `getMapClusters(params = {}, options = {})` sobre `GET /api/v2/incidents/map/clusters` enviando `{ params: cleanedParams, signal: options?.signal }`.
  - Conservado `getMapIncidents` intacto por compatibilidad y exportado `getMapClusters` tanto como named export como en el objeto `default`.
- **`frontend/src/pages/MapPage.jsx`**:
  - Sustituido `mapBounds` por `mapViewport` inicializado con `DEFAULT_MAP_BOUNDS` y `DEFAULT_MAP_ZOOM`, actualizado mediante `handleViewportChange` con debounce de 300 ms, comparacion de tolerancia (`VIEWPORT_EPSILON = 1e-5`) para evitar peticiones duplicadas y limpieza del temporizador al desmontar.
  - Unificadas la carga inicial, los filtros avanzados (`IncidentFilterBar`) y el filtro temporal rapido (`MapDateFilter`) en un unico efecto que calcula la interseccion con `resolveDateFilterBounds` y `combineDateRanges`:
    - Ante `isInvalidRange === true`, vacia `clusters` e `incidents`, fija `totalElements = 0` y muestra aviso controlado de rango de fechas invalido sin llamar al servidor.
    - Ante rango valido, aborta la peticion previa mediante `AbortController`, invoca `incidentService.getMapClusters(params, { signal })` e ignora silenciosamente los errores de cancelacion (`ERR_CANCELED`, `CanceledError`, `AbortError`).
  - Almacenado el estado `{ clusters, incidents, totalElements, truncated }`, decodificando los marcadores individuales con `decodeMapIncident`.
  - Actualizado el contador de cabecera a «X incidencias visibles» y pasados `totalCount={totalElements}` y `filteredCount={totalElements}` a `MapDateFilter`.
  - Estabilizados con `useCallback` los callbacks pasados a `<IncidentsMap>` (`handleViewportChange`, `handleLocationSelected`, `handleSelectIncident`, `handleFocusConsumed`) y pasadas las props `clusters`, `totalElements`, `truncated` y `onViewportChange`.
  - Actualizado `handleIncidentCreated` para limpiar `selectedLocation`, cerrar el modal, fijar `focusCoords` y disparar la recarga desde el servicio (`refreshToken`) integrando la nueva incidencia.

## Verificacion

- `cd frontend; npm run lint`: **0 errores, 0 warnings** (codigo de salida `0`).
- Los tests especificos de `incidentService.test.js` y `MapPage.test.jsx` se actualizan y amplian en la Tarea 06.
