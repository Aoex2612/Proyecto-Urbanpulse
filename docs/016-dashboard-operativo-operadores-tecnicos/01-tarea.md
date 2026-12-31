# Tarea 01 — Especificaciones JPA de ámbito operativo, DTO v2 y mapper de KPIs (Backend)

**Feature:** `016-dashboard-operativo-operadores-tecnicos`  
**Requisitos:** `RF-5`, `RF-10`–`RF-15`, `RF-19`–`RF-20`, `RF-22`–`RF-23` | **RNF:** Seguridad, Lecturas acotadas

## Cambios realizados

1. **Especificaciones JPA operativas (`Backend/src/main/java/org/bulbaseros/specification/IncidentSpecifications.java`):**
   - `hasAssignedTechnician(Long technicianId)`: subconsulta correlacionada `EXISTS` sobre `Tareas` verificando `tareas.incident = root`, `tareas.technician.id = technicianId` y `tareas.isActive = true` (devuelve `null` si `technicianId == null`).
   - `isActiveOperationalStatus()`: predicado `NOT IN (EstadoIncidencia.CLOSED, EstadoIncidencia.REJECTED)` para el comportamiento por defecto sin filtro de estado.
   - `withinBoundingBox(Double minLat, Double maxLat, Double minLng, Double maxLng)`: predicado de coordenadas no nulas dentro de `[minLat, maxLat]` y `[minLng, maxLng]` sin acoplar exclusión de estados finales, permitiendo filtrar explícitamente `CLOSED` o `REJECTED` en el mapa operativo (devuelve `null` si algún límite es `null`).

2. **DTO v2 de KPIs operativos (`Backend/src/main/java/org/bulbaseros/dto/v2/OperationalDashboardKpisResponseV2.java`):**
   - Creado con Lombok (`@Data`, `@Builder`, `@NoArgsConstructor`, `@AllArgsConstructor`) y Javadoc en clase y campos:
     - `activeIncidents` (`long`)
     - `pendingValidation` (`long`)
     - `assignedOrInProgress` (`long`)
     - `criticalOrSlaAtRisk` (`long`)
     - `recentlyResolved` (`long`)
     - `slaComplianceRate` (`Double`, `null` cuando no existen incidencias evaluables)
     - `evaluableSlaCount` (`long`)
     - `totalFilteredIncidents` (`long`)
     - `generatedAt` (`OffsetDateTime`)

3. **Mapper de KPIs (`Backend/src/main/java/org/bulbaseros/mappers/OperationalDashboardMapperV2.java`):**
   - Componente Spring (`@Component`) con `toKpisResponse(...)` para construir `OperationalDashboardKpisResponseV2` desacoplado de las entidades JPA.

4. **Pruebas unitarias y de integración:**
   - `Backend/src/test/java/org/bulbaseros/mappers/OperationalDashboardMapperV2Test.java`: verifica el mapeo completo de KPIs con porcentaje SLA y el caso `slaComplianceRate = null`.
   - `Backend/src/test/java/org/bulbaseros/repository/OperationalDashboardSpecificationsTest.java` (`@DataJpaTest` en H2): verifica `hasAssignedTechnician` (activas vs. inactivas y otros técnicos), `isActiveOperationalStatus`, `withinBoundingBox` (incluyendo coordenadas nulas y estados `CLOSED`/`REJECTED`) y su composición con `IncidenciaRepository.findMapClusters`.
   - `Backend/src/test/java/org/bulbaseros/integration/OperationalDashboardPostgresIntegrationTest.java` (`@EnabledIfPostgresAvailable`): valida en PostgreSQL real la composición de `hasAssignedTechnician` + `withinBoundingBox` + `isActiveOperationalStatus` con `findMapClusters` (`FLOOR`) y listado paginado.

## Verificación ejecutada

Comando ejecutado en `Backend/`:

```bash
mvn test -Dtest=OperationalDashboardMapperV2Test,OperationalDashboardSpecificationsTest,OperationalDashboardPostgresIntegrationTest
```

Resultado (`BUILD SUCCESS`):
- `OperationalDashboardMapperV2Test`: `Tests run: 2, Failures: 0, Errors: 0, Skipped: 0`
- `OperationalDashboardSpecificationsTest`: `Tests run: 4, Failures: 0, Errors: 0, Skipped: 0`
- `OperationalDashboardPostgresIntegrationTest`: `Tests run: 1, Failures: 0, Errors: 0, Skipped: 1` (omitido limpiamente por `@EnabledIfPostgresAvailable` al no estar PostgreSQL levantado)
- **Total:** `Tests run: 7, Failures: 0, Errors: 0, Skipped: 1`
