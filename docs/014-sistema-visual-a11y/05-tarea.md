# Tarea 05 — Navbar responsive, accesible y con tokens semánticos

Feature: `014-sistema-visual-a11y` (RF-11, RF-12, RF-13, RF-14, NFR-2)

## Cambios realizados

- **`frontend/src/components/Navbar.jsx`**:
  - Mantiene `aria-label="Navegación principal"`.
  - Añade `aria-current="page"` al enlace correspondiente a la ruta activa.
  - Incorpora botón de menú móvil (`navbar-toggle`) con `aria-expanded={isMenuOpen}` y `aria-controls="navbar-main-menu"`, visible por debajo de `768px`.
  - Cierra automáticamente el menú móvil cuando:
    - la ventana se redimensiona a `>= 768px`;
    - cambia `location.pathname` (sin `setState` síncrono dentro de `useEffect`, derivando `isMenuOpen` de `openPath === location.pathname`);
    - el usuario pulsa `Escape` (devolviendo el foco al botón de menú).
  - Mantiene accesibles `NotificationBell` y el botón «Cerrar sesión» dentro de `.navbar-actions` en el menú desplegable móvil.
- **`frontend/src/components/Navbar.css`**:
  - Migrados los colores a tokens semánticos (`--surface`, `--surface-muted`, `--text-primary`, `--text-secondary`, `--text-inverse`, `--border-subtle`, `--accent-primary`, `--accent-primary-hover`, `--accent-soft`, `--status-resolved`, `--status-rejected`, `--shadow-sm`) con soporte de modo oscuro.
  - Añadido `@media (max-width: 767px)` con menú vertical colapsable sin desbordamiento horizontal a 320px.
  - Indicador de enlace activo distinguible por color, peso tipográfico (`font-weight: 700`) y borde (`border-bottom` en escritorio, `border-left` en móvil).
- **`frontend/src/components/Navbar.test.jsx`**:
  - Añadidas pruebas unitarias para `aria-current="page"`, toggle del menú móvil (`aria-expanded` y `aria-controls="navbar-main-menu"`) y cierre con `Escape` devolviendo el foco al botón.

## Verificación

- `cd frontend && npm test -- Navbar` (10/10 passed)
- `cd frontend && npm run lint` (0 errores)
