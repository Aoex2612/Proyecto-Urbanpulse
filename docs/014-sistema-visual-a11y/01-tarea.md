# Tarea 01 — Configuración de idioma, metadatos y limpieza de plantilla

**Feature:** `014-sistema-visual-a11y`  
**Requisitos cubiertos:** RF-1, RF-2, RF-3, RF-4

## Cambios realizados

1. **`frontend/index.html`**
   - Se actualizó el atributo `lang` de `"en"` a `"es"`.
   - Se reemplazó `<title>frontend</title>` por `<title>UrbanPulse — Gestión de incidencias urbanas</title>`.
   - Se añadió la metaetiqueta `<meta name="description" content="UrbanPulse: plataforma integral para el reporte, seguimiento, triaje y analisis de incidencias urbanas en tiempo real." />`.

2. **`frontend/src/index.css`**
   - Se eliminaron las reglas y variables residuales de la plantilla de Vite (`--social-bg`, `#social .button-icon`, `code`, `.counter`).
   - Se simplificó `#root` eliminando `max-width: 1540px`, `margin: 0 auto`, `text-align: center` y `border-inline: 1px solid var(--border)`.
   - Se sustituyó el color de acento violeta (`#aa3bff` / `#c084fc`) por `--accent-primary: #0284c7` en modo claro y `#38bdf8` en modo oscuro, manteniendo el alias `--accent: var(--accent-primary)` y actualizando `--accent-bg` y `--accent-border`.

3. **`frontend/src/components/Map/mapConstants.js` y `frontend/src/utils/leafletIcons.test.js`**
   - Se actualizó `SELECTED_LOCATION_MARKER_COLOR` de `'#aa3bff'` a `'#0284c7'`.
   - Se actualizaron las aserciones del test unitario en `leafletIcons.test.js`.

4. **`frontend/src/App.css`**
   - Se verificó que ningún módulo ni test importaba este archivo y se eliminó del repositorio.
