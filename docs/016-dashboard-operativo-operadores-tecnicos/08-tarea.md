# Tarea 08 — Enrutamiento RBAC, navegación y pruebas de integración de la vista (Frontend)

**Feature:** `016-dashboard-operativo-operadores-tecnicos`  
**Requisitos:** `RF-1` a `RF-39` | **RNF:** Seguridad, Accesibilidad

## Archivos creados y modificados

- `frontend/src/components/ProtectedRoute.jsx` (modificado)
- `frontend/src/App.jsx` (modificado)
- `frontend/src/components/Navbar.jsx` (modificado)
- `frontend/src/pages/HomePage.jsx` (modificado)
- `frontend/src/pages/HomePage.css` (modificado)
- `frontend/src/pages/OperationalDashboardPage.jsx` (modificado: soporte de IDs numéricos y cadena en `loadIncidentDetail`)
- `frontend/src/pages/OperationalDashboardPage.test.jsx` (creado)
- `frontend/src/App.test.jsx` (modificado)
- `frontend/src/components/Navbar.test.jsx` (modificado)
- `docs/016-dashboard-operativo-operadores-tecnicos/08-tarea.md` (creado)

## Resumen de implementación

1. **Protección de ruta RBAC con mensaje personalizado (`ProtectedRoute.jsx` y `App.jsx`):**
   - `ProtectedRoute` incorpora la prop opcional `deniedMessage` y la reenvía como `message={deniedMessage}` a `RoleGuard` de forma retrocompatible.
   - `App.jsx` registra la vista diferida `OperationalDashboardPage` (`lazy(() => import('./pages/OperationalDashboardPage'))`) en `/operational-dashboard` envuelta en `<ProtectedRoute allowedRoles={['OPERATOR', 'ADMIN', 'TECHNICIAN']} deniedMessage="Acceso denegado: no dispones de permisos de operador, técnico o administrador">`.

2. **Navegación principal (`Navbar.jsx`, `HomePage.jsx` y `HomePage.css`):**
   - Se añade el enlace *"Dashboard Operativo"* (`/operational-dashboard`) visible exclusivamente para `OPERATOR`, `ADMIN` y `TECHNICIAN` (`hasOperatorAccess`).
   - Se mantiene *"Analítica"* (`/analytics`) visible únicamente para `ANALYST`, `ADMIN` y `OPERATOR`, oculto para `TECHNICIAN` y `CITIZEN` (`RF-4`).

3. **Pruebas de integración y enrutamiento (`OperationalDashboardPage.test.jsx`, `App.test.jsx`, `Navbar.test.jsx`):**
   - Cobertura de flujos completos para `OPERATOR`, `ADMIN` y `TECHNICIAN` en `OperationalDashboardPage`.
   - Redirección a `/login` sin autenticar (`RF-2`) y bloqueo RBAC con aviso explícito de acceso denegado para `CITIZEN` y `ANALYST` (`RF-3`), además de ausencia de enlace y acceso a `/analytics` para `TECHNICIAN` (`RF-4`).
   - Validación de *debounce* de `300 ms` en texto libre y en movimiento del mapa (`RF-21`, `RF-26`), independencia del mapa frente a KPIs y listado (`RF-17`, `RF-29`), paginación independiente (`RF-30`), fechas parciales, mismo día inclusivo e invertidas sin peticiones HTTP (`RF-20`, `RF-25`).
   - Descarte silencioso de cancelaciones (`AbortError`/`ERR_CANCELED`), aviso diferenciado de área visible vacía frente a estado vacío global (`RF-38`, `RF-39`), detalle en modo `readOnly={true}` con degradación controlada de AEMET/EMT y reintento local sin disparar error global (`RF-31`, `RF-32`, `RF-37`), degradación local del catálogo de departamentos, error global con reintento manual conservando filtros (`RF-36`) y ausencia de `setInterval` (`RF-35`).

## Verificación

- `npx vitest run src/pages/OperationalDashboardPage.test.jsx src/App.test.jsx src/components/Navbar.test.jsx src/pages/HomePage.test.jsx`: **4 archivos, 43 tests en verde** (`HomePage.test.jsx`: 7, `Navbar.test.jsx`: 7, `OperationalDashboardPage.test.jsx`: 11, `App.test.jsx`: 18).
- `npm run lint`: **0 errores, 0 advertencias**.
