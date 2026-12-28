package org.bulbaseros.service.cache;

import org.bulbaseros.dto.AssignIncidentRequest;
import org.bulbaseros.dto.CreateIncidentRequest;
import org.bulbaseros.dto.DeactivateAssignmentRequest;
import org.bulbaseros.dto.IncidentResponse;
import org.bulbaseros.dto.ReevaluateIncidentRequest;
import org.bulbaseros.dto.RejectIncidentRequest;
import org.bulbaseros.dto.ReopenIncidentRequest;
import org.bulbaseros.dto.ResolveIncidentRequest;
import org.bulbaseros.dto.UpdateIncidentStatusRequest;
import org.bulbaseros.dto.UpdatePriorityRequest;
import org.bulbaseros.dto.ValidateIncidentRequest;
import org.bulbaseros.entity.CambiosEstado;
import org.bulbaseros.entity.CitizenReport;
import org.bulbaseros.entity.CitizenReportReviewStatus;
import org.bulbaseros.entity.Departamento;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.entity.RolUsuario;
import org.bulbaseros.entity.Tareas;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.mappers.AssignmentMapper;
import org.bulbaseros.mappers.CitizenReportMapper;
import org.bulbaseros.mappers.IncidentMapper;
import org.bulbaseros.mappers.StatusChangeMapper;
import org.bulbaseros.repository.CambiosEstadoRepository;
import org.bulbaseros.repository.CitizenReportRepository;
import org.bulbaseros.repository.DepartamentoRepository;
import org.bulbaseros.repository.IncidenciaRepository;
import org.bulbaseros.repository.TareasRepository;
import org.bulbaseros.repository.UserRepository;
import org.bulbaseros.service.AssignmentService;
import org.bulbaseros.service.CitizenReportService;
import org.bulbaseros.service.IncidentService;
import org.bulbaseros.service.IncidentTriageService;
import org.bulbaseros.service.MalagaOpenDataService;
import org.bulbaseros.service.PriorityService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias que verifican la invalidación de la caché de KPIs del Dashboard Operativo
 * ({@link OperationalDashboardKpisCache#evictAfterCommit()}) desde los cuatro servicios de escritura:
 * {@link IncidentService}, {@link IncidentTriageService}, {@link AssignmentService} y
 * {@link CitizenReportService}.
 */
@ExtendWith(MockitoExtension.class)
class OperationalDashboardCacheInvalidationTest {

    @Mock
    private IncidenciaRepository incidenciaRepository;

    @Mock
    private CambiosEstadoRepository cambiosEstadoRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private TareasRepository tareasRepository;

    @Mock
    private DepartamentoRepository departamentoRepository;

    @Mock
    private CitizenReportRepository citizenReportRepository;

    @Mock
    private MalagaOpenDataService malagaOpenDataService;

    @Mock
    private AssignmentService mockAssignmentService;

    @Mock
    private PriorityService priorityService;

    @Mock
    private OperationalDashboardKpisCache mockCache;

    private Usuario operatorUser;
    private Usuario technicianUser;
    private Usuario citizenUser;
    private Departamento department;

    @BeforeEach
    void setUp() {
        department = new Departamento();
        department.setId(1L);
        department.setPublicId(UUID.randomUUID());
        department.setName("Alumbrado");

        operatorUser = new Usuario();
        operatorUser.setId(10L);
        operatorUser.setPublicId(UUID.randomUUID());
        operatorUser.setEmail("operator@urbanpulse.es");
        operatorUser.setFullName("Operador");
        operatorUser.setRole(RolUsuario.OPERATOR);

        technicianUser = new Usuario();
        technicianUser.setId(20L);
        technicianUser.setPublicId(UUID.randomUUID());
        technicianUser.setEmail("tech@urbanpulse.es");
        technicianUser.setFullName("Técnico");
        technicianUser.setRole(RolUsuario.TECHNICIAN);
        technicianUser.setDepartment(department);

        citizenUser = new Usuario();
        citizenUser.setId(30L);
        citizenUser.setPublicId(UUID.randomUUID());
        citizenUser.setEmail("citizen@urbanpulse.es");
        citizenUser.setFullName("Ciudadano");
        citizenUser.setRole(RolUsuario.CITIZEN);
    }

    private Incidencia buildIncident(Long id, EstadoIncidencia status, PrioridadIncidencia priority) {
        Incidencia inc = new Incidencia();
        inc.setId(id);
        inc.setPublicId(UUID.randomUUID());
        inc.setTitle("Incidencia " + id);
        inc.setDescription("Descripción de prueba");
        inc.setCategory("Alumbrado");
        inc.setDistrict("Centro");
        inc.setLatitude(36.7213);
        inc.setLongitude(-4.4214);
        inc.setStatus(status);
        inc.setPriority(priority);
        inc.setCitizen(citizenUser);
        inc.setCreatedAt(OffsetDateTime.now());
        inc.setUpdatedAt(OffsetDateTime.now());
        inc.setReportCount(2);
        return inc;
    }

    @Test
    @DisplayName("IncidentService invalida cache en createIncident y updateIncidentStatus")
    void incidentServiceInvalidatesCacheOnCreateAndStatusUpdate() {
        IncidentMapper incidentMapper = mock(IncidentMapper.class);
        StatusChangeMapper statusChangeMapper = mock(StatusChangeMapper.class);
        IncidentService incidentService = new IncidentService(
                incidenciaRepository,
                cambiosEstadoRepository,
                userRepository,
                incidentMapper,
                statusChangeMapper,
                malagaOpenDataService
        );
        incidentService.setOperationalDashboardKpisCache(mockCache);

        Incidencia saved = buildIncident(1L, EstadoIncidencia.REPORTED, PrioridadIncidencia.MEDIUM);
        when(malagaOpenDataService.isWithinMalagaBounds(36.7213, -4.4214)).thenReturn(true);
        when(userRepository.findByEmail("citizen@urbanpulse.es")).thenReturn(Optional.of(citizenUser));
        when(incidenciaRepository.save(any(Incidencia.class))).thenReturn(saved);
        when(incidentMapper.toDto(any(Incidencia.class))).thenReturn(new IncidentResponse());

        CreateIncidentRequest createRequest = new CreateIncidentRequest();
        createRequest.setTitle("Farola rota");
        createRequest.setDescription("No enciende");
        createRequest.setCategory("Alumbrado");
        createRequest.setLatitude(36.7213);
        createRequest.setLongitude(-4.4214);
        createRequest.setAddress("Calle Larios 1");
        createRequest.setDistrict("Centro");
        createRequest.setNeighborhood("Centro");

        incidentService.createIncident(createRequest, "citizen@urbanpulse.es");
        verify(mockCache, times(1)).evictAfterCommit();

        when(incidenciaRepository.findById(1L)).thenReturn(Optional.of(saved));
        when(userRepository.findByEmail("operator@urbanpulse.es")).thenReturn(Optional.of(operatorUser));
        when(cambiosEstadoRepository.save(any(CambiosEstado.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateIncidentStatusRequest statusRequest = new UpdateIncidentStatusRequest(
                EstadoIncidencia.VALIDATED, "Validada por operador");
        incidentService.updateIncidentStatus(1L, statusRequest, "operator@urbanpulse.es");
        verify(mockCache, times(2)).evictAfterCommit();
    }

    @Test
    @DisplayName("IncidentTriageService invalida cache en todos los flujos de triaje y prioridad")
    void incidentTriageServiceInvalidatesCacheOnAllMutationMethods() {
        IncidentMapper incidentMapper = mock(IncidentMapper.class);
        IncidentTriageService triageService = new IncidentTriageService(
                incidenciaRepository,
                userRepository,
                cambiosEstadoRepository,
                tareasRepository,
                mockAssignmentService,
                priorityService,
                incidentMapper
        );
        triageService.setOperationalDashboardKpisCache(mockCache);

        Incidencia inc = buildIncident(10L, EstadoIncidencia.REPORTED, PrioridadIncidencia.MEDIUM);
        when(userRepository.findByEmail("operator@urbanpulse.es")).thenReturn(Optional.of(operatorUser));
        when(userRepository.findByEmail("tech@urbanpulse.es")).thenReturn(Optional.of(technicianUser));
        when(incidenciaRepository.findById(10L)).thenReturn(Optional.of(inc));
        when(incidenciaRepository.save(any(Incidencia.class))).thenAnswer(inv -> inv.getArgument(0));
        when(cambiosEstadoRepository.save(any(CambiosEstado.class))).thenAnswer(inv -> inv.getArgument(0));
        when(incidentMapper.toDto(any(Incidencia.class))).thenReturn(new IncidentResponse());
        when(tareasRepository.existsByIncidentIdAndTechnicianIdAndIsActiveTrue(10L, 20L)).thenReturn(true);

        // 1. updatePriority
        triageService.updatePriority(10L, new UpdatePriorityRequest(PrioridadIncidencia.HIGH, "Alta"), "operator@urbanpulse.es");
        // 2. validateIncident (REPORTED -> VALIDATED)
        triageService.validateIncident(10L, new ValidateIncidentRequest("Correcta"), "operator@urbanpulse.es");
        // 3. rejectIncident (VALIDATED -> REJECTED)
        triageService.rejectIncident(10L, new RejectIncidentRequest("Motivo de rechazo válido"), "operator@urbanpulse.es");
        // 4. reevaluateIncident (REJECTED -> REPORTED)
        triageService.reevaluateIncident(10L, new ReevaluateIncidentRequest(EstadoIncidencia.REPORTED, "Reevaluación válida"), "operator@urbanpulse.es");
        // 5. startIntervention (ASSIGNED -> IN_PROGRESS)
        inc.setStatus(EstadoIncidencia.ASSIGNED);
        triageService.startIntervention(10L, "tech@urbanpulse.es");
        // 6. resolveIncident (IN_PROGRESS -> RESOLVED)
        triageService.resolveIncident(10L, new ResolveIncidentRequest("Se ha reparado correctamente la incidencia"), "tech@urbanpulse.es");
        // 7. reopenIncident (RESOLVED -> REOPENED)
        triageService.reopenIncident(10L, new ReopenIncidentRequest("Persiste el problema"), "operator@urbanpulse.es");
        // 8. closeIncident (RESOLVED -> CLOSED)
        inc.setStatus(EstadoIncidencia.RESOLVED);
        triageService.closeIncident(10L, "operator@urbanpulse.es");

        verify(mockCache, times(8)).evictAfterCommit();
    }

    @Test
    @DisplayName("AssignmentService invalida cache en assign, deactivate y deactivateAllActiveAssignments")
    void assignmentServiceInvalidatesCacheOnAllMutationMethods() {
        AssignmentMapper assignmentMapper = new AssignmentMapper();
        AssignmentService assignmentService = new AssignmentService(
                tareasRepository,
                departamentoRepository,
                userRepository,
                incidenciaRepository,
                assignmentMapper
        );
        assignmentService.setOperationalDashboardKpisCache(mockCache);

        Incidencia inc = buildIncident(20L, EstadoIncidencia.VALIDATED, PrioridadIncidencia.HIGH);
        Tareas activeTask = new Tareas(inc, department, technicianUser, operatorUser);
        activeTask.setId(100L);
        activeTask.setIsActive(true);

        when(incidenciaRepository.findById(20L)).thenReturn(Optional.of(inc));
        when(incidenciaRepository.existsById(20L)).thenReturn(true);
        when(userRepository.findByEmail("operator@urbanpulse.es")).thenReturn(Optional.of(operatorUser));
        when(departamentoRepository.findAllById(List.of(1L))).thenReturn(List.of(department));
        when(userRepository.findById(20L)).thenReturn(Optional.of(technicianUser));
        when(tareasRepository.findByIncidentIdAndIsActiveTrue(20L))
                .thenReturn(new java.util.ArrayList<>())
                .thenReturn(List.of(activeTask))
                .thenReturn(List.of(activeTask))
                .thenReturn(List.of())
                .thenReturn(List.of(activeTask));
        when(tareasRepository.save(any(Tareas.class))).thenAnswer(inv -> inv.getArgument(0));
        when(incidenciaRepository.save(any(Incidencia.class))).thenAnswer(inv -> inv.getArgument(0));

        // 1. assignDepartmentsAndTechnicians
        assignmentService.assignDepartmentsAndTechnicians(
                20L, new AssignIncidentRequest(List.of(1L), List.of(20L)), "operator@urbanpulse.es");
        verify(mockCache, times(1)).evictAfterCommit();

        // 2. deactivateAssignments
        assignmentService.deactivateAssignments(
                20L, new DeactivateAssignmentRequest(List.of(1L), List.of(20L)), "operator@urbanpulse.es");
        verify(mockCache, times(2)).evictAfterCommit();

        // 3. deactivateAllActiveAssignments
        activeTask.setIsActive(true);
        assignmentService.deactivateAllActiveAssignments(20L);
        verify(mockCache, times(3)).evictAfterCommit();
    }

    @Test
    @DisplayName("CitizenReportService invalida cache en unlinkReport pero NO en confirmReport")
    void citizenReportServiceInvalidatesOnlyOnUnlinkReport() {
        CitizenReportService citizenReportService = new CitizenReportService(
                citizenReportRepository,
                incidenciaRepository,
                cambiosEstadoRepository,
                userRepository,
                new CitizenReportMapper(),
                null
        );
        citizenReportService.setOperationalDashboardKpisCache(mockCache);

        UUID incPublicId = UUID.randomUUID();
        UUID targetPublicId = UUID.randomUUID();
        UUID reportPublicId = UUID.randomUUID();

        Incidencia current = buildIncident(30L, EstadoIncidencia.REPORTED, PrioridadIncidencia.MEDIUM);
        current.setPublicId(incPublicId);
        Incidencia destination = buildIncident(31L, EstadoIncidencia.REPORTED, PrioridadIncidencia.MEDIUM);
        destination.setPublicId(targetPublicId);

        CitizenReport report = CitizenReport.builder()
                .id(500L)
                .publicId(reportPublicId)
                .incident(current)
                .reporter(citizenUser)
                .description("Reporte ciudadano")
                .latitude(36.7213)
                .longitude(-4.4214)
                .reviewStatus(CitizenReportReviewStatus.PENDING)
                .build();

        when(incidenciaRepository.findByPublicId(incPublicId)).thenReturn(Optional.of(current));
        when(incidenciaRepository.findByPublicIdForUpdate(incPublicId)).thenReturn(Optional.of(current));
        when(incidenciaRepository.findByPublicId(targetPublicId)).thenReturn(Optional.of(destination));
        when(citizenReportRepository.findByPublicId(reportPublicId)).thenReturn(Optional.of(report));
        when(citizenReportRepository.save(any(CitizenReport.class))).thenAnswer(inv -> inv.getArgument(0));
        when(citizenReportRepository.countByIncidentId(30L)).thenReturn(2L);
        when(userRepository.findByEmail("operator@urbanpulse.es")).thenReturn(Optional.of(operatorUser));
        when(cambiosEstadoRepository.save(any(CambiosEstado.class))).thenAnswer(inv -> inv.getArgument(0));

        // confirmReport NO debe invalidar caché
        citizenReportService.confirmReport(incPublicId, reportPublicId, "operator@urbanpulse.es");
        verify(mockCache, never()).evictAfterCommit();

        // unlinkReport SÍ debe invalidar caché
        citizenReportService.unlinkReport(incPublicId, reportPublicId, targetPublicId, "operator@urbanpulse.es");
        verify(mockCache, times(1)).evictAfterCommit();
    }
}
