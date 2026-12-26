# QA Note — Feature 016: Dashboard operativo para operadores y técnicos

**Fecha de validación:** 2026-12-19  
**Rama:** `feature/016-dashboard-operativo-operadores-tecnicos`  
**Origen:** Issue #100 · `DD-013` (`RF-1`, `O1`) · `ADR-022`  
**Veredicto:** **APROBADA (Validación superada con éxito)**

---

## 1. Resumen de la validación

Se ha validado de forma exhaustiva la **Feature 016 — Dashboard operativo para operadores y técnicos**, confirmando el cumplimiento de los **39 requisitos funcionales (`RF-1` a `RF-39`)**, los **5 requisitos no funcionales**, todos los **casos límite** y los **8 criterios de aceptación** de `features/016-dashboard-operativo-operadores-tecnicos/spec.md`:

- **API v2 dedicada y seguridad RBAC (`ADR-022`):** Endpoints `/api/v2/dashboard/operational/{kpis,map/clusters,incidents,incidents/{id}}` protegidos en doble capa (`SecurityConfig` + `@PreAuthorize`) exclusivamente para `OPERATOR`, `TECHNICIAN` y `ADMIN`, manteniendo `/api/v2/analytics/**` denegado a `TECHNICIAN` (`HTTP 403`).
- **Aislamiento obligatorio de `TECHNICIAN`:** Filtrado en servidor mediante `IncidentSpecifications.hasAssignedTechnician` (`Tareas.isActive = true`) en KPIs, mapa y listado, y comprobación explícita de asignación activa en el detalle operativo (`HTTP 403` ante incidencias ajenas).
- **Motor de KPIs y mapa reutilizado:** Cálculo determinista de los 6 KPIs informativos con borde estricto `< 20%` restante para riesgo SLA (`72h / 168h / 360h / 720h`, prioridad `null -> MEDIUM`), ventana de 7 días por fecha de resolución (`AnalyticsService.findResolutionTime`) o por fecha de creación con filtro temporal, exclusión de `REJECTED` en SLA (`—` si no hay evaluables), clustering SQL por cuadrícula (`ADR-11`) y soporte explícito para `CLOSED`/`REJECTED` cuando se eligen en el filtro.
- **Integración PostgreSQL 16 real verificada:** `OperationalDashboardPostgresIntegrationTest` ejecutado con éxito (`1/1` verde, `0` fallos) sobre PostgreSQL `16.15` en Docker Compose.
- **Frontend unificado (`/operational-dashboard`):** Ruta diferida (`lazy`), 6 tarjetas informativas, barra de filtros con *debounce* de `300 ms` en texto y mapa, fechas parciales/mismo día/invertidas, listado paginado de 10 elementos independiente del movimiento del mapa, `IncidentsMap` con mensaje vacío diferenciado por área visible, `IncidentDetailModal` en modo `readOnly={true}` preservando `ExternalContextCard` (AEMET/EMT degradado) y enlace directo a `/operator-panel`, error global con reintento manual (sin refresco automático) y errores locales en detalle/departamentos.

---

## 2. Tabla de Trazabilidad de Requisitos Funcionales (EARS) y Cobertura de Tests

| RF | Descripción resumida | Cobertura de Tests | Estado |
| --- | --- | --- | --- |
| **RF-1** | Acceso al Dashboard Operativo desde la navegación principal solo para `OPERATOR`, `TECHNICIAN` y `ADMIN` | `App.test.jsx`, `Navbar.test.jsx`, `HomePage.test.jsx` | Verde |
| **RF-2** | Usuario no autenticado redirige a `/login` y API devuelve HTTP 401 | `App.test.jsx`, `OperationalDashboardControllerV2SecurityTest` | Verde |
| **RF-3** | Roles no autorizados (`CITIZEN`, `ANALYST`, etc.) reciben aviso de acceso restringido y HTTP 403 | `App.test.jsx`, `OperationalDashboardControllerV2SecurityTest` | Verde |
| **RF-4** | `TECHNICIAN` mantiene denegada Analítica (`/analytics` y `/api/v2/analytics/summary`) y accede solo a KPIs operativos | `Navbar.test.jsx`, `App.test.jsx`, `OperationalDashboardControllerV2SecurityTest` | Verde |
| **RF-5** | Aislamiento obligatorio de `TECHNICIAN` en KPIs, mapa, listado y detalle a asignaciones activas | `OperationalDashboardSpecificationsTest`, `OperationalDashboardPostgresIntegrationTest`, `OperationalDashboardServiceTest` | Verde |
| **RF-6** | `TECHNICIAN` recibe HTTP 403 al consultar detalle operativo de incidencia ajena | `OperationalDashboardServiceTest`, `OperationalDashboardControllerV2SecurityTest` | Verde |
| **RF-7** | Indicador *"Mis asignadas"* activo y bloqueado para `TECHNICIAN` | `IncidentFilterBar.test.jsx`, `OperationalDashboardPage.test.jsx` | Verde |
| **RF-8** | Indicador *"Mis asignadas"* oculto para `OPERATOR` y `ADMIN` | `IncidentFilterBar.test.jsx`, `OperationalDashboardPage.test.jsx` | Verde |
| **RF-9** | Ámbito global de toda la ciudad por defecto para `OPERATOR` y `ADMIN` | `OperationalDashboardServiceTest`, `OperationalDashboardPage.test.jsx` | Verde |
| **RF-10** | Visualización uniforme de 6 tarjetas informativas para todos los roles autorizados | `OperationalKpiGrid.test.jsx`, `OperationalDashboardPage.test.jsx` | Verde |
| **RF-11** | *"Críticas o en riesgo de SLA"*: `CRITICAL`, vencido o estrictamente `< 20%` restante (`null -> MEDIUM`) | `OperationalDashboardServiceTest` | Verde |
| **RF-12** | *"Resueltas recientes"* sin filtro de fechas: `RESOLVED`/`CLOSED` resueltas últimos 7 días (con fallback historial) | `OperationalDashboardServiceTest`, `AnalyticsServiceTest` | Verde |
| **RF-13** | *"Resueltas recientes"* con filtro de fechas: `RESOLVED`/`CLOSED` creadas dentro del rango | `OperationalDashboardServiceTest`, `OperationalKpiGrid.test.jsx` | Verde |
| **RF-14** | Porcentaje de cumplimiento SLA (0–100%) excluyendo `REJECTED` | `OperationalDashboardServiceTest`, `OperationalKpiGrid.test.jsx` | Verde |
| **RF-15** | Marcador explícito `—` cuando no hay incidencias evaluables para SLA | `OperationalDashboardMapperV2Test`, `OperationalDashboardServiceTest`, `OperationalKpiGrid.test.jsx` | Verde |
| **RF-16** | Recálculo de los 6 KPIs al aplicar, modificar o limpiar cualquier filtro | `OperationalDashboardPage.test.jsx` | Verde |
| **RF-17** | KPIs no se recalculan al desplazar o ampliar el mapa | `OperationalDashboardPage.test.jsx` | Verde |
| **RF-18** | Tarjetas KPI estrictamente informativas (no clicables) | `OperationalKpiGrid.test.jsx` | Verde |
| **RF-19** | Carga inicial sin fechas mostrando incidencias activas (excluye `CLOSED` y `REJECTED`) | `OperationalDashboardSpecificationsTest`, `OperationalDashboardServiceTest`, `OperationalDashboardPage.test.jsx` | Verde |
| **RF-20** | Filtros combinables (estado, prioridad, categoría, distrito, fechas completas o parciales, texto) | `OperationalDashboardServiceTest`, `operationalDashboardService.test.js`, `OperationalDashboardPage.test.jsx` | Verde |
| **RF-21** | Retardo de control de `300 ms` en búsqueda por texto libre | `OperationalDashboardPage.test.jsx` | Verde |
| **RF-22** | Filtro por departamento (incluido sin departamento) solo para `OPERATOR`/`ADMIN` | `IncidentFilterBar.test.jsx`, `OperationalDashboardServiceTest`, `OperationalDashboardPage.test.jsx` | Verde |
| **RF-23** | Selección explícita de `CLOSED` o `REJECTED` los muestra en mapa y listado | `OperationalDashboardSpecificationsTest`, `OperationalDashboardServiceTest` | Verde |
| **RF-24** | Limpiar filtros restablece criterios conservando *"Mis asignadas"* en `TECHNICIAN` | `IncidentFilterBar.test.jsx`, `OperationalDashboardPage.test.jsx` | Verde |
| **RF-25** | Rango de fechas invertido bloquea consulta con aviso inline y HTTP 400 en API | `OperationalDashboardServiceTest`, `OperationalDashboardControllerV2SecurityTest`, `OperationalDashboardPage.test.jsx` | Verde |
| **RF-26** | Consulta del mapa por área visible con retardo de `300 ms` al mover/ampliar | `operationalDashboardService.test.js`, `OperationalDashboardPage.test.jsx` | Verde |
| **RF-27** | Agrupación visual de marcadores cercanos (clusters) en el mapa | `OperationalDashboardSpecificationsTest`, `OperationalDashboardPostgresIntegrationTest`, `IncidentsMap.test.jsx` | Verde |
| **RF-28** | Listado paginado de solo consulta (10 por página, creación descendente, 6 campos mínimos) | `OperationalDashboardServiceTest`, `OperationalIncidentsList.test.jsx`, `OperationalDashboardPage.test.jsx` | Verde |
| **RF-29** | Listado y página actual intactos al desplazar o ampliar el mapa | `OperationalDashboardPage.test.jsx` | Verde |
| **RF-30** | Cambio de página recarga únicamente el listado preservando filtros, mapa y KPIs | `OperationalIncidentsList.test.jsx`, `OperationalDashboardPage.test.jsx` | Verde |
| **RF-31** | Detalle en modo `readOnly=true` (sin formularios de comentarios ni botones de gestión de activos/reportes) | `IncidentDetailModal.test.jsx`, `IncidentCommentsSection.test.jsx`, `IncidentReportsSection.test.jsx`, `OperationalDashboardPage.test.jsx` | Verde |
| **RF-32** | Degradación controlada de datos externos AEMET/EMT dentro del detalle sin error global | `IncidentDetailModal.test.jsx`, `OperationalDashboardPage.test.jsx` | Verde |
| **RF-33** | Enlace directo al Panel de Operador / Mis Asignaciones desde dashboard y detalle | `IncidentDetailModal.test.jsx`, `OperationalDashboardPage.test.jsx` | Verde |
| **RF-34** | Botón manual *"Actualizar"* recarga KPIs, mapa y página actual con filtros activos | `OperationalDashboardPage.test.jsx` | Verde |
| **RF-35** | Sin refresco automático periódico (`setInterval`) | `OperationalDashboardPage.test.jsx` | Verde |
| **RF-36** | Error global con aviso explícito y botón *"Reintentar"* conservando filtros ante fallo de KPIs, mapa o listado | `OperationalDashboardPage.test.jsx` | Verde |
| **RF-37** | Error local controlado ante fallo del detalle individual (con reintento) o catálogo de departamentos | `IncidentFilterBar.test.jsx`, `OperationalDashboardPage.test.jsx` | Verde |
| **RF-38** | Estado vacío global (contadores en `0`, SLA en `—`, aviso en mapa y listado) | `OperationalKpiGrid.test.jsx`, `OperationalIncidentsList.test.jsx`, `OperationalDashboardPage.test.jsx` | Verde |
| **RF-39** | Aviso diferenciado de área visible vacía cuando existen resultados fuera de la región visible | `IncidentsMap.test.jsx`, `OperationalDashboardPage.test.jsx` | Verde |

**Cobertura funcional:** **100% (39/39 RF)** · **RNFs cumplidos:** **100% (5/5)**

---

## 3. Métricas de Cobertura Técnica de Código

### Backend (Surefire + JaCoCo)
- **Suite completa (`mvn clean test`):** 879 tests ejecutados · 0 fallos · 0 errores · 3 omitidos (`@EnabledIfPostgresAvailable`).
- **Integración real PostgreSQL 16.15 (`OperationalDashboardPostgresIntegrationTest`):** 1 test ejecutado · 0 fallos · 0 errores · 0 omitidos.
- **Clases analizadas por JaCoCo:** 108 clases.

| Ámbito JaCoCo | Instrucciones | Líneas | Ramas |
| --- | --- | --- | --- |
| **Global Backend (108 clases)** | **82.12%** | **83.68%** | **64.00%** |
| `OperationalDashboardMapperV2` | 100.00% | 100.00% | 100.00% |
| `IncidentSpecifications` | 99.34% | 98.72% | 85.00% |
| `OperationalDashboardService` | 94.80% | 93.13% | 68.18% |
| `OperationalDashboardControllerV2` | 92.44% | 93.75% | 58.33% |

### Frontend (Vitest Coverage v8 + ESLint + Vite Build)
- **Suite completa (`npm run test:coverage`):** 47 archivos de test · **443 tests pasados** · 0 fallos.
- **ESLint (`npm run lint`):** 0 errores, 0 advertencias.
- **Producción (`npm run build`):** `dist/` generado correctamente con carga diferida (`OperationalDashboardPage` en chunk independiente).

| Ámbito Vitest Coverage (v8) | Sentencias | Ramas | Funciones | Líneas |
| --- | --- | --- | --- | --- |
| **Global (`All files`)** | **86.98%** | **77.20%** | **83.38%** | **87.91%** |
| `operationalDashboardService.js` | 100.00% | 80.00% | 100.00% | 100.00% |
| `src/components/Dashboard/*` | 84.84% | 80.00% | 100.00% | 85.93% |
| `OperationalDashboardPage.jsx` | 89.47% | 73.26% | 93.33% | 89.43% |
| `IncidentsMap.jsx` | 96.10% | 85.18% | 88.88% | 97.33% |

---

## 4. Guía de pruebas manuales (todos los roles)

### Preparación del entorno
1. Base de datos PostgreSQL activa: `docker compose up -d`
2. Backend activo en `http://localhost:8080`: `cd Backend && mvn spring-boot:run`
3. Frontend activo en `http://localhost:5173`: `cd frontend && npm run dev`

### Usuarios de prueba (semilla `database/init/diagramUrbanPulse.sql`)

| Rol | Correo | Contraseña | Acceso esperado |
| --- | --- | --- | --- |
| `OPERATOR` | `operator@urbanpulse.es` | `Operator1234` | Acceso total ciudad + filtro departamento + enlace Panel de Operador |
| `ADMIN` | `admin@urbanpulse.es` | `Admin1234` | Acceso total ciudad + filtro departamento + enlace Panel de Operador |
| `TECHNICIAN` (con tareas) | `tech.obras1@urbanpulse.es` | `Operator1234` | Acceso acotado a sus asignadas + badge *"Mis asignadas"* bloqueado + sin departamento + sin Analítica |
| `TECHNICIAN` (sin tareas) | `tech.obras2@urbanpulse.es` | `Operator1234` | Acceso permitido mostrando KPIs en `0`, SLA `—` y estado vacío explícito |
| `CITIZEN` | `citizen@urbanpulse.es` | `Citizen1234` | Acceso denegado (`/operational-dashboard` redirige a `/` con aviso) |
| `ANALYST` | `analyst.central@urbanpulse.es` | `Operator1234` | Acceso denegado (`/operational-dashboard` redirige a `/` con aviso) |

### Escenarios paso a paso

1. **Usuario no autenticado (`RF-2`):**
   - Abre `http://localhost:5173/operational-dashboard` sin iniciar sesión.
   - Comprueba que redirige automáticamente a `/login`.

2. **Rol `OPERATOR` (`operator@urbanpulse.es` / `Operator1234`):**
   - Comprueba en la barra superior que aparecen **Dashboard Operativo**, **Panel de Operador** y **Analítica**.
   - Entra en **Dashboard Operativo** (`/operational-dashboard`):
     - Verifica subtítulo *"Supervisión global de la ciudad"*, enlace *"Ir al Panel de Operador"* y botón *"Actualizar"*.
     - Verifica las **6 tarjetas KPI** informativas (pulsar sobre ellas no aplica ningún filtro) y que **no** aparece *"Mis asignadas"*.
     - Verifica que el selector **Departamento** está visible y poblado.
     - Filtra por texto libre (ej. *"Farola"*), categoría, prioridad o estado `CLOSED`/`REJECTED`: comprueba que KPIs, mapa y listado se actualizan juntos volviendo a la página 1.
     - Introduce una fecha **Desde** posterior a **Hasta**: verifica que aparece el aviso inline de rango inválido sin lanzar peticiones. Pulsa **Limpiar filtros**.
     - Cambia de página en el listado (10 elementos/página): comprueba que los KPIs y el mapa no cambian.
     - Desplaza/amplía el mapa hacia una zona alejada (p. ej. el mar): comprueba el aviso *"No hay incidencias en el área visible del mapa"* mientras KPIs y listado conservan sus datos.
     - Selecciona una incidencia del listado o del mapa: verifica el detalle en **modo solo lectura** (sin formulario de nuevo comentario, sin botones de confirmar/desvincular activos o reportes, con bloque de contexto externo AEMET/EMT degradado si el microservicio externo no está arrancado) y el enlace *"Ir al Panel de Operador"*.

3. **Rol `TECHNICIAN` con asignaciones (`tech.obras1@urbanpulse.es` / `Operator1234`):**
   - Cierra sesión e inicia sesión como `tech.obras1@urbanpulse.es`.
   - Comprueba en la barra superior que aparece **Dashboard Operativo** y **Mis Asignaciones**, pero **NO** aparece **Analítica**.
   - Intenta abrir manualmente `/analytics`: verifica que redirige a `/` con aviso de acceso restringido.
   - Abre `/operational-dashboard`:
     - Verifica subtítulo *"Mis incidencias asignadas"*, enlace *"Ir a Mis Asignaciones"*, badge *"Mis asignadas"* activo y bloqueado (persiste tras pulsar **Limpiar filtros**), y ausencia del selector **Departamento**.
     - Verifica que se muestran las **6 tarjetas KPI** con **Pendientes de validar = 0** y totales acotados exclusivamente a sus incidencias asignadas (menores que los de `OPERATOR`).
     - Abre una incidencia del listado y confirma modo solo lectura + enlace *"Ir a Mis Asignaciones"*.

4. **Rol `TECHNICIAN` sin asignaciones (`tech.obras2@urbanpulse.es` / `Operator1234`):**
   - Inicia sesión y abre `/operational-dashboard`.
   - Verifica que no se muestra error: los 5 contadores aparecen en `0`, **Cumplimiento de SLA** muestra `—`, *"Mis asignadas"* sigue bloqueado y aparece *"No tienes incidencias asignadas actualmente"*.

5. **Rol `ADMIN` (`admin@urbanpulse.es` / `Admin1234`):**
   - Inicia sesión y abre `/operational-dashboard`.
   - Verifica supervisión global de la ciudad, 6 KPIs, selector de departamento y acceso a detalle en modo solo lectura (con historial de auditoría visible para `ADMIN`).

6. **Roles no autorizados — `CITIZEN` (`citizen@urbanpulse.es`) y `ANALYST` (`analyst.central@urbanpulse.es`):**
   - Con cada uno, comprueba que **Dashboard Operativo** no aparece en la barra de navegación.
   - Navega manualmente a `http://localhost:5173/operational-dashboard` y verifica que redirige a `/` mostrando el aviso de acceso restringido.

---

## 5. Resultados de verificación E2E en vivo en navegador (2026-12-19)

Ejecutada contra PostgreSQL `16.15` (datos semilla de 5 000 incidencias), Backend en `http://localhost:8080` y Frontend en `http://localhost:5173` a resolución `1280×800`:

| Escenario | Rol / Usuario | Resultado | Observaciones clave verificadas |
| --- | --- | --- | --- |
| 1 | No autenticado | **PASS** | Redirección automática desde `/operational-dashboard` a `/login`. |
| 2 | `OPERATOR` (`operator@urbanpulse.es`) | **PASS** | 6 KPIs globales (`3750 / 1250 / 1750 / 3493 / 41 / 28,0 %`, `4500` resultados), 6 departamentos cargados, sin *"Mis asignadas"*, filtro texto (`Farola` -> `418` resultados), rango invertido bloqueado con `role="alert"`, filtro `CLOSED` (`250` resultados + mapa actualizado), paginación a pág. 2 sin alterar KPIs, modal solo lectura sin inputs ni botones mutables, degradación AEMET/EMT y enlace *"Ir al Panel de Operador"*. |
| 3 | `TECHNICIAN` con tareas (`tech.obras1@urbanpulse.es`) | **PASS** | Sin enlace *"Analítica"*; `/analytics` redirige a `/` con aviso RBAC; dashboard acotado a `625` incidencias activas con *"Pendientes de validar = 0"*, *"Mis asignadas"* bloqueado (`aria-disabled="true"`) tras limpiar filtros, sin selector de departamento y modal solo lectura con enlace *"Ir a Mis Asignaciones"*. |
| 4 | `TECHNICIAN` sin tareas (`tech.obras2@urbanpulse.es`) | **PASS** | Sin error global; 5 contadores en `0`, SLA en `—`, *"Mis asignadas"* bloqueado y estado vacío *"No tienes incidencias asignadas actualmente"*. |
| 5 | `ADMIN` (`admin@urbanpulse.es`) | **PASS** | Supervisión global (`4500` resultados), selector de departamento y modal solo lectura con *"Historial de Auditoría"* (*Vista Administrador*). |
| 6 | `CITIZEN` y `ANALYST` | **PASS** | Sin enlace *"Dashboard Operativo"* en navegación; acceso manual a `/operational-dashboard` redirigido a `/` con aviso *"Acceso Restringido por Control RBAC"*. |

### Correcciones visuales detectadas y re-verificadas en vivo
1. **Barra de navegación a `1280×800` (`Navbar.css`):** Ajustados anchos/espaciados y `flex-wrap` para eliminar el desbordamiento horizontal al incorporar el enlace *"Dashboard Operativo"* (**re-verificado PASS**: todos los botones dentro del viewport y `0 px` de desbordamiento).
2. **Adaptación integral a modo oscuro nativo (`index.html`, `index.css`, `Navbar.css`, `IncidentFilterBar.css`, `OperationalDashboardPage.css`, `Map.css`, `ExternalContextCard.css`, `IncidentReportsSection.css`, `IncidentAssetCard.css`, `IncidentContextCard.css`, `IncidentCommentsSection.css`, `NotificationBell.css`):** Declarado `<meta name="color-scheme" content="light dark">` y añadidos tokens semánticos en `:root` bajo `@media (prefers-color-scheme: dark)` (`--bg-subtle`, `--card-bg`, `--surface-subtle`, `--input-bg`, `--input-border`, `--hover-bg`, `--text-muted`, `--shadow-sm`), eliminando los paneles blancos en el Dashboard Operativo, barra de filtros, píldoras de navegación y tarjetas internas del modal de detalle manteniendo contraste WCAG AA (**re-verificado PASS**).

### Observaciones de revisión de código atendidas (PR #120)
1. **Alineación de `totalFilteredIncidents` con listado/mapa (`OperationalDashboardService`):** Con `status == null`, los KPIs siguen cargando `RESOLVED`/`CLOSED` para calcular `recentlyResolved` y `slaComplianceRate`, pero `totalFilteredIncidents` excluye `CLOSED` y `REJECTED` para coincidir exactamente con el total de listado y mapa.
2. **Condición simplificada en `isCriticalOrSlaAtRisk`:** Eliminada la comparación redundante `elapsedHours > threshold`, dejando únicamente `elapsedHours > (threshold * SLA_AT_RISK_CONSUMED_RATIO)` (umbral del 80% consumido / < 20% restante).
3. **Fallo restrictivo en `resolveCallerScope`:** Normalización con `trim()` y respuesta HTTP `403 FORBIDDEN` cuando el correo autenticado es vacío o no se encuentra en BD, evitando cualquier caída silenciosa a ámbito global.
4. **Fallback cosmético en `OperationalDashboardPage.jsx`:** `totalFiltered` ahora recurre a `kpis?.totalFilteredIncidents` cuando `listTotalElements` es `0`.
5. **Notas operativas y de alcance confirmadas:**
   - **Cálculo de KPIs en memoria:** `getOperationalKpis` realiza `findAll` sobre el conjunto filtrado y agrega en Java. Es coherente con la decisión de posponer la caché Redis en la issue #100, pero deberá vigilarse/optimizarse (agregación SQL o caché) ante volúmenes altos.
   - **`recentlyResolved` con filtro de fechas:** Cuando se especifica `start` o `end`, el contador suma las incidencias `RESOLVED`/`CLOSED` creadas en dicho rango (no necesariamente resueltas en esas fechas), en consonancia con el subtítulo de la tarjeta y el DTO.
   - **Filtro *"Mis asignadas"*:** No existe toggle conmutable para `OPERATOR`/`ADMIN`; para `TECHNICIAN` se muestra como badge bloqueado y el backend fuerza el aislamiento obligatorio a sus asignaciones activas.

