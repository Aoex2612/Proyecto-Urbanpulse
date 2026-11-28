# 013 — Tarea 07: mapa con respuesta ligera y detalle completo

## Objetivo

Migrar `MapPage` al endpoint ligero del mapa, manteniendo la representación cartográfica y la búsqueda multicriterio, y recuperar la ficha completa únicamente cuando el usuario solicita el detalle (RF-1 a RF-5).

## Archivos modificados

- `frontend/src/pages/MapPage.jsx`:
  - `loadIncidents()` consume `getMapIncidents()` en lugar de `getAllIncidents()`.
  - Nuevo helper `adaptMapIncident()` que selecciona explícitamente identificador, título corto, categoría, coordenadas, estado, prioridad y fecha de creación. Cualquier campo adicional que pudiera llegar en la respuesta queda fuera del estado de la vista.
  - `loadIncidentDetail()` invoca `getIncidentById(id)` antes de abrir `IncidentDetailModal`, con descarte de respuestas obsoletas, indicador `role="status"`/`aria-live="polite"` y error controlado con reintento.
  - `handleCloseDetailModal()` cancela la carga pendiente y limpia el error.
  - Los filtros de distrito y departamento solo se aplican en cliente cuando el objeto contiene esos campos; con el DTO ligero se resuelven en servidor para no vaciar el mapa durante la carga.
- `frontend/src/pages/MapPage.css`: estilo del indicador de carga de la ficha completa.
- `frontend/src/pages/MapPage.test.jsx`: 13 tests. Se añaden cobertura del endpoint ligero, no propagación de datos personales/colecciones al estado, carga del detalle antes del modal, error con reintento y conservación del filtro temporal. Se adaptan los mocks y el test de RF-15 a la nueva consulta de detalle.

## Decisiones

- La búsqueda multicriterio sigue usando `searchIncidents()` porque el mapa necesita todos los marcadores que cumplen los criterios; el cambio de esta entrega afecta al listado base del mapa, no al contrato de búsqueda (ADR-12).
- El detalle se carga bajo demanda: el popup del mapa usa el título corto y la ficha completa se solicita solo al pulsar «Ver detalle completo», sin comprometer el tamaño de la respuesta inicial.
- La adaptación explícita de campos es una segunda barrera frente a fugas de PII: aunque el endpoint cambie, el estado de `MapPage` no incorpora `citizenEmail`, descripción ni colecciones.
- Los filtros por distrito/departamento no se aplican sobre marcadores que no traen esos campos; se evita así un estado transitorio sin resultados mientras la búsqueda en servidor está en curso.
- Se mantiene el orden y el reinicio de la búsqueda con debounce existente; el detalle tiene su propio control de peticiones para no interferir.

## Verificación

Comandos ejecutados:

```powershell
cd frontend
npm test -- --run src/pages/MapPage.test.jsx
npm run lint
npm test
```

Resultado: 13 tests de `MapPage` en verde, ESLint sin incidencias y 321/321 tests frontend en verde (37 archivos). La consola muestra avisos `AggregateError` de jsdom procedentes de peticiones externas en otros tests preexistentes; no hay fallos de aserción.

### Modern Web Guidance

- Se revisaron las guías `dialog` y `accessibility` antes de tocar el flujo del modal. El componente `IncidentDetailModal` ya existente gestiona foco, cierre con `Escape` y semántica; en esta tarea no se ha sustituido por un `<dialog>` nativo para no ampliar el alcance (la accesibilidad del sistema visual está fuera de alcance según la spec 014).
- Se aplicaron las recomendaciones de regiones dinámicas: el indicador de carga del detalle usa `role="status"` con `aria-live="polite"` y el error usa `role="alert"` con `aria-live="assertive"`.

## Problemas encontrados

- El test existente de conservación de filtros (RF-15) asumía que el modal se abría de forma sincrónica; se actualizó para esperar a la resolución de `getIncidentById`.
- No se ha ejecutado aún la validación de criterios de aceptación de la spec: queda reservada a la fase `sdd-validate`.
