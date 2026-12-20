# Tarea 02 — Tokens semánticos y modo oscuro base

Feature: `014-sistema-visual-a11y`
Requisitos cubiertos: `RF-5`, `RF-6`, `RF-7`, `RF-8`, `NFR-6`

## Cambios realizados

En `frontend/src/index.css`:

1. Se definieron en `:root` los tokens semánticos completos con contraste WCAG AA:
   - **Superficies:** `--surface`, `--surface-muted`, `--surface-raised`
   - **Texto:** `--text-primary`, `--text-secondary`, `--text-inverse`
   - **Bordes y foco:** `--border-subtle`, `--border-strong`, `--focus-ring`
   - **Acento:** `--accent-primary` (`#0284c7`), `--accent-primary-hover`, `--accent-soft`
   - **Estados de incidencia:** `--status-open`, `--status-in-progress`, `--status-resolved`, `--status-closed`, `--status-rejected`
   - **Elevación:** `--shadow-sm`, `--shadow-md`, `--shadow-lg`
2. Se mantuvo `color-scheme: light dark;` en `:root` y se añadió el bloque `@media (prefers-color-scheme: dark)` con los mismos tokens invertidos para modo oscuro legible.
3. Se conservaron los alias previos (`--accent`, `--bg`, `--text`, `--text-h`, `--border`, `--code-bg`, `--accent-bg`, `--accent-border`, `--shadow`) apuntando a los nuevos tokens semánticos para evitar regresiones.
4. Se añadió un bloque `@media print` básico que fuerza `color-scheme: light;`, fondos claros, texto oscuro y `content-visibility: visible !important` en `section`, `article` y `main`.

## Verificación

- `cd frontend; npm run lint` ejecutado correctamente (código de salida `0`).
