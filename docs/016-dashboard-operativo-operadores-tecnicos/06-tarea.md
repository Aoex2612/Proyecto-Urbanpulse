# Tarea 06 · Componentes presentacionales `OperationalKpiGrid` y `OperationalIncidentsList` (Frontend)

- **Feature:** `016-dashboard-operativo-operadores-tecnicos`
- **Requisitos cubiertos:** RF-10 a RF-15, RF-18, RF-28, RF-30, RF-31, RF-38 | RNF: Accesibilidad e idioma.

## Resumen de cambios realizados

1. **`OperationalKpiGrid` (`frontend/src/components/Dashboard/OperationalKpiGrid.jsx` y `OperationalKpiGrid.css`):**
   - Implementada la sección `<section aria-label="Indicadores generales operativos">` con soporte de carga (`aria-busy`).
   - Renderiza 6 tarjetas `<article>` estrictamente informativas (sin botones, enlaces ni manejadores `onClick`, cumpliendo `RF-18`):
     1. *Incidencias activas* (`activeIncidents`)
     2. *Pendientes de validar* (`pendingValidation`)
     3. *Asignadas / en progreso* (`assignedOrInProgress`)
     4. *Críticas o en riesgo de SLA* (`criticalOrSlaAtRisk`, con subtítulo `CRITICAL, vencidas o < 20% restante`)
     5. *Resueltas recientes* (`recentlyResolved`, con subtítulo dinámico *Últimos 7 días* o *En el periodo filtrado* según `hasDateFilter`)
     6. *Cumplimiento de SLA* (`slaComplianceRate`, formateado en español con 1 decimal `XX,X %` o `—` cuando `slaComplianceRate == null` o `evaluableSlaCount === 0`)
   - Diseño responsive en cuadrícula (3 columnas en escritorio, 2 en tableta, 1 en móvil) con soporte light/dark y contraste AA.

2. **`OperationalIncidentsList` (`frontend/src/components/Dashboard/OperationalIncidentsList.jsx` y `OperationalIncidentsList.css`):**
   - Implementado el listado paginado de solo consulta (`RF-28`, `RF-30`) con `aria-busy` durante carga y estado vacío explícito (`RF-38`).
   - Cada incidencia muestra título, estado localizado (`getStatusLabel`), prioridad localizada (`getPriorityLabel`), categoría, distrito (`"Sin distrito"` si falta) y fecha de creación (`formatDate`).
   - Cada elemento se renderiza como `<button type="button">` accesible por clic y teclado, invocando `onSelectIncident(incident)`.
   - Controles de paginación (*Anterior*, *"Página X de Y (N incidencias)"*, *Siguiente*) deshabilitados en los extremos y durante carga.

3. **Pruebas unitarias (`OperationalKpiGrid.test.jsx` y `OperationalIncidentsList.test.jsx`):**
   - Cobertura de las 6 tarjetas KPI, formato de SLA, `—` ante ausencia de datos evaluables, subtítulo dinámico, `aria-busy` y ausencia de elementos interactivos.
   - Cobertura del listado paginado, badges localizados, selección accesible, navegación de páginas y estado vacío.

## Verificación

- `npx vitest run src/components/Dashboard/OperationalKpiGrid.test.jsx src/components/Dashboard/OperationalIncidentsList.test.jsx`: 2 archivos, 11 tests en verde.
- `npm run lint`: sin errores ni advertencias.
