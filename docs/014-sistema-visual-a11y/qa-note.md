# 014 — Sistema visual, navegación responsive y accesibilidad — QA Note

## 1. Resumen de la validación y veredicto

**Veredicto:** **APROBADA (con verificación manual recomendada en navegador real)**

- **Rama:** `feature/sistema-visual-a11y`
- **`npm run lint`:** 0 errores, 0 advertencias.
- **`npm test`:** 43/43 ficheros en verde (**402/402 tests aprobados**).
- **`npm run build`:** Build correcto (`dist/assets/index-DJ6harpj.css`: `18.39 kB`, gzip `7.41 kB`).
- **Backend / JaCoCo:** No aplica (feature exclusivamente de frontend).
- **Corrección aplicada tras `repare.md`:** Añadido polyfill global de `HTMLDialogElement.prototype.showModal`/`close` en `frontend/src/setupTests.js` para `jsdom`.

## 2. Tabla de Trazabilidad de Requisitos Funcionales (EARS) y Cobertura de Tests

| RF | Descripción resumida | Implementación | Estado / Cobertura |
| :--- | :--- | :--- | :--- |
| RF-1 | Idioma español en documento | `frontend/index.html` (`lang="es"`) | Implementado (verificación estática) |
| RF-2 | Título y meta description descriptivos | `frontend/index.html` | Implementado (verificación estática) |
| RF-3 | Limpieza de estilos de plantilla y `#root` | `frontend/src/index.css`, eliminación de `App.css` | Implementado (`npm run build` OK) |
| RF-4 | Sin elementos de plantilla original | `frontend/src/index.css` | Implementado |
| RF-5 | Tokens semánticos unificados | `frontend/src/index.css` + 11 CSS | Implementado (`npm run lint` OK) |
| RF-6 | Modo oscuro completo | `index.css` + vistas/componentes/modales | Implementado |
| RF-7 | Contraste ≥ 4,5:1 texto / ≥ 3:1 componentes | Tokens semánticos en `index.css` | Implementado (verificar en navegador real) |
| RF-8 | Contraste en hover/foco/activo/deshabilitado | Tokens semánticos + CSS migrados | Implementado |
| RF-9 | Indicador `:focus-visible` ≥ 2 px y contraste ≥ 3:1 | `frontend/src/index.css` | Implementado |
| RF-10 | Eliminación de `outline: none` sin sustituto | 18 apariciones eliminadas en 14 CSS | Implementado (0 restantes) |
| RF-11 | Menú colapsable móvil (320–767 px) | `Navbar.jsx`, `Navbar.css` | Cubierto por `Navbar.test.jsx` (10/10) |
| RF-12 | `aria-expanded` y `aria-controls` en menú | `Navbar.jsx` | Cubierto por `Navbar.test.jsx` (10/10) |
| RF-13 | `aria-current="page"` en enlace activo | `Navbar.jsx` | Cubierto por `Navbar.test.jsx` (10/10) |
| RF-14 | Sección activa distinguida por ≥ 2 medios visuales | `Navbar.css` (color + peso + borde) | Implementado |
| RF-15 | Modales mantienen foco e impiden fondo | 7 modales migrados a `<dialog>` | Cubierto por tests de modales + `setupTests.js` |
| RF-16 | `Escape` cierra modal y devuelve foco | Evento `cancel` + restauración de foco | Cubierto por tests de modales |
| RF-17 | Retorno de foco sin scroll (`preventScroll`) | 7 modales `<dialog>` | Implementado |
| RF-18 | Filtros agrupados en `<fieldset>` + `<legend>` | `IncidentFilterBar.jsx` | Cubierto por `IncidentFilterBar.test.jsx` (14/14) |
| RF-19 | Sin `aria-label` redundante en controles con label | `IncidentFilterBar.jsx` | Cubierto por `IncidentFilterBar.test.jsx` (14/14) |
| RF-20 | Estado vacío con `role="status"` | `IncidentFilterBar.jsx` | Cubierto por `IncidentFilterBar.test.jsx` (14/14) |
| RF-21 | `prefers-reduced-motion: reduce` | `frontend/src/index.css` | Implementado (verificar en navegador real) |
| RF-22 | `content-visibility: auto` en Inicio y Analítica | `HomePage.css`, `AnalyticsPage.css` + `@media print` | Implementado |

## 3. Métricas de Cobertura Técnica de Código

| Ámbito | Herramienta | Resultado |
| :--- | :--- | :--- |
| Backend | JaCoCo | No aplica (sin cambios en `Backend/`) |
| Frontend Tests | Vitest | **43/43 archivos**, **402/402 tests aprobados** |
| Frontend Lint | ESLint | **0 errores, 0 advertencias** |
| Frontend Build | Vite | CSS entrada `index.css`: **18.39 kB** (`7.41 kB` gzip) |

## 4. Instrucciones para pruebas manuales simples

1. **Idioma y metadatos:** Abrir la app en el navegador y comprobar en DevTools (`Elements`) que `<html lang="es">` tiene el título *UrbanPulse — Gestión de incidencias urbanas* y `<meta name="description">`.
2. **Navegación por teclado:** Pulsar `Tab` por `/`, `/map`, `/my-incidents`, `/operator-panel` y `/analytics` comprobando que todos los enlaces, botones y selects muestran un anillo azul de foco visible.
3. **Menú móvil:** Reducir la ventana a `360 px` y `320 px`, comprobar que no hay scroll horizontal, abrir el menú hamburguesa, pulsar `Escape` (el foco vuelve al botón) y navegar a otra ruta (el menú se cierra).
4. **Modales `<dialog>`:** Abrir y cerrar el detalle de incidencia, creación de incidencia y modales de triaje/operador pulsando `Escape`, comprobando que el fondo queda inerte y el foco regresa al botón original.
5. **Modo oscuro y movimiento reducido:** Activar `prefers-color-scheme: dark` y `prefers-reduced-motion: reduce` en DevTools (`Rendering`) y comprobar legibilidad en todas las rutas y ausencia de animaciones giratorias.
6. **Impresión:** Abrir Vista de impresión (`Ctrl+P`) en Inicio y Analítica comprobando fondos claros y que todas las secciones bajo el pliegue se muestran completas.
