# Tarea 02 — Servicio `OperationalDashboardService` (KPIs, clusters, listado y detalle operativo) (Backend)

**Feature:** `016-dashboard-operativo-operadores-tecnicos`  
**Requisitos:** `RF-5`–`RF-6`, `RF-9`–`RF-17`, `RF-19`–`RF-20`, `RF-22`–`RF-23`, `RF-25`–`RF-31`, `RF-38` | **RNF:** Seguridad, Lecturas acotadas

## Cambios realizados

1. **Exposición de `findResolutionTime` en `AnalyticsService` (`Backend/src/main/java/org/bulbaseros/service/AnalyticsService.java`):**
   - Cambiada la visibilidad de `findResolutionTime(Incidencia incident, List<CambiosEstado> changes)` de `private` a `public` manteniendo intacta su lógica de cálculo (`RESOLVED` -> `CLOSED` -> `updatedAt` -> `createdAt`) y actualizando su Javadoc.

2. **Servicio operativo dedicado (`Backend/src/main/java/org/bulbaseros/service/OperationalDashboardService.java`):**
   - Servicio `@Service` con `@Transactional(readOnly = true)`, constructor `@Autowired` principal y constructor secundario con `Clock` inyectable opcional para pruebas deterministas.
   - `resolveCallerScope(String userEmail)`: identifica si el usuario autenticado es `TECHNICIAN` para forzar `IncidentSpecifications.hasAssignedTechnician(user.getId())` e ignorar `departmentPublicId` y `unassignedDepartment`. Si un departamento UUID solicitado por `OPERATOR`/`ADMIN` no existe en `DepartamentoRepository`, devuelve respuesta vacía coherente sin error 500.
   - Validaciones HTTP 400 (`ResponseStatusException`): `validateDateRange(start, end)` (admite rangos parciales y rechaza `start.isAfter(end)`), `validateMapBbox` (obligatorios, finitos, `[-90, 90]`, `[-180, 180]`, `min <= max`), `zoom` en `[0, 22]`, `page >= 0` y `size` en `[1, 100]`.
   - `getOperationalKpis(...)`: cuando `status == null`, consulta sin excluir `CLOSED`/`REJECTED`, precarga por lote `CambiosEstadoRepository.findByIncidentIdInOrderByCreatedAtAsc` solo para incidencias `RESOLVED`/`CLOSED`, calcula `activeIncidents`, `pendingValidation`, `assignedOrInProgress`, `criticalOrSlaAtRisk` (`CRITICAL` o `elapsedHours > threshold * 0.80` con borde estricto `< 20%` restante y fallback `null -> MEDIUM`), `recentlyResolved` (últimos 7 días vía `findResolutionTime` sin filtro de fechas o por rango de creación con fechas activas) y `slaComplianceRate` vía `analyticsService.evaluateSla` (`null` si no hay evaluables), mapeando con `OperationalDashboardMapperV2`.
   - `getOperationalMapClusters(...)`: aplica `withinBoundingBox`, filtros activos, `hasAssignedTechnician` (si `TECHNICIAN`) e `isActiveOperationalStatus()` solo cuando `status == null`, reutilizando la estrategia de `MARKERS` (`<= 50`), truncado a `100` (`zoom >= 19`) y cuadrícula `12x12` (`CLUSTERS`) con `IncidentMapClusterMapperV2`.
   - `getOperationalIncidentsPage(...)`: aplica filtros activos, `hasAssignedTechnician` e `isActiveOperationalStatus()` solo cuando `status == null`, paginación estable `Sort.by(DESC, "createdAt", "id")` (tamaño por defecto `10`, máximo `100`) y precarga en lote sin N+1 de asignaciones activas (`findActiveByIncidentIdsWithDetails`) y ciudadanos (`findAllById`) mediante `IncidentMapperV2.toPageResponse`.
   - `getOperationalIncidentDetail(UUID publicId, String userEmail)`: valida existencia (HTTP 404), verifica `TareasRepository.existsByIncidentIdAndTechnicianIdAndIsActiveTrue` para `TECHNICIAN` (HTTP 403 si es ajena) y delega en `IncidentService.getIncidentByPublicId(publicId)`.

3. **Pruebas unitarias (`Backend/src/test/java/org/bulbaseros/service/OperationalDashboardServiceTest.java`):**
   - Pruebas con `Clock` fijo que cubren los 6 KPIs, precarga selectiva de `CambiosEstado`, borde estricto `< 20%` de riesgo SLA, prioridad `null -> MEDIUM`, `recentlyResolved` con y sin rango de fechas y sin historial, `slaComplianceRate = null`, aislamiento de `TECHNICIAN` en KPIs/mapa/listado/detalle (200/403/404), estrategia de clustering/paginación y validaciones HTTP 400 / departamento inexistente.

## Verificación ejecutada

Comando ejecutado en `Backend/`:

```bash
mvn test -Dtest=OperationalDashboardServiceTest,AnalyticsServiceTest
```

Resultado (`BUILD SUCCESS`):
- `AnalyticsServiceTest`: `Tests run: 27, Failures: 0, Errors: 0, Skipped: 0`
- `OperationalDashboardServiceTest`: `Tests run: 10, Failures: 0, Errors: 0, Skipped: 0`
- **Total:** `Tests run: 37, Failures: 0, Errors: 0, Skipped: 0`
