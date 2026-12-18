# Tarea 04: Focus-visible global, reduced-motion y eliminacion de `outline: none`

## Requisitos cubiertos

- **RF-9 / RF-10**: Regla global `:focus-visible` con `outline: 2px solid var(--focus-ring); outline-offset: 2px;` y eliminacion de las reglas `outline: none` sin sustituto.
- **RF-21 / NFR-1**: Regla global `@media (prefers-reduced-motion: reduce)` para desactivar animaciones y transiciones decorativas.

## Cambios realizados

### `frontend/src/index.css`
- Anadida la regla global:
  ```css
  :focus-visible {
    outline: 2px solid var(--focus-ring);
    outline-offset: 2px;
  }
  ```
- Anadida la regla global:
  ```css
  @media (prefers-reduced-motion: reduce) {
    *,
    *::before,
    *::after {
      animation-duration: 0.01ms !important;
      animation-iteration-count: 1 !important;
      transition-duration: 0.01ms !important;
      scroll-behavior: auto !important;
    }
  }
  ```

### Eliminacion de `outline: none` (18 apariciones en 14 ficheros)
- `frontend/src/components/analytics/AnalyticsDateFilter.css` (1)
- `frontend/src/components/analytics/SlaComplianceChart.css` (1)
- `frontend/src/components/analytics/TerritorialChart.css` (1)
- `frontend/src/components/Comments/IncidentCommentsSection.css` (2)
- `frontend/src/components/Filters/IncidentFilterBar.css` (1)
- `frontend/src/components/Map/Map.css` (2)
- `frontend/src/components/Map/MapDateFilter.css` (2)
- `frontend/src/components/Notifications/NotificationBell.css` (1)
- `frontend/src/components/Triage/PriorityAssistantModal.css` (1)
- `frontend/src/components/Triage/ReasonModal.css` (2)
- `frontend/src/components/Triage/ResolveIncidentModal.css` (1)
- `frontend/src/pages/Auth.css` (1)
- `frontend/src/pages/MyIncidentsPage.css` (1)
- `frontend/src/pages/OperatorPanelPage.css` (1)

## Verificacion

- Busqueda de `outline: none` / `outline: 0` en `frontend/src/**/*.css`: 0 resultados.
- `npm run lint` (`eslint .`): completado sin errores ni avisos.
