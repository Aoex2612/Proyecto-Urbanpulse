# Tarea 08 - Semántica accesible de IncidentFilterBar

## Resumen de cambios

- **[IncidentFilterBar.jsx](../../frontend/src/components/Filters/IncidentFilterBar.jsx)**:
  - Sustituido el contenedor `<div>` con `aria-label="Filtros de incidencias"` por `<fieldset className="incident-filter-bar">` con `<legend className="sr-only">Filtros de incidencias</legend>` para exponer un rol semántico `group` con nombre accesible.
  - Eliminados los atributos `aria-label` redundantes en los selectores `filter-district`, `filter-priority` y `filter-department`, que ya cuentan con `<label htmlFor>` asociado.
  - Confirmado que el mensaje de estado vacío («No se encontraron incidencias con los filtros aplicados.») mantiene `role="status"`.
- **[IncidentFilterBar.css](../../frontend/src/components/Filters/IncidentFilterBar.css)**:
  - Añadida la clase de utilidad `.sr-only` para ocultar visualmente `<legend>` manteniéndolo accesible a lectores de pantalla.
  - Ajustados `min-width: 0` y `margin: 0 0 1rem` en `.incident-filter-bar` para conservar el diseño previo al cambiar de `<div>` a `<fieldset>`.
- **[IncidentFilterBar.test.jsx](../../frontend/src/components/Filters/IncidentFilterBar.test.jsx)**:
  - Verificado que el mensaje de estado vacío se anuncia con `role="status"`.
  - Añadido test que valida el rol `group` con nombre accesible `Filtros de incidencias` sobre el elemento `<fieldset>`.
  - Añadido test que verifica la ausencia de `aria-label` redundante en `Distrito`, `Prioridad` y `Departamento`.

## Requisitos cubiertos

- **RF-18**: Agrupación semántica de filtros mediante `<fieldset>` y `<legend>`.
- **RF-19**: Eliminación de `aria-label` redundante en controles con `<label htmlFor>`.
- **RF-20**: Anuncio accesible de estado vacío mediante `role="status"`.

## Verificación

- `cd frontend && npm test -- IncidentFilterBar`: 14/14 pruebas en verde.
- `cd frontend && npm run lint`: ejecutado tras los cambios.
