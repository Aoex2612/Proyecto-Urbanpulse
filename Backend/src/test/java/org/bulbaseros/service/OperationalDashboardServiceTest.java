package org.bulbaseros.service;

import org.bulbaseros.config.OperationalDashboardCacheConfig;
import org.bulbaseros.dto.PageResponse;
import org.bulbaseros.dto.v2.IncidentMapClustersResponseV2;
import org.bulbaseros.dto.v2.IncidentResponseV2;
import org.bulbaseros.dto.v2.OperationalDashboardKpisResponseV2;
import org.bulbaseros.entity.CambiosEstado;
import org.bulbaseros.entity.Departamento;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.entity.RolUsuario;
import org.bulbaseros.entity.Tareas;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.mappers.IncidentMapClusterMapperV2;
import org.bulbaseros.mappers.IncidentMapMapperV2;
import org.bulbaseros.mappers.IncidentMapperV2;
import org.bulbaseros.mappers.OperationalDashboardMapperV2;
import org.bulbaseros.repository.CambiosEstadoRepository;
import org.bulbaseros.repository.DepartamentoRepository;
import org.bulbaseros.repository.IncidenciaRepository;
import org.bulbaseros.repository.MapClusterCellProjection;
import org.bulbaseros.repository.TareasRepository;
import org.bulbaseros.repository.UserRepository;
import org.bulbaseros.service.cache.OperationalDashboardKpisCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias exhaustivas para {@link OperationalDashboardService} con {@link Clock} fijo.
 * <p>
 * Verifica el cálculo exacto de los seis KPIs operativos, bordes de riesgo SLA, ventanas de
 * resueltas recientes, cumplimiento de SLA con retorno {@code null} ante ausencia de evaluables,
 * aislamiento RBAC obligatorio para {@code TECHNICIAN}, estrategia de clustering/paginación y
 * validaciones HTTP 400/403/404.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
@ExtendWith(MockitoExtension.class)
class OperationalDashboardServiceTest {

    @Mock
    private IncidenciaRepository incidenciaRepository;

    @Mock
    private CambiosEstadoRepository cambiosEstadoRepository;

    @Mock
    private TareasRepository tareasRepository;

    @Mock
    private DepartamentoRepository departamentoRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private IncidentService incidentService;

    @Spy
    private OperationalDashboardMapperV2 operationalDashboardMapperV2 = new OperationalDashboardMapperV2();

    @Spy
    private IncidentMapperV2 incidentMapperV2 = new IncidentMapperV2();

    @Spy
    private IncidentMapClusterMapperV2 incidentMapClusterMapperV2 =
            new IncidentMapClusterMapperV2(new IncidentMapMapperV2());

    private AnalyticsService analyticsService;
    private OperationalDashboardService operationalDashboardService;

    private OffsetDateTime fixedNow;
    private Clock fixedClock;

    private Usuario operatorUser;
    private Usuario technicianUser;
    private Usuario citizenUser;

    @BeforeEach
    void setUp() {
        fixedNow = OffsetDateTime.of(2026, 12, 18, 12, 0, 0, 0, ZoneOffset.UTC);
        fixedClock = Clock.fixed(fixedNow.toInstant(), ZoneOffset.UTC);

        analyticsService = new AnalyticsService(
                incidenciaRepository,
                cambiosEstadoRepository,
                tareasRepository,
                departamentoRepository,
                null,
                null,
                fixedClock
        );

        operationalDashboardService = new OperationalDashboardService(
                incidenciaRepository,
                cambiosEstadoRepository,
                tareasRepository,
                departamentoRepository,
                userRepository,
                analyticsService,
                incidentService,
                operationalDashboardMapperV2,
                incidentMapperV2,
                incidentMapClusterMapperV2,
                fixedClock
        );

        operatorUser = new Usuario();
        operatorUser.setId(10L);
        operatorUser.setPublicId(UUID.randomUUID());
        operatorUser.setEmail("operator@urbanpulse.es");
        operatorUser.setRole(RolUsuario.OPERATOR);

        technicianUser = new Usuario();
        technicianUser.setId(20L);
        technicianUser.setPublicId(UUID.randomUUID());
        technicianUser.setEmail("tech@urbanpulse.es");
        technicianUser.setRole(RolUsuario.TECHNICIAN);

        citizenUser = new Usuario();
        citizenUser.setId(30L);
        citizenUser.setPublicId(UUID.randomUUID());
        citizenUser.setEmail("citizen@urbanpulse.es");
        citizenUser.setFullName("Ciudadano Prueba");
    }

    private Incidencia buildIncident(Long id, EstadoIncidencia status, PrioridadIncidencia priority,
                                     OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        Incidencia inc = new Incidencia();
        inc.setId(id);
        inc.setPublicId(UUID.randomUUID());
        inc.setTitle("Incidencia " + id);
        inc.setDescription("Descripción " + id);
        inc.setCategory("Alumbrado");
        inc.setDistrict("Centro");
        inc.setStatus(status);
        inc.setPriority(priority);
        inc.setLatitude(36.7213);
        inc.setLongitude(-4.4214);
        inc.setCreatedAt(createdAt);
        inc.setUpdatedAt(updatedAt);
        inc.setCitizen(citizenUser);
        return inc;
    }

    private CambiosEstado buildStatusChange(Incidencia inc, String toStatus, OffsetDateTime createdAt) {
        CambiosEstado change = new CambiosEstado();
        change.setId(inc.getId() * 100);
        change.setIncident(inc);
        change.setToStatus(toStatus);
        change.setCreatedAt(createdAt);
        return change;
    }

    @Nested
    @DisplayName("Cálculo de KPIs operativos")
    class KpiCalculationTests {

        @Test
        @DisplayName("Calcula los 6 KPIs con dataset mixto y precarga cambios de estado solo para RESOLVED/CLOSED")
        @SuppressWarnings("unchecked")
        void shouldCalculateAllSixKpisWithMixedDataset() {
            when(userRepository.findByEmail("operator@urbanpulse.es")).thenReturn(Optional.of(operatorUser));

            Incidencia reported = buildIncident(1L, EstadoIncidencia.REPORTED, PrioridadIncidencia.LOW,
                    fixedNow.minusHours(10), fixedNow.minusHours(10));
            Incidencia validated = buildIncident(2L, EstadoIncidencia.VALIDATED, PrioridadIncidencia.CRITICAL,
                    fixedNow.minusHours(2), fixedNow.minusHours(2));
            Incidencia assigned = buildIncident(3L, EstadoIncidencia.ASSIGNED, PrioridadIncidencia.HIGH,
                    fixedNow.minusHours(170), fixedNow.minusHours(170)); // SLA vencido (>168h)
            Incidencia inProgress = buildIncident(4L, EstadoIncidencia.IN_PROGRESS, PrioridadIncidencia.MEDIUM,
                    fixedNow.minusHours(50), fixedNow.minusHours(50));
            Incidencia reopened = buildIncident(5L, EstadoIncidencia.REOPENED, PrioridadIncidencia.LOW,
                    fixedNow.minusHours(20), fixedNow.minusHours(20));
            Incidencia resolvedRecent = buildIncident(6L, EstadoIncidencia.RESOLVED, PrioridadIncidencia.MEDIUM,
                    fixedNow.minusDays(10), fixedNow.minusDays(2));
            Incidencia closedOld = buildIncident(7L, EstadoIncidencia.CLOSED, PrioridadIncidencia.MEDIUM,
                    fixedNow.minusDays(20), fixedNow.minusDays(10));
            Incidencia rejected = buildIncident(8L, EstadoIncidencia.REJECTED, PrioridadIncidencia.CRITICAL,
                    fixedNow.minusDays(5), fixedNow.minusDays(5));

            when(incidenciaRepository.findAll(any(Specification.class)))
                    .thenReturn(List.of(reported, validated, assigned, inProgress, reopened,
                            resolvedRecent, closedOld, rejected));

            when(cambiosEstadoRepository.findByIncidentIdInOrderByCreatedAtAsc(anyCollection()))
                    .thenReturn(List.of(
                            buildStatusChange(resolvedRecent, "RESOLVED", fixedNow.minusDays(2)),
                            buildStatusChange(closedOld, "CLOSED", fixedNow.minusDays(10))
                    ));

            OperationalDashboardKpisResponseV2 result = operationalDashboardService.getOperationalKpis(
                    null, null, null, null, null, null, null, null, false, "operator@urbanpulse.es");

            assertEquals(5L, result.getActiveIncidents());
            assertEquals(1L, result.getPendingValidation());
            assertEquals(2L, result.getAssignedOrInProgress());
            assertEquals(2L, result.getCriticalOrSlaAtRisk()); // validated (CRITICAL) + assigned (>168h)
            assertEquals(1L, result.getRecentlyResolved()); // solo resolvedRecent (hace 2 días)
            assertEquals(7L, result.getEvaluableSlaCount()); // excluye REJECTED
            // 6 cumplen (reported, validated, inProgress, reopened, resolvedRecent=8d<=15d, closedOld=10d<=15d), 1 incumple (assigned=170h>168h) -> 6/7 = 85.7
            assertEquals(85.7, result.getSlaComplianceRate());
            // Cuando status == null excluye CLOSED y REJECTED para cuadrar con listado y mapa
            assertEquals(6L, result.getTotalFilteredIncidents());
            assertEquals(fixedNow, result.getGeneratedAt());

            ArgumentCaptor<List<Long>> idsCaptor = ArgumentCaptor.forClass(List.class);
            verify(cambiosEstadoRepository).findByIncidentIdInOrderByCreatedAtAsc(idsCaptor.capture());
            assertEquals(List.of(6L, 7L), idsCaptor.getValue());
        }

        @Test
        @DisplayName("Respeta borde estricto < 20% restante en riesgo SLA, prioridad null como MEDIUM y excluye terminales")
        @SuppressWarnings("unchecked")
        void shouldApplyStrictSlaAtRiskBoundaryAndNullPriorityFallback() {
            when(userRepository.findByEmail("operator@urbanpulse.es")).thenReturn(Optional.of(operatorUser));

            // MEDIUM = 360h -> 80% = 288h. Exactamente 288h (20% restante) NO entra en riesgo.
            Incidencia exactBoundary = buildIncident(1L, EstadoIncidencia.VALIDATED, PrioridadIncidencia.MEDIUM,
                    fixedNow.minusHours(288), fixedNow.minusHours(288));
            // 289h (> 288h, < 20% restante) SÍ entra en riesgo.
            Incidencia justOverBoundary = buildIncident(2L, EstadoIncidencia.ASSIGNED, PrioridadIncidencia.MEDIUM,
                    fixedNow.minusHours(289), fixedNow.minusHours(289));
            // Prioridad null se evalúa como MEDIUM (360h -> 288h): 289h entra en riesgo.
            Incidencia nullPriorityAtRisk = buildIncident(3L, EstadoIncidencia.IN_PROGRESS, null,
                    fixedNow.minusHours(289), fixedNow.minusHours(289));
            // Prioridad null en 288h NO entra en riesgo.
            Incidencia nullPriorityExact = buildIncident(4L, EstadoIncidencia.REOPENED, null,
                    fixedNow.minusHours(288), fixedNow.minusHours(288));
            // CRITICAL reciente entra aunque solo lleve 1 hora.
            Incidencia criticalFresh = buildIncident(5L, EstadoIncidencia.REPORTED, PrioridadIncidencia.CRITICAL,
                    fixedNow.minusHours(1), fixedNow.minusHours(1));
            // RESOLVED CRITICAL no entra en criticalOrSlaAtRisk porque no es activa.
            Incidencia resolvedCritical = buildIncident(6L, EstadoIncidencia.RESOLVED, PrioridadIncidencia.CRITICAL,
                    fixedNow.minusHours(100), fixedNow.minusHours(1));

            when(incidenciaRepository.findAll(any(Specification.class)))
                    .thenReturn(List.of(exactBoundary, justOverBoundary, nullPriorityAtRisk,
                            nullPriorityExact, criticalFresh, resolvedCritical));
            when(cambiosEstadoRepository.findByIncidentIdInOrderByCreatedAtAsc(anyCollection()))
                    .thenReturn(Collections.emptyList());

            OperationalDashboardKpisResponseV2 result = operationalDashboardService.getOperationalKpis(
                    null, null, null, null, null, null, null, null, false, "operator@urbanpulse.es");

            assertEquals(5L, result.getActiveIncidents());
            assertEquals(3L, result.getCriticalOrSlaAtRisk());
        }

        @Test
        @DisplayName("Calcula recentlyResolved con fallback sin cambios de estado y con filtro de fechas parcial/completo")
        @SuppressWarnings("unchecked")
        void shouldComputeRecentlyResolvedWithoutHistoryAndWithDateFilters() {
            when(userRepository.findByEmail("operator@urbanpulse.es")).thenReturn(Optional.of(operatorUser));

            // Sin status_changes: usa updatedAt (hace 6 días -> entra)
            Incidencia fallbackUpdatedRecent = buildIncident(1L, EstadoIncidencia.RESOLVED, PrioridadIncidencia.MEDIUM,
                    fixedNow.minusDays(20), fixedNow.minusDays(6));
            // Sin status_changes ni updatedAt: usa createdAt (hace 5 días -> entra)
            Incidencia fallbackCreatedRecent = buildIncident(2L, EstadoIncidencia.CLOSED, PrioridadIncidencia.MEDIUM,
                    fixedNow.minusDays(5), null);
            // Resuelta hace 8 días -> NO entra sin filtro de fechas
            Incidencia resolved8DaysAgo = buildIncident(3L, EstadoIncidencia.RESOLVED, PrioridadIncidencia.MEDIUM,
                    fixedNow.minusDays(15), fixedNow.minusDays(8));

            when(incidenciaRepository.findAll(any(Specification.class)))
                    .thenReturn(List.of(fallbackUpdatedRecent, fallbackCreatedRecent, resolved8DaysAgo));
            when(cambiosEstadoRepository.findByIncidentIdInOrderByCreatedAtAsc(anyCollection()))
                    .thenReturn(Collections.emptyList());

            OperationalDashboardKpisResponseV2 withoutDates = operationalDashboardService.getOperationalKpis(
                    null, null, null, null, null, null, null, null, false, "operator@urbanpulse.es");
            assertEquals(2L, withoutDates.getRecentlyResolved());

            // Con filtro parcial (solo start): contabiliza todas las RESOLVED/CLOSED filtradas
            OperationalDashboardKpisResponseV2 withStartOnly = operationalDashboardService.getOperationalKpis(
                    null, null, fixedNow.minusDays(30), null, null, null, null, null, false, "operator@urbanpulse.es");
            assertEquals(3L, withStartOnly.getRecentlyResolved());
        }

        @Test
        @DisplayName("Devuelve slaComplianceRate null cuando solo hay incidencias REJECTED o lista vacía")
        @SuppressWarnings("unchecked")
        void shouldReturnNullSlaComplianceRateWhenNoEvaluableIncidents() {
            when(userRepository.findByEmail("operator@urbanpulse.es")).thenReturn(Optional.of(operatorUser));

            Incidencia rejected = buildIncident(1L, EstadoIncidencia.REJECTED, PrioridadIncidencia.HIGH,
                    fixedNow.minusDays(1), fixedNow.minusDays(1));
            when(incidenciaRepository.findAll(any(Specification.class))).thenReturn(List.of(rejected));

            OperationalDashboardKpisResponseV2 onlyRejected = operationalDashboardService.getOperationalKpis(
                    null, null, null, null, null, null, null, null, false, "operator@urbanpulse.es");
            assertNull(onlyRejected.getSlaComplianceRate());
            assertEquals(0L, onlyRejected.getEvaluableSlaCount());
            assertEquals(0L, onlyRejected.getTotalFilteredIncidents());

            OperationalDashboardKpisResponseV2 explicitRejected = operationalDashboardService.getOperationalKpis(
                    null, null, null, null, EstadoIncidencia.REJECTED, null, null, null, false, "operator@urbanpulse.es");
            assertNull(explicitRejected.getSlaComplianceRate());
            assertEquals(0L, explicitRejected.getEvaluableSlaCount());
            assertEquals(1L, explicitRejected.getTotalFilteredIncidents());

            when(incidenciaRepository.findAll(any(Specification.class))).thenReturn(Collections.emptyList());
            OperationalDashboardKpisResponseV2 empty = operationalDashboardService.getOperationalKpis(
                    null, null, null, null, null, null, null, null, false, "operator@urbanpulse.es");
            assertEquals(0L, empty.getActiveIncidents());
            assertNull(empty.getSlaComplianceRate());
            assertEquals(0L, empty.getTotalFilteredIncidents());
        }
    }

    @Nested
    @DisplayName("Aislamiento RBAC para TECHNICIAN")
    class TechnicianIsolationTests {

        @Test
        @DisplayName("Ignora departmentPublicId inexistente para TECHNICIAN y devuelve sus KPIs acotados")
        @SuppressWarnings("unchecked")
        void shouldIgnoreDepartmentFilterForTechnicianAndReturnScopedKpis() {
            when(userRepository.findByEmail("tech@urbanpulse.es")).thenReturn(Optional.of(technicianUser));

            Incidencia assignedInc = buildIncident(11L, EstadoIncidencia.ASSIGNED, PrioridadIncidencia.MEDIUM,
                    fixedNow.minusHours(12), fixedNow.minusHours(12));
            when(incidenciaRepository.findAll(any(Specification.class))).thenReturn(List.of(assignedInc));

            UUID randomDepartmentId = UUID.randomUUID();
            OperationalDashboardKpisResponseV2 result = operationalDashboardService.getOperationalKpis(
                    null, null, null, null, null, null, null, randomDepartmentId, true, "tech@urbanpulse.es");

            assertEquals(1L, result.getActiveIncidents());
            assertEquals(0L, result.getPendingValidation());
            assertEquals(1L, result.getAssignedOrInProgress());
            assertEquals(100.0, result.getSlaComplianceRate());
            verifyNoInteractions(departamentoRepository);
        }

        @Test
        @DisplayName("getOperationalIncidentDetail permite asignadas (200), bloquea ajenas (403) y valida existencia (404)")
        void shouldEnforceTechnicianDetailAuthorization() {
            UUID publicId = UUID.randomUUID();
            Incidencia incident = buildIncident(55L, EstadoIncidencia.IN_PROGRESS, PrioridadIncidencia.HIGH,
                    fixedNow.minusHours(5), fixedNow.minusHours(5));
            incident.setPublicId(publicId);

            when(incidenciaRepository.findByPublicId(publicId)).thenReturn(Optional.of(incident));
            when(userRepository.findByEmail("tech@urbanpulse.es")).thenReturn(Optional.of(technicianUser));

            // Asignada activamente -> OK
            when(tareasRepository.existsByIncidentIdAndTechnicianIdAndIsActiveTrue(55L, 20L)).thenReturn(true);
            IncidentResponseV2 expectedDto = IncidentResponseV2.builder().id(publicId.toString()).title("Test").build();
            when(incidentService.getIncidentByPublicId(publicId)).thenReturn(expectedDto);

            IncidentResponseV2 detail = operationalDashboardService.getOperationalIncidentDetail(
                    publicId, "tech@urbanpulse.es");
            assertEquals(publicId.toString(), detail.getId());

            // Ajena -> 403 FORBIDDEN
            when(tareasRepository.existsByIncidentIdAndTechnicianIdAndIsActiveTrue(55L, 20L)).thenReturn(false);
            ResponseStatusException forbidden = assertThrows(ResponseStatusException.class,
                    () -> operationalDashboardService.getOperationalIncidentDetail(publicId, "tech@urbanpulse.es"));
            assertEquals(HttpStatus.FORBIDDEN, forbidden.getStatusCode());
            verify(incidentService, times(1)).getIncidentByPublicId(publicId);

            // Inexistente -> 404 NOT_FOUND
            UUID unknownId = UUID.randomUUID();
            when(incidenciaRepository.findByPublicId(unknownId)).thenReturn(Optional.empty());
            ResponseStatusException notFound = assertThrows(ResponseStatusException.class,
                    () -> operationalDashboardService.getOperationalIncidentDetail(unknownId, "tech@urbanpulse.es"));
            assertEquals(HttpStatus.NOT_FOUND, notFound.getStatusCode());
        }

        @Test
        @DisplayName("resolveCallerScope aplica fallo restrictivo (403) si el correo es vacío o no existe en BD")
        void shouldFailClosedWhenCallerEmailCannotBeResolved() {
            ResponseStatusException blankEmail = assertThrows(ResponseStatusException.class,
                    () -> operationalDashboardService.resolveCallerScope("   "));
            assertEquals(HttpStatus.FORBIDDEN, blankEmail.getStatusCode());

            when(userRepository.findByEmail("desconocido@urbanpulse.es")).thenReturn(Optional.empty());
            ResponseStatusException missingUser = assertThrows(ResponseStatusException.class,
                    () -> operationalDashboardService.resolveCallerScope("desconocido@urbanpulse.es"));
            assertEquals(HttpStatus.FORBIDDEN, missingUser.getStatusCode());
        }
    }

    @Nested
    @DisplayName("Mapa, listado paginado y validaciones")
    class MapListAndValidationTests {

        @Test
        @DisplayName("getOperationalMapClusters devuelve MARKERS <=50, truncado en zoom >=19 y CLUSTERS en alta densidad")
        @SuppressWarnings("unchecked")
        void shouldSwitchBetweenMarkersTruncatedAndClusters() {
            when(userRepository.findByEmail("operator@urbanpulse.es")).thenReturn(Optional.of(operatorUser));

            Incidencia inc1 = buildIncident(1L, EstadoIncidencia.REPORTED, PrioridadIncidencia.HIGH,
                    fixedNow.minusHours(1), fixedNow.minusHours(1));
            when(incidenciaRepository.count(any(Specification.class))).thenReturn(1L);
            when(incidenciaRepository.findAll(any(Specification.class), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(inc1)));

            IncidentMapClustersResponseV2 small = operationalDashboardService.getOperationalMapClusters(
                    36.0, 37.0, -5.0, -4.0, 13, null, null, null, null, null, null, null, null, false,
                    "operator@urbanpulse.es");
            assertEquals("MARKERS", small.getMode());
            assertEquals(1L, small.getTotalElements());
            assertFalse(small.isTruncated());

            // Alta densidad con zoom >= 19 -> MARKERS truncados a 100
            when(incidenciaRepository.count(any(Specification.class))).thenReturn(150L);
            IncidentMapClustersResponseV2 zoomedIn = operationalDashboardService.getOperationalMapClusters(
                    36.0, 37.0, -5.0, -4.0, 19, null, null, null, null, EstadoIncidencia.CLOSED, null, null,
                    null, false, "operator@urbanpulse.es");
            assertEquals("MARKERS", zoomedIn.getMode());
            assertTrue(zoomedIn.isTruncated());

            // Alta densidad con zoom < 19 -> CLUSTERS
            MapClusterCellProjection multiCell = new MapClusterCellProjection(
                    4L, 36.72, -4.42, 36.71, 36.73, -4.43, -4.41, 4, null);
            MapClusterCellProjection singleCell = new MapClusterCellProjection(
                    1L, 36.75, -4.45, 36.75, 36.75, -4.45, -4.45, 2, 1L);
            when(incidenciaRepository.findMapClusters(any(Specification.class), anyDouble(), anyDouble()))
                    .thenReturn(List.of(multiCell, singleCell));
            when(incidenciaRepository.findAllById(List.of(1L))).thenReturn(List.of(inc1));

            IncidentMapClustersResponseV2 clustered = operationalDashboardService.getOperationalMapClusters(
                    36.0, 37.0, -5.0, -4.0, 12, null, null, null, null, null, null, null, null, false,
                    "operator@urbanpulse.es");
            assertEquals("CLUSTERS", clustered.getMode());
            assertEquals(1, clustered.getClusters().size());
            assertEquals(1, clustered.getIncidents().size());
        }

        @Test
        @DisplayName("getOperationalIncidentsPage usa tamaño 10 por defecto, orden estable y precarga en lote sin N+1")
        @SuppressWarnings("unchecked")
        void shouldPaginateWithDefaultSizeTenAndBatchPreload() {
            when(userRepository.findByEmail("operator@urbanpulse.es")).thenReturn(Optional.of(operatorUser));

            Incidencia inc = buildIncident(10L, EstadoIncidencia.ASSIGNED, PrioridadIncidencia.MEDIUM,
                    fixedNow.minusHours(3), fixedNow.minusHours(3));
            when(incidenciaRepository.findAll(any(Specification.class), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(inc)));

            Departamento dept = new Departamento();
            dept.setId(5L);
            dept.setPublicId(UUID.randomUUID());
            dept.setName("Alumbrado");
            Tareas task = new Tareas();
            task.setId(77L);
            task.setIncident(inc);
            task.setDepartment(dept);
            task.setTechnician(technicianUser);
            task.setIsActive(true);

            when(tareasRepository.findActiveByIncidentIdsWithDetails(List.of(10L))).thenReturn(List.of(task));
            when(userRepository.findAllById(anyCollection())).thenReturn(List.of(citizenUser));

            PageResponse<IncidentResponseV2> page = operationalDashboardService.getOperationalIncidentsPage(
                    null, null, null, null, null, null, null, null, false,
                    "operator@urbanpulse.es", null, null);

            assertEquals(1, page.getContent().size());
            ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
            verify(incidenciaRepository).findAll(any(Specification.class), pageableCaptor.capture());
            Pageable usedPageable = pageableCaptor.getValue();
            assertEquals(0, usedPageable.getPageNumber());
            assertEquals(10, usedPageable.getPageSize());
            assertEquals(Sort.by(Sort.Direction.DESC, "createdAt", "id"), usedPageable.getSort());
            verify(tareasRepository).findActiveByIncidentIdsWithDetails(List.of(10L));
            verify(userRepository).findAllById(anyCollection());
        }

        @Test
        @DisplayName("Devuelve respuesta vacía coherente si el departamento UUID no existe para OPERATOR/ADMIN")
        void shouldReturnEmptyCoherentResponsesWhenDepartmentNotFound() {
            UUID missingDept = UUID.randomUUID();
            when(userRepository.findByEmail("operator@urbanpulse.es")).thenReturn(Optional.of(operatorUser));
            when(departamentoRepository.findByPublicId(missingDept)).thenReturn(Optional.empty());

            OperationalDashboardKpisResponseV2 kpis = operationalDashboardService.getOperationalKpis(
                    null, null, null, null, null, null, null, missingDept, false, "operator@urbanpulse.es");
            assertEquals(0L, kpis.getTotalFilteredIncidents());
            assertNull(kpis.getSlaComplianceRate());

            IncidentMapClustersResponseV2 clusters = operationalDashboardService.getOperationalMapClusters(
                    36.0, 37.0, -5.0, -4.0, 12, null, null, null, null, null, null, null, missingDept, false,
                    "operator@urbanpulse.es");
            assertEquals("MARKERS", clusters.getMode());
            assertEquals(0L, clusters.getTotalElements());

            PageResponse<IncidentResponseV2> page = operationalDashboardService.getOperationalIncidentsPage(
                    null, null, null, null, null, null, null, missingDept, false,
                    "operator@urbanpulse.es", 0, 10);
            assertTrue(page.getContent().isEmpty());
            assertEquals(0L, page.getTotalElements());
            verifyNoInteractions(incidenciaRepository);
        }

        @Test
        @DisplayName("Rechaza con HTTP 400 fechas invertidas, bbox/zoom inválidos y paginación fuera de rango")
        void shouldRejectInvalidParametersWithBadRequest() {
            OffsetDateTime start = fixedNow;
            OffsetDateTime end = fixedNow.minusDays(1);

            ResponseStatusException badDates = assertThrows(ResponseStatusException.class,
                    () -> operationalDashboardService.getOperationalKpis(
                            null, null, start, end, null, null, null, null, false, "operator@urbanpulse.es"));
            assertEquals(HttpStatus.BAD_REQUEST, badDates.getStatusCode());

            ResponseStatusException badBbox = assertThrows(ResponseStatusException.class,
                    () -> operationalDashboardService.getOperationalMapClusters(
                            38.0, 36.0, -5.0, -4.0, 12, null, null, null, null, null, null, null, null, false,
                            "operator@urbanpulse.es"));
            assertEquals(HttpStatus.BAD_REQUEST, badBbox.getStatusCode());

            ResponseStatusException badZoom = assertThrows(ResponseStatusException.class,
                    () -> operationalDashboardService.getOperationalMapClusters(
                            36.0, 37.0, -5.0, -4.0, 23, null, null, null, null, null, null, null, null, false,
                            "operator@urbanpulse.es"));
            assertEquals(HttpStatus.BAD_REQUEST, badZoom.getStatusCode());

            ResponseStatusException badPage = assertThrows(ResponseStatusException.class,
                    () -> operationalDashboardService.getOperationalIncidentsPage(
                            null, null, null, null, null, null, null, null, false,
                            "operator@urbanpulse.es", -1, 10));
            assertEquals(HttpStatus.BAD_REQUEST, badPage.getStatusCode());

            ResponseStatusException badSize = assertThrows(ResponseStatusException.class,
                    () -> operationalDashboardService.getOperationalIncidentsPage(
                            null, null, null, null, null, null, null, null, false,
                            "operator@urbanpulse.es", 0, 101));
            assertEquals(HttpStatus.BAD_REQUEST, badSize.getStatusCode());
        }

        @Test
        @DisplayName("Reutiliza la cache de KPIs ante dos llamadas equivalentes sin texto libre")
        void shouldReuseCachedKpisOnEquivalentCalls() {
            ConcurrentMapCacheManager cacheManager = new ConcurrentMapCacheManager(
                    OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE);
            operationalDashboardService.setOperationalDashboardKpisCache(
                    new OperationalDashboardKpisCache(cacheManager));

            when(userRepository.findByEmail("operator@urbanpulse.es")).thenReturn(Optional.of(operatorUser));
            when(incidenciaRepository.findAll(any(Specification.class))).thenReturn(List.of());

            OperationalDashboardKpisResponseV2 first = operationalDashboardService.getOperationalKpis(
                    null, " Alumbrado ", null, null, null, " Distrito Centro ", null, null, false,
                    "operator@urbanpulse.es");
            OperationalDashboardKpisResponseV2 second = operationalDashboardService.getOperationalKpis(
                    "   ", "alumbrado", null, null, null, "centro", null, null, false,
                    "operator@urbanpulse.es");

            assertEquals(first, second);
            verify(incidenciaRepository, times(1)).findAll(any(Specification.class));
        }

        @Test
        @DisplayName("Omite la cache cuando hay texto libre no vacio y la usa si solo contiene espacios")
        void shouldBypassCacheForNonBlankTextAndUseCacheForWhitespace() {
            ConcurrentMapCacheManager cacheManager = new ConcurrentMapCacheManager(
                    OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE);
            operationalDashboardService.setOperationalDashboardKpisCache(
                    new OperationalDashboardKpisCache(cacheManager));

            when(userRepository.findByEmail("operator@urbanpulse.es")).thenReturn(Optional.of(operatorUser));
            when(incidenciaRepository.findAll(any(Specification.class))).thenReturn(List.of());

            // Dos llamadas con texto libre no vacío -> ambas invocan findAll
            operationalDashboardService.getOperationalKpis(
                    "farola", null, null, null, null, null, null, null, false, "operator@urbanpulse.es");
            operationalDashboardService.getOperationalKpis(
                    "farola", null, null, null, null, null, null, null, false, "operator@urbanpulse.es");
            verify(incidenciaRepository, times(2)).findAll(any(Specification.class));

            // Dos llamadas con texto libre solo espacios -> reutilizan caché (solo +1 invocación)
            operationalDashboardService.getOperationalKpis(
                    "   ", null, null, null, null, null, null, null, false, "operator@urbanpulse.es");
            operationalDashboardService.getOperationalKpis(
                    "\t ", null, null, null, null, null, null, null, false, "operator@urbanpulse.es");
            verify(incidenciaRepository, times(3)).findAll(any(Specification.class));
        }

        @Test
        @DisplayName("Comparte ambito global en cache entre OPERATOR y ADMIN")
        void shouldShareGlobalCacheEntryBetweenOperatorAndAdmin() {
            ConcurrentMapCacheManager cacheManager = new ConcurrentMapCacheManager(
                    OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE);
            operationalDashboardService.setOperationalDashboardKpisCache(
                    new OperationalDashboardKpisCache(cacheManager));

            Usuario adminUser = new Usuario();
            adminUser.setId(99L);
            adminUser.setPublicId(UUID.randomUUID());
            adminUser.setEmail("admin@urbanpulse.es");
            adminUser.setRole(RolUsuario.ADMIN);

            when(userRepository.findByEmail("operator@urbanpulse.es")).thenReturn(Optional.of(operatorUser));
            when(userRepository.findByEmail("admin@urbanpulse.es")).thenReturn(Optional.of(adminUser));
            when(incidenciaRepository.findAll(any(Specification.class))).thenReturn(List.of());

            OperationalDashboardKpisResponseV2 fromOperator = operationalDashboardService.getOperationalKpis(
                    null, "Alumbrado", null, null, null, "Centro", null, null, false, "operator@urbanpulse.es");
            OperationalDashboardKpisResponseV2 fromAdmin = operationalDashboardService.getOperationalKpis(
                    null, "alumbrado", null, null, null, "Distrito Centro", null, null, false, "admin@urbanpulse.es");

            assertSame(fromOperator, fromAdmin);
            verify(incidenciaRepository, times(1)).findAll(any(Specification.class));
        }

        @Test
        @DisplayName("Aisla cache entre dos TECHNICIAN distintos e ignora filtros de departamento")
        void shouldIsolateCacheBetweenTechniciansAndIgnoreDepartmentFilters() {
            ConcurrentMapCacheManager cacheManager = new ConcurrentMapCacheManager(
                    OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE);
            operationalDashboardService.setOperationalDashboardKpisCache(
                    new OperationalDashboardKpisCache(cacheManager));

            Usuario techA = new Usuario();
            techA.setId(201L);
            techA.setPublicId(UUID.randomUUID());
            techA.setEmail("tech-a@urbanpulse.es");
            techA.setRole(RolUsuario.TECHNICIAN);

            Usuario techB = new Usuario();
            techB.setId(202L);
            techB.setPublicId(UUID.randomUUID());
            techB.setEmail("tech-b@urbanpulse.es");
            techB.setRole(RolUsuario.TECHNICIAN);

            Incidencia incA = buildIncident(1L, EstadoIncidencia.ASSIGNED, PrioridadIncidencia.HIGH,
                    fixedNow.minusHours(5), fixedNow.minusHours(5));

            when(userRepository.findByEmail("tech-a@urbanpulse.es")).thenReturn(Optional.of(techA));
            when(userRepository.findByEmail("tech-b@urbanpulse.es")).thenReturn(Optional.of(techB));
            when(incidenciaRepository.findAll(any(Specification.class)))
                    .thenReturn(List.of(incA))
                    .thenReturn(List.of());

            OperationalDashboardKpisResponseV2 firstTechA = operationalDashboardService.getOperationalKpis(
                    null, null, null, null, null, null, null, null, false, "tech-a@urbanpulse.es");
            OperationalDashboardKpisResponseV2 techAWithDept = operationalDashboardService.getOperationalKpis(
                    null, null, null, null, null, null, null, UUID.randomUUID(), true, "tech-a@urbanpulse.es");
            OperationalDashboardKpisResponseV2 firstTechB = operationalDashboardService.getOperationalKpis(
                    null, null, null, null, null, null, null, null, false, "tech-b@urbanpulse.es");

            assertSame(firstTechA, techAWithDept);
            assertEquals(1L, firstTechA.getActiveIncidents());
            assertEquals(0L, firstTechB.getActiveIncidents());
            verify(incidenciaRepository, times(2)).findAll(any(Specification.class));
        }

        @Test
        @DisplayName("No toca la cache ante rango de fechas invertido (400) o usuario invalido (403)")
        void shouldNotTouchCacheOnBadRequestOrForbidden() {
            OperationalDashboardKpisCache mockCache = mock(OperationalDashboardKpisCache.class);
            operationalDashboardService.setOperationalDashboardKpisCache(mockCache);

            OffsetDateTime start = fixedNow;
            OffsetDateTime end = fixedNow.minusDays(1);
            ResponseStatusException badDates = assertThrows(ResponseStatusException.class,
                    () -> operationalDashboardService.getOperationalKpis(
                            null, null, start, end, null, null, null, null, false, "operator@urbanpulse.es"));
            assertEquals(HttpStatus.BAD_REQUEST, badDates.getStatusCode());

            ResponseStatusException blankUser = assertThrows(ResponseStatusException.class,
                    () -> operationalDashboardService.getOperationalKpis(
                            null, null, null, null, null, null, null, null, false, "   "));
            assertEquals(HttpStatus.FORBIDDEN, blankUser.getStatusCode());

            when(userRepository.findByEmail("missing@urbanpulse.es")).thenReturn(Optional.empty());
            ResponseStatusException missingUser = assertThrows(ResponseStatusException.class,
                    () -> operationalDashboardService.getOperationalKpis(
                            null, null, null, null, null, null, null, null, false, "missing@urbanpulse.es"));
            assertEquals(HttpStatus.FORBIDDEN, missingUser.getStatusCode());

            verifyNoInteractions(mockCache);
        }
    }
}
