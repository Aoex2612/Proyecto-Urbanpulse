# Tarea 07 — Página `OperationalDashboardPage` con orquestación completa, filtros, detalle y gestión de errores (Frontend)

**Feature:** `016-dashboard-operativo-operadores-tecnicos`  
**Requisitos:** `RF-5` a `RF-39` | **RNF:** Consistencia, Accesibilidad, Aislamiento de fallos externos

## Archivos creados

- `frontend/src/pages/OperationalDashboardPage.jsx`
- `frontend/src/pages/OperationalDashboardPage.css`
- `docs/016-dashboard-operativo-operadores-tecnicos/07-tarea.md`

## Resumen de implementación

1. **Estructura y layout visual (`OperationalDashboardPage.jsx` y `OperationalDashboardPage.css`):**
   - `Navbar` superior común.
   - **Cabecera operativa:** título *"Dashboard Operativo"*, subtítulo contextual según rol (*"Supervisión global de la ciudad"* para `OPERATOR`/`ADMIN` o *"Mis incidencias asignadas"* para `TECHNICIAN`), enlace directo `<Link to="/operator-panel">` (*"Ir al Panel de Operador"* o *"Ir a Mis Asignaciones"*, `RF-33`) y botón manual *"Actualizar"* (`RF-34`, sin `setInterval` ni refresco automático, `RF-35`).
   - **`OperationalKpiGrid`:** recibe `kpis`, `loading={loadingKpis}` y `hasDateFilter={Boolean(activeFilters.startDate || activeFilters.endDate)}`.
   - **`IncidentFilterBar`:** configurada con `userRole={user?.role}`, `showDepartmentFilter={!isTechnician}` (`RF-22`), carga de departamentos con `triageService.getDepartments()` solo para `OPERATOR`/`ADMIN` (degradación local mediante `departmentError` y `departmentDisabled={true}` si falla, `RF-37`), `lockedAssignedScope={isTechnician}` (`RF-7`, `RF-24`), `dateRangeError` (`RF-25`) y `hideNoResultsNotice={true}`.
   - **Error global (`RF-36`):** si falla alguno de los tres bloques principales (KPIs, mapa o listado) con un error no cancelado, el área operativa se sustituye por un panel `role="alert"` con mensaje explícito y botón manual *"Reintentar"*, conservando los filtros seleccionados en `IncidentFilterBar`.
   - **Aviso local de detalle (`RF-37`):** si falla `getOperationalIncidentById`, muestra un aviso local con botones *"Reintentar"* y *"Cerrar"* sin activar el error global.
   - **Área operativa split responsive:** dos columnas en escritorio (`>= 1024px`) y apilado en móvil/tableta, con `IncidentsMap` (`isSelectingLocation={false}`, marcadores decodificados mediante `decodeMapIncident`, `emptyMessage` diferenciado según `totalFiltered` y `visibleMapCount` para `RF-38` y `RF-39`) y `OperationalIncidentsList` (`10` incidencias por página).
   - **Modal de detalle (`IncidentDetailModal`):** abierto con `readOnly={true}`, `currentUser={user}` y `managementLink` hacia `/operator-panel` (`RF-31` a `RF-33`).

2. **Orquestación de consultas y concurrencia:**
   - Validación de rango de fechas con `combineDateRanges` (soporta rangos parciales y mismo día inclusivo; bloquea consultas HTTP si `isInvalidRange === true` reteniendo `lastValidFiltersRef`).
   - *Debounce* de `300 ms` exclusivo para cambios de `criteria.text` (`RF-21`) y *debounce* de `300 ms` + comparación `areViewportsEqual` para movimientos/zoom del mapa (`RF-26`).
   - Tres `AbortController` y contadores de secuencia independientes (`kpis`, `map`, `list`) más guarda de cancelación para el detalle (`detail`), descartando silenciosamente `AbortError`/`ERR_CANCELED`:
     - Cambio de filtros válidos: reinicia `page` a `0` y lanza los 3 bloques en paralelo.
     - `onViewportChange`: lanza únicamente `getOperationalMapClusters`.
     - `onPageChange`: lanza únicamente `getOperationalIncidentsPage`.
     - *"Actualizar"* / *"Reintentar"*: lanza los 3 bloques en paralelo manteniendo filtros válidos, `viewport` y `page` vigentes.
   - Limpieza de temporizadores y cancelación de peticiones pendientes al desmontar.
