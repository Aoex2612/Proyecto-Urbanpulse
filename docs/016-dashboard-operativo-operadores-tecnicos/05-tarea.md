# Tarea 05 — Adaptación retrocompatible de `IncidentFilterBar`, `IncidentsMap` e `IncidentDetailModal` en modo solo lectura (Frontend)

**Feature:** `016-dashboard-operativo-operadores-tecnicos`  
**RF cubiertos:** `RF-7`, `RF-8`, `RF-20`, `RF-22`, `RF-24`, `RF-25`, `RF-31`, `RF-32`, `RF-33`, `RF-37`, `RF-38`, `RF-39`  
**RNF cubiertos:** Accesibilidad, Aislamiento de fallos externos

## Resumen de cambios realizados

### 1. `IncidentFilterBar` (`IncidentFilterBar.jsx` e `IncidentFilterBar.css`)
- **`showDepartmentFilter`**: prop opcional (por defecto equivalente a `canFilterInternal`) para controlar la visibilidad del selector de departamento municipal (`RF-22`).
- **`departmentDisabled` y `departmentError`**: props opcionales para deshabilitar el selector de departamentos y mostrar un aviso accesible (`role="alert"`, vinculado con `aria-describedby`) ante fallos de carga sin bloquear el resto de filtros (`RF-37`).
- **`lockedAssignedScope`**: prop opcional (por defecto `false`) que renderiza el indicador activo no desactivable *"Mis asignadas"* (`aria-disabled="true"`) y lo conserva incluso tras pulsar *"Limpiar filtros"* (`RF-7`, `RF-24`).
- **`dateRangeError`**: prop opcional para mostrar un aviso inline (`role="alert"`) junto a los selectores de fecha y marcar `aria-invalid` en ambos inputs cuando el rango de fechas es inválido (`RF-25`).
- **`hideNoResultsNotice`**: prop opcional (por defecto `false`) para ocultar el aviso interno genérico de ausencia de resultados cuando lo gestiona la vista padre.
- Añadidos estilos CSS para `.filter-select:disabled`, `.filter-locked-scope-badge`, `.filter-department-error` y `.filter-date-error`.

### 2. `IncidentsMap` (`IncidentsMap.jsx`)
- Añadida prop opcional `emptyMessage` con valor por defecto `'No hay incidencias para el rango de fechas seleccionado'` para mantener compatibilidad total con `/map` y permitir mensajes diferenciados en el Dashboard Operativo (`RF-38`, `RF-39`).

### 3. Modo solo lectura y enlace de gestión en el detalle (`IncidentDetailModal.jsx`, `IncidentCommentsSection.jsx`, `IncidentReportsSection.jsx`, `Map.css`)
- **`IncidentCommentsSection.jsx`**: añadida prop opcional `readOnly = false` que oculta el formulario de publicación de comentarios y los botones de edición en línea manteniendo visible el muro cronológico (`RF-31`).
- **`IncidentReportsSection.jsx`**: añadida prop opcional `readOnly = false` que oculta los botones de *Confirmar* y *Desvincular* manteniendo visible el listado paginado de reportes y sus evidencias (`RF-31`).
- **`IncidentDetailModal.jsx`**:
  - Añadida prop opcional `readOnly = false` propagada como `canManage={canManageAssets && !readOnly}` a `IncidentAssetCard`, `readOnly={readOnly}` a `IncidentCommentsSection` y `readOnly={readOnly}` a `IncidentReportsSection`, preservando `ExternalContextCard` (`RF-31`, `RF-32`).
  - Añadida prop opcional `managementLink` (`{ to: string, label: string }`) en el pie del modal (junto a *Cerrar*) renderizada con `<Link>` de `react-router-dom` solo cuando se proporciona, sin romper tests unitarios sin `Router` cuando se omite (`RF-33`).
  - Añadida clase `.modal-management-link` en `Map.css`.

### 4. Pruebas unitarias ampliadas
- `IncidentFilterBar.test.jsx`: cubiertas todas las nuevas props y la persistencia de *"Mis asignadas"* al limpiar filtros.
- `IncidentsMap.test.jsx`: cubierto `emptyMessage` personalizado frente al valor por defecto.
- `IncidentCommentsSection.test.jsx`: cubierto `readOnly={true}` ocultando formulario y botones de edición.
- `IncidentReportsSection.test.jsx`: cubierto `readOnly={true}` ocultando *Confirmar* y *Desvincular*.
- `IncidentDetailModal.test.jsx`: cubierto `readOnly={true}` completo (activos, reportes, comentarios, `ExternalContextCard`) y renderizado de `managementLink` en el pie del modal.

## Verificación ejecutada
- **Vitest** (`npx vitest run src/components/Filters/IncidentFilterBar.test.jsx src/components/Map/IncidentsMap.test.jsx src/components/Map/IncidentDetailModal.test.jsx src/components/Comments/IncidentCommentsSection.test.jsx src/components/Map/IncidentReportsSection.test.jsx`):
  - **5 archivos de test pasados (5/5)**, **60 tests pasados (60/60)** (17 en `IncidentFilterBar.test.jsx`, 11 en `IncidentsMap.test.jsx`, 15 en `IncidentDetailModal.test.jsx`, 11 en `IncidentCommentsSection.test.jsx`, 6 en `IncidentReportsSection.test.jsx`).
- **ESLint** (`npm run lint`): finalizado con código de salida `0` (sin errores ni advertencias).

## Archivos modificados y creados
- Modificados:
  - `frontend/src/components/Filters/IncidentFilterBar.jsx`
  - `frontend/src/components/Filters/IncidentFilterBar.css`
  - `frontend/src/components/Filters/IncidentFilterBar.test.jsx`
  - `frontend/src/components/Map/IncidentsMap.jsx`
  - `frontend/src/components/Map/IncidentsMap.test.jsx`
  - `frontend/src/components/Map/IncidentDetailModal.jsx`
  - `frontend/src/components/Map/IncidentDetailModal.test.jsx`
  - `frontend/src/components/Map/Map.css`
  - `frontend/src/components/Comments/IncidentCommentsSection.jsx`
  - `frontend/src/components/Comments/IncidentCommentsSection.test.jsx`
  - `frontend/src/components/Map/IncidentReportsSection.jsx`
  - `frontend/src/components/Map/IncidentReportsSection.test.jsx`
- Creado:
  - `docs/016-dashboard-operativo-operadores-tecnicos/05-tarea.md`
