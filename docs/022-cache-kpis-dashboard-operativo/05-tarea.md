# 05 — Tarea 05: Integrar invalidación `afterCommit` en todos los flujos de escritura de incidencias

**Feature:** 022 — Caché de KPIs del dashboard operativo  
**Rama:** `feature/022-cache-kpis-dashboard-operativo`  
**Referencia arquitectónica:** [ADR-023](../ADR/ADR-023-cache-kpis-dashboard-operativo-caffeine.md)

## Resumen global

Se ha integrado la invalidación diferida al commit transaccional (`evictAfterCommit()`) de `OperationalDashboardKpisCache` en los cuatro servicios de escritura que alteran los KPIs del Dashboard Operativo (`IncidentService`, `IncidentTriageService`, `AssignmentService` y `CitizenReportService`). La inyección se realiza de forma opcional mediante setter `@Autowired(required = false)` con Javadoc en español, manteniendo intactos todos los constructores existentes para conservar el 100% de retrocompatibilidad con las pruebas unitarias previas.

La invalidación se invoca exclusivamente en los métodos core V1 (en los que ya delegan los `*V2`) para evitar registros duplicados de sincronización `afterCommit`. La subtarea de validación contra los criterios de aceptación de `spec.md` queda pendiente para la fase `sdd-validate`.

## Detalle por servicio

1. **`IncidentService`** (`Backend/src/main/java/org/bulbaseros/service/IncidentService.java`):
   - Añadida inyección opcional `setOperationalDashboardKpisCache(OperationalDashboardKpisCache)` y helper privado `evictKpisCacheAfterCommit()`.
   - Invocación en `createIncident(...)` (`RF-12`, delegada por `createIncidentV2`) tras persistir la nueva incidencia.
   - Invocación en `updateIncidentStatus(...)` (`RF-13`, delegada por `updateIncidentStatusV2`) tras persistir el cambio de estado.

2. **`IncidentTriageService`** (`Backend/src/main/java/org/bulbaseros/service/IncidentTriageService.java`):
   - Añadida inyección opcional `setOperationalDashboardKpisCache(OperationalDashboardKpisCache)` y helper privado `evictKpisCacheAfterCommit()`.
   - Invocación en los ocho métodos core: `updatePriority(...)` (`RF-14`), `validateIncident(...)`, `rejectIncident(...)` (delegada también por `markIncidentAsDuplicateV2`), `reevaluateIncident(...)`, `startIntervention(...)` (delegada por `startWorkV2`), `resolveIncident(...)`, `closeIncident(...)` y `reopenIncident(...)` (`RF-13`).

3. **`AssignmentService`** (`Backend/src/main/java/org/bulbaseros/service/AssignmentService.java`):
   - Añadida inyección opcional `setOperationalDashboardKpisCache(OperationalDashboardKpisCache)` y helper privado `evictKpisCacheAfterCommit()`.
   - Invocación en `assignDepartmentsAndTechnicians(...)`, `deactivateAssignments(...)` y `deactivateAllActiveAssignments(...)` (`RF-15`, cubriendo v1 y v2; en `deactivateAllActiveAssignments` solo cuando existen asignaciones activas desactivadas).

4. **`CitizenReportService`** (`Backend/src/main/java/org/bulbaseros/service/CitizenReportService.java`):
   - Añadida inyección opcional `setOperationalDashboardKpisCache(OperationalDashboardKpisCache)` y helper privado `evictKpisCacheAfterCommit()`.
   - Invocación en `unlinkReport(...)` (`RF-16`). No se invalida en `confirmReport(...)` porque no altera ninguno de los seis KPIs.

## Verificación

Las pruebas unitarias específicas de los servicios modificados se ejecutarán con:

```bash
mvn -f Backend/pom.xml test "-Dtest=IncidentServiceTest,IncidentServiceNotificationTest,IncidentTriageServiceTest,AssignmentServiceTest,CitizenReportServiceTest"
```

La cobertura exhaustiva de invalidación, rollback y métricas Actuator se implementa en la Tarea 06 (`OperationalDashboardCacheInvalidationTest`).
