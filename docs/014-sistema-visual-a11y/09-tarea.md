# Tarea 09 — `content-visibility: auto` en secciones bajo el pliegue

## Feature
`014-sistema-visual-a11y`

## Requisitos cubiertos
- **RF-22**: Optimización de renderizado diferido en secciones secundarias bajo el pliegue.
- **NFR-3**: Mejora de rendimiento de pintado y cálculo de layout en páginas extensas.

## Cambios realizados

1. **`frontend/src/pages/HomePage.css`**
   - Se añadió `content-visibility: auto;` y `contain-intrinsic-size: auto 400px;` a `.features-preview` (sección secundaria posterior al hero `.welcome-card`).

2. **`frontend/src/pages/AnalyticsPage.css`**
   - Se añadió `content-visibility: auto;` y `contain-intrinsic-size: auto 480px;` a `.analytics-charts-grid` (cuadrícula de gráficos posterior a las tarjetas KPI superiores).
   - Se añadió `content-visibility: auto;` y `contain-intrinsic-size: auto 480px;` a `.analytics-table-section` (tabla detallada de incidencias bajo el pliegue).

## Notas
- No se modificó `frontend/src/index.css` ni `tasks.md` al gestionarse de forma separada.
- Verificación ejecutada con `cd frontend && npm run lint`.
