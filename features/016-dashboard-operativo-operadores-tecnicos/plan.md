# 016 — Dashboard operativo para operadores y técnicos — Plan

_Cómo se implementa lo descrito en `spec.md`. Respeta `constitution/mission.md`, `constitution/tech-stack.md` y el diseño de `docs/SWDD/DD-013-evolucion-arquitectonica-requisitos-finalizacion.md`._

## Enfoque

Se implementará una **API v2 dedicada** bajo `/api/v2/dashboard/operational/**` (`ADR-022`) con cuatro endpoints cohesionados (`kpis`, `map/clusters`, `incidents` e `incidents/{id}`), protegidos en doble capa RBAC (`SecurityConfig` + `@PreAuthorize`) exclusivamente para `OPERATOR`, `TECHNICIAN` y `ADMIN`, manteniendo intacta la restricción de `/api/v2/analytics/**` para `TECHNICIAN`. Toda la lógica de filtrado multicriterio y aislamiento obligatorio del rol `TECHNICIAN` a sus asignaciones activas (`Tareas.isActive = true`) se aplica en servidor reutilizando `IncidentSpecifications`, la agrupación por cuadrícula SQL de `IncidenciaRepositoryCustomImpl` (`ADR-11`), el mapeo sin N+1 de `IncidentMapperV2` y las reglas de SLA vigentes en `AnalyticsService`.

En el frontend React 19 se creará una nueva vista independiente (`/operational-dashboard`, con carga diferida `lazy`) que convive con `/map`, `/operator-panel` y `/analytics`, reutilizando los componentes existentes `IncidentsMap` (clusters, área visible y mensaje vacío configurable), `IncidentFilterBar` (extendido con soporte para ámbito bloqueado de técnico, ocultación de departamento para `TECHNICIAN` y validación inline de fechas) e `IncidentDetailModal` (en modo estrictamente solo lectura sin formularios/botones mutables, manteniendo el contexto externo AEMET/EMT ya implementado y añadiendo un enlace opcional directo al Panel de Operador / Mis Asignaciones). Los filtros sincronizan KPIs, mapa y listado (con *debounce* de `300 ms` en la búsqueda textual); el movimiento/zoom del mapa solo actualiza el mapa con *debounce* de `300 ms` y cancelación `AbortController`; cualquier fallo en los tres bloques principales activa un estado de error global con botón manual de reintento y sin refresco automático, mientras los fallos secundarios (detalle individual, catálogo de departamentos o contexto externo AEMET/EMT) se muestran de forma local y controlada.

## Implementación

_Pasos técnicos concretos, en orden, con trazabilidad a los requisitos de `spec.md` (`RF-1` a `RF-39`)._

### Fase 1 — Backend: especificaciones JPA, DTOs, mapper, servicio y controlador operativo

1. **Extender criterios y especificaciones JPA para ámbito operativo y de técnico** (`RF-5`, `RF-19`, `RF-20`, `RF-22`, `RF-23`):
   - Modificar `Backend/src/main/java/org/bulbaseros/specification/IncidentSpecifications.java`:
     - Añadir `hasAssignedTechnician(Long technicianId)`: subconsulta correlacionada `EXISTS` sobre `Tareas` verificando `tareas.incident = root`, `tareas.technician.id = technicianId` y `tareas.isActive = true`.
     - Añadir `isActiveOperationalStatus()`: predicado `NOT IN (EstadoIncidencia.CLOSED, EstadoIncidencia.REJECTED)` para el comportamiento por defecto sin filtro de estado.
     - Añadir `withinBoundingBox(Double minLat, Double maxLat, Double minLng, Double maxLng)`: predicado reutilizable de coordenadas válidas no nulas dentro del rango `[minLat, maxLat]` y `[minLng, maxLng]` sin acoplar la exclusión de estados finales (permitiendo filtrar explícitamente `CLOSED` o `REJECTED` en el mapa operativo según `RF-23`).

2. **Crear DTO v2 y Mapper para los indicadores generales del Dashboard Operativo** (`RF-10` a `RF-15`, `constitution/tech-stack.md`):
   - Crear `Backend/src/main/java/org/bulbaseros/dto/v2/OperationalDashboardKpisResponseV2.java` (con Lombok `@Data`, `@Builder`, `@NoArgsConstructor`, `@AllArgsConstructor` y Javadoc en clase y campos clave):
     - Campos: `long activeIncidents`, `long pendingValidation`, `long assignedOrInProgress`, `long criticalOrSlaAtRisk`, `long recentlyResolved`, `Double slaComplianceRate` (`null` si no hay incidencias evaluables para mostrar `—`), `long evaluableSlaCount`, `long totalFilteredIncidents`, `OffsetDateTime generatedAt`.
   - Crear `Backend/src/main/java/org/bulbaseros/mappers/OperationalDashboardMapperV2.java` (`@Component` con Javadoc completo):
     - Método `toKpisResponse(...)`: construye el DTO de respuesta de KPIs desacoplado de las entidades JPA.

3. **Exponer utilidad de resolución en `AnalyticsService` e implementar `OperationalDashboardService`** (`RF-5`, `RF-6`, `RF-9` a `RF-17`, `RF-19`, `RF-20`, `RF-22`, `RF-23`, `RF-25` a `RF-30`, `RF-38`):
   - Modificar `Backend/src/main/java/org/bulbaseros/service/AnalyticsService.java`:
     - Cambiar la visibilidad de `findResolutionTime(Incidencia incident, List<CambiosEstado> changes)` de `private` a `public` (manteniendo intacta su lógica: primera transición a `RESOLVED`, si no `CLOSED`, fallback `updatedAt` y en su defecto `createdAt`) para reutilizarla directamente sin duplicación desde `OperationalDashboardService`.
   - Crear `Backend/src/main/java/org/bulbaseros/service/OperationalDashboardService.java` (`@Transactional(readOnly = true)`, con `Clock` inyectable opcional para tests deterministas de ventanas temporales y riesgo SLA):
     - **Resolución y aislamiento por rol (`resolveCallerScope(String userEmail)`):**
       - Busca el usuario por email en `UserRepository`; si su rol es `TECHNICIAN`, obliga a filtrar por `hasAssignedTechnician(user.getId())` e ignora `departmentPublicId` y `unassignedDepartment` (`RF-5`, `RF-22`).
       - Si el departamento UUID no existe en `DepartamentoRepository` (para `OPERATOR`/`ADMIN`), devuelve respuesta vacía coherente (KPIs en `0` / `slaComplianceRate = null`, clusters vacíos o página vacía) sin lanzar 500.
     - **Validación común de parámetros:**
       - `validateDateRange(start, end)`: admite rangos parciales (`start != null && end == null` o `start == null && end != null`); si `start != null && end != null && start.isAfter(end)`, lanza `ResponseStatusException(HttpStatus.BAD_REQUEST, ...)` (`RF-20`, `RF-25`).
       - Validación de `minLat`/`maxLat`/`minLng`/`maxLng`, `zoom` en `[0, 22]`, `page >= 0` y `size` en `[1, 100]` con `HTTP 400`.
     - **Método `getOperationalKpis(...)`** (`RF-10` a `RF-16`, `RF-38`):
       - Construye la `Specification<Incidencia>` con todos los filtros activos (y `hasAssignedTechnician` si es `TECHNICIAN`). Si `status == null`, NO excluye `CLOSED`/`REJECTED` al consultar para poder evaluar correctamente `recentlyResolved` y `slaComplianceRate`; si `status != null`, filtra estrictamente por ese estado.
       - Precarga en una única consulta por lote `CambiosEstadoRepository.findByIncidentIdInOrderByCreatedAtAsc(resolvedIds)` exclusivamente para las incidencias en estado `RESOLVED`/`CLOSED`.
       - Calcula:
         - `activeIncidents`: estados en `{REPORTED, VALIDATED, ASSIGNED, IN_PROGRESS, REOPENED}`.
         - `pendingValidation`: estado `REPORTED`.
         - `assignedOrInProgress`: estados en `{ASSIGNED, IN_PROGRESS}`.
         - `criticalOrSlaAtRisk`: incidencias activas (las 5 anteriores) donde `priority == CRITICAL` OR `elapsedHours > threshold` OR `elapsedHours > threshold * 0.80` (estrictamente menos del 20% restante / más del 80% consumido; el 20% exacto **no** entra en riesgo), usando `AnalyticsService.getSlaThresholdHours(priority)` (`72h / 168h / 360h / 720h`, `null -> MEDIUM`, `RF-11`).
         - `recentlyResolved`: incidencias en `{RESOLVED, CLOSED}`; cuando `start == null && end == null`, contabiliza aquellas cuya fecha de resolución (`analyticsService.findResolutionTime`) sea `>= now.minusDays(7)` (`RF-12`); cuando existe `start` o `end`, contabiliza todas las `RESOLVED`/`CLOSED` del conjunto filtrado cuya fecha de creación cumple el rango (`RF-13`).
         - `slaComplianceRate`: reutiliza `AnalyticsService.evaluateSla(filteredIncidents, statusChangesByIncident, now)`; si `totalCompliant + totalBreached == 0`, asigna `null` (`RF-14`, `RF-15`).
       - Delega la construcción de la respuesta en `OperationalDashboardMapperV2`.
     - **Método `getOperationalMapClusters(...)`** (`RF-5`, `RF-19`, `RF-23`, `RF-26`, `RF-27`):
       - Combina `withinBoundingBox(...)`, los filtros activos, `hasAssignedTechnician` (si `TECHNICIAN`) y `isActiveOperationalStatus()` solo cuando `status == null` (permitiendo `CLOSED`/`REJECTED` cuando `status` se elige explícitamente).
       - Aplica la misma estrategia de `IncidentService.getMapClustersV2`: `count <= 50` -> `MARKERS`, `zoom >= 19` -> hasta `100` `MARKERS` con `truncated`, y en otro caso `incidenciaRepository.findMapClusters(spec, cellLatSize, cellLngSize)` con cuadrícula `12x12` y carga en lote de celdas unitarias, mapeando con `IncidentMapClusterMapperV2`.
     - **Método `getOperationalIncidentsPage(...)`** (`RF-5`, `RF-19`, `RF-23`, `RF-28`, `RF-30`):
       - Combina los filtros activos, `hasAssignedTechnician` (si `TECHNICIAN`) y `isActiveOperationalStatus()` solo cuando `status == null`.
       - Ejecuta consulta paginada estable (`Sort.by(DESC, "createdAt", "id")`, por defecto `page = 0`, `size = 10`, máximo `100`) y mapea con `IncidentMapperV2.toPageResponse` precargando en lote asignaciones activas (`TareasRepository.findActiveByIncidentIdsWithDetails`) y ciudadanos (`UserRepository.findAllById`) para evitar N+1.
     - **Método `getOperationalIncidentDetail(UUID publicId, String userEmail)`** (`RF-5`, `RF-6`, `RF-31`):
       - Recupera la incidencia por `publicId` (HTTP 404 si no existe).
       - Si el usuario autenticado tiene rol `TECHNICIAN`, verifica `TareasRepository.existsByIncidentIdAndTechnicianIdAndIsActiveTrue(incident.getId(), technicianId)`; si es `false`, lanza `ResponseStatusException(HttpStatus.FORBIDDEN, ...)` (`RF-6`).
       - Devuelve el detalle completo en `IncidentResponseV2` (reutilizando `IncidentService.getIncidentByPublicId(publicId)` una vez autorizada la consulta para preservar activos urbanos, contexto ambiental, asignaciones y `reportCount`).

4. **Exponer controlador REST v2 y reglas RBAC en `SecurityConfig`** (`RF-2`, `RF-3`, `RF-4`, `RF-5`, `RF-6`, `RF-25`):
   - Crear `Backend/src/main/java/org/bulbaseros/controller/v2/OperationalDashboardControllerV2.java`:
     - `@RequestMapping("/api/v2/dashboard/operational")`
     - `@PreAuthorize("hasAnyRole('OPERATOR', 'TECHNICIAN', 'ADMIN')")`
     - `GET /kpis` -> `ResponseEntity<OperationalDashboardKpisResponseV2>`
     - `GET /map/clusters` -> `ResponseEntity<IncidentMapClustersResponseV2>`
     - `GET /incidents` -> `ResponseEntity<PageResponse<IncidentResponseV2>>`
     - `GET /incidents/{id}` -> `ResponseEntity<IncidentResponseV2>`
     - Validación de `status` como enumerado (HTTP 400 si no es válido) y extracción del email desde `Authentication`.
   - Modificar `Backend/src/main/java/org/bulbaseros/config/SecurityConfig.java`:
     - Añadir `.requestMatchers("/api/v2/dashboard/operational/**").hasAnyRole("OPERATOR", "TECHNICIAN", "ADMIN")` antes de las reglas genéricas.
     - **Mantener sin cambios** `.requestMatchers("/api/analytics/**", "/api/v1/analytics/**", "/api/v2/analytics/**").hasAnyRole("ANALYST", "ADMIN", "OPERATOR")` (`RF-4`).

### Fase 2 — Frontend: servicio HTTP, componentes reutilizables y vista Dashboard Operativo

5. **Crear servicio cliente HTTP para el Dashboard Operativo** (`RF-10` a `RF-39`):
   - Crear `frontend/src/services/operationalDashboardService.js` (con JSDoc completo):
     - `getOperationalKpis(filters, options)`: `GET /api/v2/dashboard/operational/kpis` soportando `signal` (`AbortController`).
     - `getOperationalMapClusters(viewport, filters, options)`: `GET /api/v2/dashboard/operational/map/clusters` soportando `signal` (`AbortController`).
     - `getOperationalIncidentsPage(filters, page, size, options)`: `GET /api/v2/dashboard/operational/incidents` normalizando la respuesta paginada con `normalizeIncidentPage` (tamaño por defecto `10`) y soportando `signal`.
     - `getOperationalIncidentById(incidentId, options)`: `GET /api/v2/dashboard/operational/incidents/${incidentId}` soportando `signal`.

6. **Adaptar componentes reutilizables de forma retrocompatible** (`RF-7`, `RF-8`, `RF-20`, `RF-22`, `RF-24`, `RF-25`, `RF-31` a `RF-33`, `RF-37` a `RF-39`):
   - Modificar `frontend/src/components/Filters/IncidentFilterBar.jsx` y `IncidentFilterBar.css` (props opcionales con valores por defecto idénticos a los actuales):
     - `showDepartmentFilter` (por defecto `canFilterInternal`; `false` para `TECHNICIAN` y `true` para `OPERATOR`/`ADMIN` en el dashboard, `RF-22`).
     - `departmentDisabled` y `departmentError` (opcionales): si falla `triageService.getDepartments()`, deshabilita el selector de departamentos y muestra aviso local sin bloquear el resto de filtros (`RF-37`).
     - `lockedAssignedScope` (por defecto `false`): cuando es `true` (rol `TECHNICIAN`), renderiza el indicador de ámbito *"Mis asignadas"* en estado activo y no desactivable (`aria-disabled="true"`), conservándolo tras limpiar filtros (`RF-7`, `RF-8`, `RF-24`).
     - `dateRangeError` (opcional): muestra aviso inline `role="alert"` junto a las fechas cuando `startDate > endDate` (`RF-25`).
     - `hideNoResultsNotice` (opcional): delega el aviso de estado vacío al mapa y listado del dashboard.
   - Modificar `frontend/src/components/Map/IncidentsMap.jsx`:
     - Añadir prop opcional `emptyMessage` (por defecto `'No hay incidencias para el rango de fechas seleccionado'` para cero regresiones en `/map`) que permite mostrar el aviso diferenciado en el Dashboard Operativo (`RF-38`, `RF-39`).
   - Modificar `frontend/src/components/Map/IncidentDetailModal.jsx`, `frontend/src/components/Comments/IncidentCommentsSection.jsx` y `frontend/src/components/Map/IncidentReportsSection.jsx` (retrocompatibles, `readOnly = false` por defecto):
     - Añadir prop opcional `readOnly = false` a `IncidentDetailModal`:
       - Propaga `canManage={canManageAssets && !readOnly}` a `IncidentAssetCard` (oculta botones de confirmar/eliminar activos).
       - Propaga `readOnly={readOnly}` a `IncidentCommentsSection` (oculta el formulario de alta de comentarios y los botones de edición en línea manteniendo el muro cronológico visible).
       - Propaga `readOnly={readOnly}` a `IncidentReportsSection` (oculta los botones de confirmar/desvincular manteniendo el listado paginado de reportes y evidencias visible).
     - Añadir prop opcional `managementLink` (`{ to: string, label: string }`): renderiza en el pie del modal un enlace `<Link to={managementLink.to}>` al Panel de Operador o a Mis Asignaciones (`RF-33`), conservando `ExternalContextCard` (AEMET y paradas EMT con degradación controlada, `RF-31`, `RF-32`).

7. **Crear componentes presentacionales dedicados del Dashboard Operativo** (`RF-10` a `RF-18`, `RF-28`, `RF-30`, `RF-31`, `RF-38`):
   - Crear `frontend/src/components/Dashboard/OperationalKpiGrid.jsx` y `OperationalKpiGrid.css`:
     - Renderiza las **6 tarjetas estrictamente informativas** uniformes para todos los roles (`<section aria-label="Indicadores generales operativos">`, sin botones ni `onClick`, `RF-10`, `RF-18`):
       1. *Incidencias activas*
       2. *Pendientes de validar* (en `0` para `TECHNICIAN`)
       3. *Asignadas / en progreso*
       4. *Críticas o en riesgo de SLA* (etiqueta aclaratoria: `CRITICAL`, SLA vencido o `< 20%` restante)
       5. *Resueltas recientes* (subtítulo dinámico: *"Últimos 7 días"* sin filtro de fechas o *"En el periodo filtrado"* con fechas activas)
       6. *Cumplimiento de SLA* (formato `XX,X %` o `—` cuando `slaComplianceRate == null`, `RF-15`)
     - Estados de carga accesibles (`aria-busy`) y contraste AA reutilizando variables CSS del proyecto.
   - Crear `frontend/src/components/Dashboard/OperationalIncidentsList.jsx` y `OperationalIncidentsList.css`:
     - Listado paginado de solo consulta (10 incidencias por página por defecto, ordenadas por creación descendente, `RF-28`, `RF-30`) con tabla/tarjetas responsive mostrando: título, estado, prioridad, categoría, distrito y fecha de creación (`formatDate`).
     - Selección accesible por clic y teclado (`button`) para abrir el detalle en modo solo lectura (`RF-31`).
     - Controles de paginación (*Anterior*, *"Página X de Y (N incidencias)"*, *Siguiente*) y estado vacío explícito (`RF-38`).

8. **Crear la página `OperationalDashboardPage` y conectar navegación/rutas** (`RF-1` a `RF-39`):
   - Crear `frontend/src/pages/OperationalDashboardPage.jsx` y `OperationalDashboardPage.css`:
     - **Cómo se pinta en la interfaz (layout y flujo visual):**
       1. `Navbar` superior común.
       2. **Cabecera operativa:** título (*"Dashboard Operativo"*), subtítulo contextual según rol (*"Supervisión global de la ciudad"* para `OPERATOR`/`ADMIN` o *"Mis incidencias asignadas"* para `TECHNICIAN`), enlace directo a `/operator-panel` (*"Ir al Panel de Operador"* o *"Ir a Mis Asignaciones"*, `RF-33`) y botón manual *"Actualizar"* (`RF-34`, sin `setInterval` ni polling, `RF-35`).
       3. **Bloque de 6 KPIs (`OperationalKpiGrid`):** cuadrícula responsive (3x2 escritorio, 2x3 tableta, 1 columna móvil).
       4. **Barra de filtros (`IncidentFilterBar`):** filtros combinables (`text` con *debounce* de `300 ms`, `category`, `startDate`, `endDate`, `district`, `status`, `priority` y `department` cargado con `triageService.getDepartments()` solo para `OPERATOR`/`ADMIN` con degradación local si falla), badge bloqueado *"Mis asignadas"* solo para `TECHNICIAN`, botón *"Limpiar filtros"* y validación inmediata con `combineDateRanges` (soporta rangos parciales y mismo día; si `startDate > endDate`, muestra aviso inline y no dispara ninguna petición, conservando el último filtro válido cargado, `RF-20` a `RF-25`, `RF-37`).
       5. **Estado de error global (`RF-36`):** si falla cualquiera de los tres bloques principales (KPIs, mapa o listado), reemplaza el área de contenido por un panel de error global (`role="alert"`) con mensaje explícito y botón manual *"Reintentar"*, conservando intactos los filtros seleccionados.
       6. **Aviso local de detalle (`RF-37`):** si falla `getOperationalIncidentById` al pulsar una incidencia, muestra un aviso local con botón *"Reintentar"* y *"Cerrar"* sin activar el error global del dashboard.
       7. **Área operativa principal (layout split responsive):** en escritorio dos columnas —izquierda/principal **Mapa interactivo** reutilizando `IncidentsMap` (sin alta de incidencias, con clusters, popup ligero y `emptyMessage` diferenciado: *"No hay incidencias en el área visible del mapa"* si `totalFiltered > 0 && visible === 0`, frente a *"No hay incidencias para los filtros activos"* / *"No tienes incidencias asignadas actualmente"* si `totalFiltered === 0`, `RF-38`, `RF-39`); derecha/inferior **Listado paginado** (`OperationalIncidentsList`); en móvil/tableta apilados verticalmente.
       8. **Modal de detalle (`IncidentDetailModal`):** al pulsar una incidencia en el mapa o en el listado, solicita `operationalDashboardService.getOperationalIncidentById(id)` (con guarda de secuencia) y abre `IncidentDetailModal` con `readOnly={true}` y `managementLink` hacia `/operator-panel` (`RF-31` a `RF-33`). Los errores del contexto externo AEMET/EMT se degradan localmente en `ExternalContextCard` sin activar error global (`RF-32`).
     - **Orquestación de estados y control de concurrencia (RNF):**
       - *Debounce* de `300 ms` para cambios en `text` (`RF-21`) y *debounce* de `300 ms` + comparación `areViewportsEqual` para movimientos/zoom del mapa (`RF-26`).
       - Tres `AbortController` + contadores de secuencia independientes (`kpis`, `map`, `list`):
         - Al cambiar filtros válidos: resetea `page` a `0` y dispara en paralelo KPIs, mapa (para el `viewport` actual) y listado (`page = 0`, `size = 10`).
         - Al mover/hacer zoom en el mapa (`onViewportChange`): recarga **únicamente** el mapa (sin tocar KPIs ni listado, `RF-17`, `RF-29`).
         - Al cambiar de página en el listado: recarga **únicamente** el listado (`RF-30`).
         - Al pulsar *"Actualizar"* o *"Reintentar"*: recarga los tres bloques en paralelo manteniendo los filtros válidos, el `viewport` actual y la página vigente (`RF-34`, `RF-36`).
         - Al cancelar una petición obsoleta (`AbortError`/`ERR_CANCELED`), se descarta silenciosamente y nunca activa el error global.
   - Modificar `frontend/src/App.jsx` y `frontend/src/components/ProtectedRoute.jsx`:
     - Extender `ProtectedRoute` con prop opcional `deniedMessage` que pasa `message={deniedMessage}` a `RoleGuard` (retrocompatible).
     - Registrar la ruta diferida (`lazy`) `/operational-dashboard` envuelta en `<ProtectedRoute allowedRoles={['OPERATOR', 'ADMIN', 'TECHNICIAN']} deniedMessage="Acceso denegado: no dispones de permisos de operador, técnico o administrador">` (`RF-1`, `RF-2`, `RF-3`).
   - Modificar `frontend/src/components/Navbar.jsx` y `frontend/src/pages/HomePage.jsx`:
     - Añadir el enlace *"Dashboard Operativo"* (`/operational-dashboard`) visible únicamente para `OPERATOR`, `ADMIN` y `TECHNICIAN`, manteniendo *"Analítica"* (`/analytics`) exclusivo para `ANALYST`, `ADMIN` y `OPERATOR` (`RF-1`, `RF-4`).

## Decisiones

- **API v2 dedicada `/api/v2/dashboard/operational/**` (4 endpoints) con aislamiento RBAC de tecnicos y sin Redis inicial — [`ADR-022`](../../docs/ADR/ADR-022-api-dedicada-dashboard-operativo-y-aislamiento-rbac.md):** Se crea un controlador, servicio y mapper dedicados (incluyendo `GET /incidents/{id}` con comprobación de asignación activa para `TECHNICIAN`) en lugar de relajar `/api/v2/analytics/summary` o alterar `/api/v2/incidents/{map/clusters,search,id}`, garantizando `RF-4`, `RF-5`, `RF-6`, `RF-23` y `DD-013` sin regresiones en otras vistas.
- **Reutilización de `IncidentsMap`, `IncidentFilterBar` e `IncidentDetailModal` mediante props aditivas retrocompatibles (`readOnly`, `emptyMessage`, `showDepartmentFilter`, `lockedAssignedScope`, `departmentDisabled`, `dateRangeError`, `managementLink`):** Evita duplicación de componentes cartográficos y de detalle, hereda el clustering (`ADR-11`) y `ExternalContextCard` (AEMET/EMT con degradación controlada), y garantiza el cumplimiento estricto de *Fuera de alcance* al deshabilitar formularios y botones mutables dentro del dashboard (`RF-31`).
- **Exposición de `AnalyticsService.findResolutionTime` en lugar de duplicar la lógica de resolución:** Hace `public` el método existente en `AnalyticsService` para que `OperationalDashboardService` y `AnalyticsService` compartan exactamente el mismo criterio de fecha de resolución y fallback (`status_changes -> updatedAt -> createdAt`) en `RF-12` y SLA.
- **Cuatro consultas desacopladas (`kpis`, `map/clusters`, `incidents`, `incidents/{id}`) con `AbortController` independientes y *debounce* de `300 ms`:** Evita recalcular KPIs o listado al mover el mapa (`RF-17`, `RF-29`), evita tormentas de peticiones al escribir texto libre (`RF-21`) y separa claramente el error global de los 3 bloques principales (`RF-36`) frente a errores locales del detalle o del catálogo de departamentos (`RF-37`).
- **Normalización de fechas con `combineDateRanges` y soporte de rangos parciales:** Permite enviar solo `start`, solo `end`, mismo día inclusivo (`T00:00:00.000Z` a `T23:59:59.999Z`) y bloquear `start > end` tanto en cliente como con HTTP 400 en servidor (`RF-20`, `RF-25`).

## Riesgos

- **Condiciones de carrera entre error global y peticiones abortadas (`AbortController`):** Al cambiar filtros rápido o mover el mapa, cancelar una petición anterior podría disparar falsamente el estado de error global (`RF-36`). *Mitigación:* Filtrar explícitamente `ERR_CANCELED`/`AbortError` y validar el número de secuencia (`requestSeqRef`) antes de actualizar datos o activar el error global.
- **Desfase visual en `IncidentFilterBar` cuando se introduce un rango de fechas invertido:** Al ser el estado de los inputs interno en `IncidentFilterBar`, introducir `startDate > endDate` muestra el aviso de validación mientras la pantalla conserva los últimos resultados válidos cargados. *Mitigación:* Mostrar el aviso `role="alert"` inmediatamente junto a los selectores, retener el último filtro válido en memoria (`lastValidFiltersRef`) y volver a disparar la consulta automáticamente en cuanto el usuario corrija o limpie las fechas.
- **Fallo al cargar el catálogo de departamentos (`triageService.getDepartments()`) o el detalle individual (`getOperationalIncidentById`):** Podrían bloquear innecesariamente el dashboard si se trataran igual que los tres bloques principales. *Mitigación:* Gestionar ambos en estados de error locales independientes (`departmentError` y `detailError` con botón de reintento), sin activar el error global (`RF-37`).
- **Consistencia de `recentlyResolved` con incidencias sin registro en `status_changes`:** Incidencias de datos semilla o migraciones antiguas podrían estar en `RESOLVED`/`CLOSED` sin fila en `status_changes`. *Mitigación:* Reutilizar `AnalyticsService.findResolutionTime` (`status_changes` -> `updatedAt` -> `createdAt`) con precarga por lote `findByIncidentIdInOrderByCreatedAtAsc` limitada solo a IDs resueltos/cerrados.
- **Sobrecarga de consultas SQL en el cálculo de KPIs con alto volumen:** Cargar entidades filtradas en memoria podría incrementar latencia con miles de registros simultáneos. *Mitigación:* Acotar la precarga de `status_changes` solo a `RESOLVED`/`CLOSED`, validar posteriormente con `k6` y añadir agregación SQL/caché solo si se demuestra necesidad real (`DD-013`).

## Estrategia de tests

### Backend (JUnit 5 + Mockito + Spring Security Test + H2 + `@EnabledIfPostgresAvailable`)
- **Unitarios de `OperationalDashboardMapperV2Test` y repositorio H2 (`OperationalDashboardSpecificationsTest`, `@DataJpaTest`):**
  - Mapeo completo de `OperationalDashboardKpisResponseV2` (incluido `slaComplianceRate = null`).
  - Verificación en H2 de `IncidentSpecifications.hasAssignedTechnician`, `isActiveOperationalStatus` y `withinBoundingBox` combinados con `IncidenciaRepository.findMapClusters` (confirmando aislamiento de asignaciones activas del técnico y soporte explícito de `CLOSED` y `REJECTED`).
- **Integración PostgreSQL real (`OperationalDashboardPostgresIntegrationTest`, `@EnabledIfPostgresAvailable`):**
  - Verifica sobre PostgreSQL 16 (omitiéndose limpiamente si no está levantado) la ejecución real de `hasAssignedTechnician` + `findMapClusters` con `FLOOR`, listado paginado y cálculo de KPIs sin errores de dialecto SQL.
- **Unitarios de `OperationalDashboardServiceTest` (con `Clock` fijo inyectado):**
  - Cálculo exacto de los 6 KPIs con dataset mixto (`REPORTED`, `VALIDATED`, `ASSIGNED`, `IN_PROGRESS`, `REOPENED`, `RESOLVED`, `CLOSED`, `REJECTED`).
  - Casos límite de `criticalOrSlaAtRisk` (`RF-11`): prioridad `CRITICAL` reciente, `HIGH` con SLA vencido (`> 168 h`), `MEDIUM` con `< 20%` restante (`289 h` > `288 h`), borde exacto del `20%` restante (`288 h` de `360 h`, **no** entra en riesgo), prioridad `null` evaluada como `MEDIUM`, y exclusión de `RESOLVED`/`CLOSED`/`REJECTED`.
  - Casos límite de `recentlyResolved` (`RF-12`, `RF-13`): sin filtro de fechas (resuelta hace 6 días entra, resuelta hace 8 días no entra, fallback a `updatedAt`/`createdAt` sin `status_changes`), con filtro de fechas completo y parcial (solo `start` o solo `end`, contando `RESOLVED`/`CLOSED` creadas en el rango).
  - Casos límite de `slaComplianceRate` (`RF-14`, `RF-15`): exclusión de `REJECTED`, retorno `null` cuando no hay evaluables (vacío o solo `REJECTED`).
  - Aislamiento de `TECHNICIAN` (`RF-5`, `RF-6`): aplica `hasAssignedTechnician(userId)` e ignora `departmentId`/`unassignedDepartment` en KPIs, clusters y listado; técnico sin asignaciones devuelve ceros y `slaComplianceRate = null`; `getOperationalIncidentDetail` retorna HTTP 200 si está asignada activamente, HTTP 403 si es ajena y HTTP 404 si no existe.
  - Comportamiento de `status == null` vs `status = CLOSED` / `REJECTED` en KPIs, mapa y listado.
  - Validación de errores: `start > end` -> HTTP 400, bbox/zoom inválidos -> HTTP 400, `page < 0` o `size` fuera de `1..100` -> HTTP 400, departamento UUID inexistente -> respuesta vacía sin error.
- **Seguridad y controlador (`OperationalDashboardControllerV2SecurityTest` con MockMvc + Spring Security):**
  - `OPERATOR`, `TECHNICIAN` y `ADMIN` -> HTTP 200 en `/kpis`, `/map/clusters`, `/incidents` y `/incidents/{id}` (para incidencia autorizada).
  - Roles existentes no autorizados (`CITIZEN`, `ANALYST`) -> HTTP 403 en los cuatro endpoints; sin autenticación -> HTTP 401.
  - `TECHNICIAN` -> HTTP 403 al solicitar `GET /api/v2/dashboard/operational/incidents/{foreignId}` (incidencia ajena) y regresión explícita de HTTP 403 en `GET /api/v2/analytics/summary` (`RF-4`, `RF-6`).
  - Respuestas HTTP 400 ante `status` inválido o fechas invertidas.

### Frontend (Vitest + React Testing Library)
- **Unitarios de `operationalDashboardService.test.js`:**
  - Verifica rutas de los cuatro endpoints (`/kpis`, `/map/clusters`, `/incidents`, `/incidents/{id}`), serialización de filtros/viewport/paginación (tamaño por defecto 10), propagación de `signal` (`AbortController`) y normalización de páginas.
- **Unitarios de componentes (`OperationalKpiGrid.test.jsx`, `OperationalIncidentsList.test.jsx`, ampliaciones de `IncidentFilterBar.test.jsx`, `IncidentsMap.test.jsx`, `IncidentDetailModal.test.jsx`, `IncidentCommentsSection.test.jsx` e `IncidentReportsSection.test.jsx`):**
  - `OperationalKpiGrid`: las 6 tarjetas informativas (incluyendo «Pendientes de validar» en `0` para técnico), formato `—` cuando `slaComplianceRate == null`, subtítulo dinámico de resueltas recientes y ausencia de handlers clicables.
  - `OperationalIncidentsList`: listado paginado (10 por página), selección por clic/teclado, navegación entre páginas y estado vacío.
  - `IncidentFilterBar`: visibilidad de departamento según rol, selector deshabilitado con aviso ante `departmentError`, indicador bloqueado *"Mis asignadas"* que persiste tras *"Limpiar filtros"*, y aviso `dateRangeError`.
  - `IncidentsMap`: renderizado de `emptyMessage` personalizado frente al texto por defecto de `/map`.
  - `IncidentDetailModal` (`readOnly={true}` + `managementLink`): muestra comentarios, activos, reportes y `ExternalContextCard` (AEMET/EMT con degradación controlada), oculta formulario/edición de comentarios y botones de confirmar/desvincular activos/reportes, y muestra el enlace directo al Panel de Operador / Mis Asignaciones.
- **Integración de vista (`OperationalDashboardPage.test.jsx`) y rutas (`App.test.jsx` / `Navbar.test.jsx`):**
  - Flujo completo para `OPERATOR` y `ADMIN`: carga inicial sin filtro de fechas y carga de departamentos, sin *"Mis asignadas"*, recálculo sincronizado al filtrar (volviendo a página 0), *debounce* de `300 ms` en búsqueda textual, rangos de fechas parciales y mismo día inclusivo, movimiento del mapa actualizando solo el mapa tras `300 ms`, paginación actualizando solo el listado, botón manual *"Actualizar"* recargando los 3 bloques y ausencia de timers automáticos.
  - Flujo completo para `TECHNICIAN`: ámbito *"Mis asignadas"* bloqueado, sin filtro de departamento, 6 tarjetas con «Pendientes de validar» en `0`, enlace a *"Mis Asignaciones"* y estado vacío sin asignaciones.
  - Estados vacíos diferenciados en mapa: aviso de área visible vacía cuando existen resultados globales fuera de la zona vs. estado vacío global.
  - Detalle en modo solo lectura desde mapa y listado, degradación local de contexto AEMET/EMT, aviso local con reintento ante fallo de `getOperationalIncidentById` y degradación local ante fallo de carga de departamentos (sin disparar error global).
  - Validación de fecha inicio > fecha fin bloqueando peticiones HTTP; descarte silencioso de respuestas canceladas/desfasadas (`AbortError`/`ERR_CANCELED`) sin activar error global; error global cuando falla KPIs, mapa o listado conservando filtros y recuperando al pulsar *"Reintentar"*.
  - Rutas y navegación RBAC: `/operational-dashboard` accesible a `OPERATOR`, `TECHNICIAN` y `ADMIN`; no autenticado redirige a `/login`; `CITIZEN` y `ANALYST` redirigidos con aviso de acceso restringido; `TECHNICIAN` sin enlace ni acceso a `/analytics`.
