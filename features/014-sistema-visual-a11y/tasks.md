# 014 — Sistema visual, navegación responsive y accesibilidad — Tareas

_Checklist accionable derivada del `plan.md`. Tareas principales y subtareas pequeñas y concretas; marca `[x]` al completarlas._

## [x] Tarea 01 — Idioma, metadatos y limpieza de plantilla — RF: 1, 2, 3, 4 | NFR: 1
- [x] Actualizar `frontend/index.html` con `lang="es"`, `<title>UrbanPulse — Gestión de incidencias urbanas</title>` y `<meta name="description" ...>`.
- [x] Limpiar de `frontend/src/index.css` los selectores de plantilla sin uso (`#social`, `.button-icon`, `code`, `.counter`).
- [x] Eliminar `text-align: center`, `max-width: 1540px` y `border-inline` de `#root` en `frontend/src/index.css`.
- [x] Sustituir el `--accent` violeta de `frontend/src/index.css` por el token de acento real (y actualizar su uso en el marcador temporal de selección del mapa si aplica).
- [x] Verificar que ningún archivo ni test importa `frontend/src/App.css` y eliminarlo.
- [ ] Validar contra los criterios de aceptación de `spec.md` (RF-1 a RF-4).

## [x] Tarea 02 — Tokens semánticos y modo oscuro base en `index.css` — Depende de: 01 — RF: 5, 6, 7, 8 | NFR: 6
- [x] Definir en `:root` de `frontend/src/index.css` los tokens semánticos (`--surface`, `--surface-muted`, `--surface-raised`, `--text-primary`, `--text-secondary`, `--text-inverse`, `--border-subtle`, `--border-strong`, `--focus-ring`, `--accent-*` por estado/severidad y `--shadow-*`).
- [x] Añadir el bloque `@media (prefers-color-scheme: dark)` con los tokens invertidos y `color-scheme: light dark`.
- [x] Verificar contraste inicial de tokens: ≥ 4,5:1 para texto normal y ≥ 3:1 para texto grande y componentes de interfaz.
- [ ] Validar contra los criterios de aceptación de `spec.md` (RF-5 a RF-8).

## [x] Tarea 03 — Migración de colores a tokens y modo oscuro por fichero — Depende de: 02 — RF: 5, 6, 7, 8 | NFR: 5, 6
- [x] Sustituir valores hex literales por `var(--token)` en `frontend/src/components/Navbar.css`.
- [x] Sustituir valores hex literales por `var(--token)` en `frontend/src/pages/MyIncidentsPage.css`.
- [x] Sustituir valores hex literales por `var(--token)` en `frontend/src/pages/OperatorPanelPage.css` y `frontend/src/pages/Auth.css`.
- [x] Sustituir valores hex literales por `var(--token)` en `frontend/src/components/Filters/IncidentFilterBar.css`.
- [x] Sustituir valores hex literales por `var(--token)` en `frontend/src/components/Notifications/NotificationBell.css`.
- [x] Sustituir valores hex literales por `var(--token)` en `frontend/src/components/Comments/IncidentCommentsSection.css`.
- [x] Unificar el bloque `@media (prefers-color-scheme: dark)` duplicado y migrar colores en `frontend/src/components/Map/Map.css`, y revisar que los CSS de los modales hereden los tokens de superficie, texto y bordes.
- [x] Comprobar contraste en estados normal, hover, foco, activo y deshabilitado en modo claro y oscuro.
- [ ] Validar contra los criterios de aceptación de `spec.md` (RF-5 a RF-8, NFR-5, NFR-6).

## [x] Tarea 04 — Foco visible global y eliminación de `outline: none` — Depende de: 02 — RF: 9, 10 | NFR: 1
- [x] Añadir regla global `:focus-visible { outline: 2px solid var(--focus-ring); outline-offset: 2px; }` en `frontend/src/index.css`.
- [x] Eliminar `outline: none` sin sustituto en prioridad inicial: `Auth.css`, `MyIncidentsPage.css` y `OperatorPanelPage.css`.
- [x] Eliminar `outline: none` sin sustituto en el resto de ficheros: `IncidentCommentsSection.css`, `IncidentFilterBar.css`, `Map.css`, `MapDateFilter.css`, `NotificationBell.css`, `PriorityAssistantModal.css`, `ReasonModal.css`, `ResolveIncidentModal.css`, `AnalyticsDateFilter.css`, `SlaComplianceChart.css` y `TerritorialChart.css`.
- [x] Comprobar que los controles personalizados (selects, botones de icono, enlaces) mantienen el anillo de foco visible ≥ 2 px y contraste ≥ 3:1.
- [ ] Validar contra los criterios de aceptación de `spec.md` (RF-9 y RF-10).

## [x] Tarea 05 — Navegación responsive y enlace activo en `Navbar` — Depende de: 03, 04 — RF: 11, 12, 13, 14 | NFR: 2
- [x] Añadir `aria-current="page"` al enlace de la sección activa en `frontend/src/components/Navbar.jsx`.
- [x] Añadir botón de menú móvil con `aria-expanded` y `aria-controls` en `Navbar.jsx`, manteniendo `aria-label="Navegación principal"`.
- [x] Implementar menú colapsable bajo el breakpoint de 768 px en `frontend/src/components/Navbar.css`, sin desbordamiento horizontal a 320 px.
- [x] Cerrar el menú móvil y actualizar `aria-expanded="false"` al redimensionar a ≥ 768 px, al navegar a otra ruta o al pulsar `Escape` (devolviendo el foco al botón del menú).
- [x] Distinguir la sección activa por al menos dos medios visuales (color + subrayado o borde).
- [x] Verificar que la campana de notificaciones y «Cerrar sesión» siguen accesibles en móvil.
- [ ] Validar contra los criterios de aceptación de `spec.md` (RF-11 a RF-14, NFR-2).

## [x] Tarea 06 — Migración de modales del mapa a `<dialog>` nativo — Depende de: 04 — RF: 15, 16, 17 | NFR: 1
- [x] Migrar `frontend/src/components/Map/IncidentDetailModal.jsx` a `<dialog>` con `showModal()`/`close()`, escucha de `cancel`, bloqueo de cierre si hay operación en curso, retorno de foco sin scroll (con fallback a `<main>`/`document.body` si el invocador ya no existe) y sin `role="dialog"`/`aria-modal` duplicados.
- [x] Migrar `frontend/src/components/Map/CreateIncidentModal.jsx` a `<dialog>` nativo eliminando el focus trap manual y el listener de `keydown` para Escape.
- [x] Adaptar los tests unitarios de ambos modales simulando `showModal`/`close` en jsdom si es necesario.
- [ ] Validar contra los criterios de aceptación de `spec.md` (RF-15 a RF-17).

## [x] Tarea 07 — Migración de modales de triaje y operador a `<dialog>` nativo — Depende de: 06 — RF: 15, 16, 17 | NFR: 1
- [x] Migrar `frontend/src/components/Triage/AssignmentModal.jsx` a `<dialog>` nativo.
- [x] Migrar `frontend/src/components/Triage/ReasonModal.jsx` a `<dialog>` nativo.
- [x] Migrar `frontend/src/components/Triage/ResolveIncidentModal.jsx` a `<dialog>` nativo.
- [x] Migrar `frontend/src/components/Triage/PriorityAssistantModal.jsx` a `<dialog>` nativo.
- [x] Migrar el modal embebido en `frontend/src/pages/OperatorPanelPage.jsx` a `<dialog>` nativo.
- [x] Actualizar tests unitarios de los modales migrados (Escape, foco atrapado, fondo inerte y retorno de foco).
- [ ] Validar contra los criterios de aceptación de `spec.md` (RF-15 a RF-17).

## [x] Tarea 08 — Semántica accesible de filtros en `IncidentFilterBar` — RF: 18, 19, 20 | NFR: 1
- [x] Sustituir el `div` con `aria-label` de `frontend/src/components/Filters/IncidentFilterBar.jsx` por `<fieldset>` con `<legend>` (o `role="search"`/`role="group"` con nombre accesible).
- [x] Eliminar los `aria-label` redundantes en controles que ya cuentan con `<label htmlFor>`.
- [x] Confirmar que `role="status"` anuncia correctamente el estado vacío («sin resultados»).
- [x] Añadir/actualizar tests de `IncidentFilterBar` verificando nombre, rol y ausencia de doble anuncio.
- [ ] Validar contra los criterios de aceptación de `spec.md` (RF-18 a RF-20).

## [x] Tarea 09 — Movimiento reducido y `content-visibility` — Depende de: 02 — RF: 21, 22 | NFR: 3
- [x] Añadir `@media (prefers-reduced-motion: reduce)` en `frontend/src/index.css` y en los ficheros con animaciones/transiciones no esenciales (p. ej. `animation: spin`).
- [x] Asegurar que los indicadores de carga siguen siendo visibles sin animación.
- [x] Aplicar `content-visibility: auto` y `contain-intrinsic-size` a secciones bajo el pliegue en `frontend/src/pages/HomePage.css` y `frontend/src/pages/AnalyticsPage.css`, y añadir `@media print` en `frontend/src/index.css` para forzar `content-visibility: visible`, fondos claros y texto legible.
- [x] Verificar que el contenido se renderiza correctamente al hacer scroll y al imprimir.
- [ ] Validar contra los criterios de aceptación de `spec.md` (RF-21 y RF-22).

## [x] Tarea 10 — Tests de accesibilidad, verificación y cierre — Depende de: 01, 02, 03, 04, 05, 06, 07, 08, 09 — RF: 1-22 | NFR: 1-6
- [x] Añadir tests de accesibilidad para `Navbar` (`aria-current`, `aria-expanded`, menú móvil).
- [x] Ejecutar `cd frontend && npm run lint` y verificar 0 errores y 0 avisos.
- [x] Ejecutar `cd frontend && npm test` y `npm run test:coverage` verificando que todos los tests pasan y no hay regresión de cobertura > 1 p.p.
- [x] Ejecutar `cd frontend && npm run build` y comprobar que el CSS de entrada no aumenta > 10 % respecto a la línea base (125,15 kB).
- [x] Revisar visualmente las rutas principales a 1440, 768, 390 y 320 px en modo claro y oscuro, y registrar resultados frente a la línea base de `plan.md`.
- [x] Validar todos los criterios de aceptación de `spec.md` (RF-1 a RF-22 y NFR-1 a NFR-6).

---
## Mantenimiento (checklist recurrente)

- [ ] Al añadir un nuevo componente o vista, consumir exclusivamente tokens semánticos (`var(--token)`) y no introducir hex literales ni `outline: none` sin `:focus-visible`.
- [ ] Al crear un nuevo modal, usar `<dialog>` nativo con `showModal()`/`close()`.
- [ ] Al añadir animaciones o transiciones, respetar `@media (prefers-reduced-motion: reduce)`.
