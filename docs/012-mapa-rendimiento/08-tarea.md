# 012 — Mapa de rendimiento — Tarea 08

## Resumen de implementacion

Se ha implementado la carga diferida por ruta en el enrutador principal de la aplicacion para aislar el modulo de generacion de informes en PDF fuera del paquete inicial y de la vista del mapa (`RF-22`, `NFR-5`):

- **`frontend/src/App.jsx`**:
  - Convertidas las importaciones de todas las paginas (`LoginPage`, `RegisterPage`, `HomePage`, `OperatorPanelPage`, `MapPage`, `MyIncidentsPage`, `AnalyticsPage`) a `lazy(() => import('./pages/...'))` de React.
  - Envuelto `<Routes>` en `<Suspense fallback={<div className="route-loading" role="status" aria-live="polite">Cargando vista...</div>}>`.
  - Conservados intactos `ProtectedRoute` (incluyendo los roles `allowedRoles` de `/operator-panel` y `/analytics`) y todas las redirecciones existentes.
- **`frontend/src/App.test.jsx`**:
  - Adaptadas las 11 pruebas existentes de enrutamiento y proteccion RBAC a aserciones asincronas con `await screen.findByTestId(...)`.
  - Anadida una prueba dedicada que suspende temporalmente la ruta `/map` para verificar el renderizado del fallback accesible (`role="status"`, `aria-live="polite"`, clase `route-loading` y texto `Cargando vista...`) y la posterior resolucion de la vista.

## Verificacion

- `cd frontend; npx vitest run src/App.test.jsx`: **1 archivo, 12 tests pasados** (codigo de salida `0`).
- `cd frontend; npm run lint`: **0 errores, 0 warnings** (codigo de salida `0`).
- `cd frontend; npm run build`: **fallo en fase de empaquetado** (codigo de salida `1`) debido a que falta el paquete `jspdf` en `node_modules`:
  `Error: [vite]: Rolldown failed to resolve import "jspdf" from "C:/Users/felix/Desktop/Desarrollo_en_la_nube/Proyecto-Urbanpulse/frontend/src/utils/reportUtils.js".`
  En la salida previa al fallo se observa la separacion de chunks por ruta (`index-*.js`, `MapPage-*.js`, `AnalyticsPage-*.js`), pero queda pendiente completar `npm run build` tras instalar dependencias (`npm install`) para verificar `frontend/dist/assets/`.
