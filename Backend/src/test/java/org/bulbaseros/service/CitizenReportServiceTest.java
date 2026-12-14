package org.bulbaseros.service;

import org.bulbaseros.dto.CitizenReportDTO;
import org.bulbaseros.dto.MyIncidentDTO;
import org.bulbaseros.dto.PageResponse;
import org.bulbaseros.entity.CambiosEstado;
import org.bulbaseros.entity.CitizenReport;
import org.bulbaseros.entity.CitizenReportReviewStatus;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.entity.RolUsuario;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.mappers.CitizenReportMapper;
import org.bulbaseros.repository.CambiosEstadoRepository;
import org.bulbaseros.repository.CitizenReportRepository;
import org.bulbaseros.repository.IncidenciaRepository;
import org.bulbaseros.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias de {@link CitizenReportService}.
 * <p>
 * Cubre la busqueda de incidencia candidata, la confirmacion y desvinculacion de reportes con
 * auditoria, la vista ciudadana "Mis incidencias" sin datos de terceros y la consistencia de
 * {@code reportCount} bajo reportes concurrentes (RF-1 a RF-10).
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@ExtendWith(MockitoExtension.class)
class CitizenReportServiceTest {

    @Mock
    private CitizenReportRepository citizenReportRepository;

    @Mock
    private IncidenciaRepository incidenciaRepository;

    @Mock
    private CambiosEstadoRepository cambiosEstadoRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private DuplicateDetectionService duplicateDetectionService;

    private CitizenReportService citizenReportService;

    private Usuario citizen;
    private Usuario operator;
    private Incidencia incident;

    /**
     * Inicializa el servicio con repositorios mockeados y los fixtures comunes.
     */
    @BeforeEach
    void setUp() {
        citizenReportService = new CitizenReportService(citizenReportRepository, incidenciaRepository,
                cambiosEstadoRepository, userRepository, new CitizenReportMapper(), duplicateDetectionService);

        citizen = new Usuario("ciudadano@urbanpulse.es", "hash", "Juan Perez", RolUsuario.CITIZEN);
        citizen.setId(10L);
        citizen.setPublicId(UUID.randomUUID());

        operator = new Usuario("operador@urbanpulse.es", "hash", "Maria Lopez", RolUsuario.OPERATOR);
        operator.setId(20L);
        operator.setPublicId(UUID.randomUUID());

        incident = buildIncident(1L, "Alumbrado");
        incident.setReportCount(2);
    }

    private Incidencia buildIncident(Long id, String category) {
        Incidencia incidencia = new Incidencia("Farola rota", "Farola apagada en calle Larios",
                category, 36.7213, -4.4214, citizen);
        incidencia.setId(id);
        incidencia.setPublicId(UUID.randomUUID());
        incidencia.setStatus(EstadoIncidencia.REPORTED);
        incidencia.setPriority(PrioridadIncidencia.MEDIUM);
        incidencia.setCreatedAt(OffsetDateTime.now().minusHours(1));
        incidencia.setUpdatedAt(OffsetDateTime.now().minusHours(1));
        return incidencia;
    }

    private CitizenReport buildReport(UUID publicId, Incidencia target, Usuario reporter) {
        CitizenReport report = CitizenReport.builder()
                .id(100L)
                .publicId(publicId)
                .incident(target)
                .reporter(reporter)
                .description("La farola no enciende")
                .latitude(36.72130)
                .longitude(-4.42140)
                .reviewStatus(CitizenReportReviewStatus.PENDING)
                .createdAt(OffsetDateTime.now())
                .build();
        return report;
    }

    @Test
    @DisplayName("lockUnificationZone: adquiere el advisory lock transaccional en PostgreSQL")
    void lockUnificationZone_onPostgres_acquiresDatabaseLock() {
        org.springframework.test.util.ReflectionTestUtils.setField(citizenReportService,
                "datasourceUrl", "jdbc:postgresql://localhost:5432/urban_pulse_db");

        citizenReportService.lockUnificationZone("Alumbrado");

        verify(citizenReportRepository).acquireUnificationLock("unification:ALUMBRADO");
    }

    @Test
    @DisplayName("lockUnificationZone: no invoca el lock nativo cuando el motor no es PostgreSQL")
    void lockUnificationZone_onH2_doesNotUseNativeLock() {
        org.springframework.test.util.ReflectionTestUtils.setField(citizenReportService,
                "datasourceUrl", "jdbc:h2:mem:urban_pulse_test");

        citizenReportService.lockUnificationZone("Alumbrado");

        verify(citizenReportRepository, never()).acquireUnificationLock(any());
    }

    @Test
    @DisplayName("unlinkReport: bloquea la incidencia origen con lock pesimista antes de contar reportes")
    void unlinkReport_locksSourceIncidentPessimistically() {
        UUID incidentPublicId = incident.getPublicId();
        UUID reportPublicId = UUID.randomUUID();
        CitizenReport report = buildReport(reportPublicId, incident, citizen);

        when(incidenciaRepository.findByPublicIdForUpdate(incidentPublicId)).thenReturn(Optional.of(incident));
        when(citizenReportRepository.findByPublicId(reportPublicId)).thenReturn(Optional.of(report));
        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(operator));
        when(citizenReportRepository.countByIncidentId(incident.getId())).thenReturn(2L);
        when(citizenReportRepository.save(report)).thenReturn(report);
        when(incidenciaRepository.save(any(Incidencia.class))).thenAnswer(invocation -> {
            Incidencia created = invocation.getArgument(0);
            created.setId(50L);
            created.setPublicId(UUID.randomUUID());
            return created;
        });

        citizenReportService.unlinkReport(incidentPublicId, reportPublicId, null, "operador@urbanpulse.es");

        verify(incidenciaRepository).findByPublicIdForUpdate(incidentPublicId);
        // La lectura sin lock de la incidencia origen ya no se usa en la desvinculacion.
        verify(incidenciaRepository, never()).findByPublicId(incidentPublicId);
    }

    @Test
    @DisplayName("findActiveMatch: sin candidatos devuelve Optional vacio")
    void findActiveMatch_withoutCandidates_returnsEmpty() {
        when(duplicateDetectionService.findActiveUnificationCandidates(36.7213, -4.4214, "Alumbrado"))
                .thenReturn(List.of());

        Optional<Incidencia> result = citizenReportService.findActiveMatch(36.7213, -4.4214, "Alumbrado");

        assertTrue(result.isEmpty());
        verify(duplicateDetectionService).findActiveUnificationCandidates(36.7213, -4.4214, "Alumbrado");
    }

    @Test
    @DisplayName("findActiveMatch: con candidatos devuelve el primero (menor distancia)")
    void findActiveMatch_withCandidates_returnsNearest() {
        Incidencia nearest = buildIncident(2L, "Alumbrado");
        Incidencia farther = buildIncident(3L, "Alumbrado");
        when(duplicateDetectionService.findActiveUnificationCandidates(36.7213, -4.4214, "Alumbrado"))
                .thenReturn(List.of(nearest, farther));

        Optional<Incidencia> result = citizenReportService.findActiveMatch(36.7213, -4.4214, "Alumbrado");

        assertTrue(result.isPresent());
        assertSame(nearest, result.get());
    }

    @Test
    @DisplayName("confirmReport: pasa a CONFIRMED y registra auditoria")
    void confirmReport_setsConfirmedAndAudits() {
        UUID incidentPublicId = incident.getPublicId();
        UUID reportPublicId = UUID.randomUUID();
        CitizenReport report = buildReport(reportPublicId, incident, citizen);

        when(incidenciaRepository.findByPublicId(incidentPublicId)).thenReturn(Optional.of(incident));
        when(citizenReportRepository.findByPublicId(reportPublicId)).thenReturn(Optional.of(report));
        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(operator));
        when(citizenReportRepository.save(report)).thenReturn(report);

        CitizenReportDTO dto = citizenReportService.confirmReport(incidentPublicId, reportPublicId,
                "operador@urbanpulse.es");

        assertEquals(CitizenReportReviewStatus.CONFIRMED, report.getReviewStatus());
        assertEquals(CitizenReportReviewStatus.CONFIRMED, dto.getReviewStatus());
        assertEquals(reportPublicId.toString(), dto.getId());

        ArgumentCaptor<CambiosEstado> audit = ArgumentCaptor.forClass(CambiosEstado.class);
        verify(cambiosEstadoRepository).save(audit.capture());
        assertTrue(audit.getValue().getReason().contains("confirmada"));
        assertEquals(operator.getId(), audit.getValue().getChangedByUser().getId());
    }

    @Test
    @DisplayName("unlinkReport: 409 si la incidencia quedaria sin reportes")
    void unlinkReport_whenLastReport_throwsConflict() {
        UUID incidentPublicId = incident.getPublicId();
        UUID reportPublicId = UUID.randomUUID();
        CitizenReport report = buildReport(reportPublicId, incident, citizen);

        when(incidenciaRepository.findByPublicIdForUpdate(incidentPublicId)).thenReturn(Optional.of(incident));
        when(citizenReportRepository.findByPublicId(reportPublicId)).thenReturn(Optional.of(report));
        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(operator));
        when(citizenReportRepository.countByIncidentId(incident.getId())).thenReturn(1L);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> citizenReportService.unlinkReport(incidentPublicId, reportPublicId, null,
                        "operador@urbanpulse.es"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(citizenReportRepository, never()).save(any());
        verify(incidenciaRepository, never()).decrementReportCount(anyLong());
    }

    @Test
    @DisplayName("unlinkReport: mueve el reporte a la incidencia destino y actualiza contadores")
    void unlinkReport_toValidDestination_updatesCountersAndAudits() {
        UUID incidentPublicId = incident.getPublicId();
        UUID reportPublicId = UUID.randomUUID();
        CitizenReport report = buildReport(reportPublicId, incident, citizen);
        Incidencia destination = buildIncident(4L, "Alumbrado");
        destination.setReportCount(3);

        when(incidenciaRepository.findByPublicIdForUpdate(incidentPublicId)).thenReturn(Optional.of(incident));
        when(citizenReportRepository.findByPublicId(reportPublicId)).thenReturn(Optional.of(report));
        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(operator));
        when(citizenReportRepository.countByIncidentId(incident.getId())).thenReturn(2L);
        when(incidenciaRepository.findByPublicId(destination.getPublicId())).thenReturn(Optional.of(destination));
        when(citizenReportRepository.save(report)).thenReturn(report);

        CitizenReportDTO dto = citizenReportService.unlinkReport(incidentPublicId, reportPublicId,
                destination.getPublicId(), "operador@urbanpulse.es");

        assertSame(destination, report.getIncident());
        assertEquals(CitizenReportReviewStatus.CONFIRMED, report.getReviewStatus());
        assertEquals(destination.getPublicId().toString(), dto.getIncidentId());
        assertEquals(1, incident.getReportCount());
        assertEquals(4, destination.getReportCount());
        verify(incidenciaRepository).decrementReportCount(incident.getId());
        verify(incidenciaRepository).incrementReportCount(destination.getId());

        ArgumentCaptor<CambiosEstado> audits = ArgumentCaptor.forClass(CambiosEstado.class);
        verify(cambiosEstadoRepository, times(2)).save(audits.capture());
        List<CambiosEstado> events = audits.getAllValues();
        assertTrue(events.get(0).getReason().contains("desvinculado"));
        assertTrue(events.get(1).getReason().contains("vinculado manualmente"));
    }

    @Test
    @DisplayName("unlinkReport: 400 si la incidencia destino no esta activa")
    void unlinkReport_toInactiveDestination_throwsBadRequest() {
        UUID incidentPublicId = incident.getPublicId();
        UUID reportPublicId = UUID.randomUUID();
        CitizenReport report = buildReport(reportPublicId, incident, citizen);
        Incidencia destination = buildIncident(5L, "Alumbrado");
        destination.setStatus(EstadoIncidencia.CLOSED);

        when(incidenciaRepository.findByPublicIdForUpdate(incidentPublicId)).thenReturn(Optional.of(incident));
        when(citizenReportRepository.findByPublicId(reportPublicId)).thenReturn(Optional.of(report));
        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(operator));
        when(citizenReportRepository.countByIncidentId(incident.getId())).thenReturn(3L);
        when(incidenciaRepository.findByPublicId(destination.getPublicId())).thenReturn(Optional.of(destination));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> citizenReportService.unlinkReport(incidentPublicId, reportPublicId,
                        destination.getPublicId(), "operador@urbanpulse.es"));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(citizenReportRepository, never()).save(any());
    }

    @Test
    @DisplayName("getMyIncidents: devuelve solo el reporte propio, reportCount y sin datos de terceros")
    void getMyIncidents_returnsOnlyOwnReport() {
        CitizenReport ownReport = buildReport(UUID.randomUUID(), incident, citizen);
        Pageable pageable = PageRequest.of(0, 10);

        when(userRepository.findByEmail("ciudadano@urbanpulse.es")).thenReturn(Optional.of(citizen));
        when(citizenReportRepository.findDistinctIncidentsByReporterId(eq(citizen.getId()), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(incident), pageable, 1));
        when(citizenReportRepository.findByIncidentIdAndReporterId(incident.getId(), citizen.getId()))
                .thenReturn(List.of(ownReport));

        PageResponse<MyIncidentDTO> page = citizenReportService.getMyIncidents(
                "ciudadano@urbanpulse.es", null, 0, 10);

        assertEquals(1L, page.getTotalElements());
        MyIncidentDTO dto = page.getContent().get(0);
        assertEquals(incident.getPublicId().toString(), dto.getId());
        assertEquals(2, dto.getReportCount());
        assertNotNull(dto.getMyReport());
        assertEquals(ownReport.getPublicId().toString(), dto.getMyReport().getId());
        assertEquals("Juan Perez", dto.getMyReport().getReporterName());
        // La vista ciudadana solo expone una coleccion de reportes: el propio.
        assertEquals(1, page.getContent().size());
    }

    @Test
    @DisplayName("getMyIncidents: 400 si el filtro de estado no es valido")
    void getMyIncidents_withInvalidStatus_throwsBadRequest() {
        when(userRepository.findByEmail("ciudadano@urbanpulse.es")).thenReturn(Optional.of(citizen));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> citizenReportService.getMyIncidents("ciudadano@urbanpulse.es", "NO_EXISTE", 0, 10));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    @DisplayName("attachReport concurrente: no pierde incrementos de reportCount ni duplica vinculaciones")
    void attachReport_concurrent_keepsCounterConsistent() throws Exception {
        int concurrentReports = 20;
        AtomicInteger persistedCounter = new AtomicInteger(0);
        AtomicLong idSequence = new AtomicLong(1);
        List<CitizenReport> savedReports = java.util.Collections.synchronizedList(new java.util.ArrayList<>());

        when(citizenReportRepository.save(any(CitizenReport.class))).thenAnswer(invocation -> {
            CitizenReport toSave = invocation.getArgument(0);
            toSave.setId(idSequence.getAndIncrement());
            if (toSave.getPublicId() == null) {
                toSave.setPublicId(UUID.randomUUID());
            }
            savedReports.add(toSave);
            return toSave;
        });
        when(incidenciaRepository.incrementReportCount(incident.getId()))
                .thenAnswer(invocation -> persistedCounter.incrementAndGet());

        Incidencia reportData = buildIncident(null, "Alumbrado");
        ExecutorService executor = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(concurrentReports);
        for (int i = 0; i < concurrentReports; i++) {
            executor.submit(() -> {
                try {
                    start.await();
                    citizenReportService.attachReport(incident, citizen, reportData,
                            CitizenReportReviewStatus.PENDING, citizen);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        assertTrue(done.await(10, TimeUnit.SECONDS), "Los reportes concurrentes no terminaron a tiempo");
        executor.shutdown();
        executor.awaitTermination(5, TimeUnit.SECONDS);

        // El contador atomico de base de datos recibe todos los incrementos.
        assertEquals(concurrentReports, persistedCounter.get());
        assertEquals(concurrentReports, savedReports.size());
        assertEquals(concurrentReports, savedReports.stream()
                .map(report -> report.getPublicId().toString()).distinct().count());
        // Cada reporte queda vinculado a una unica incidencia (la misma y unica destino).
        assertTrue(savedReports.stream().allMatch(report -> report.getIncident() == incident));
    }

    @Test
    @DisplayName("Desvincular reportes en paralelo desde varios origenes hacia el mismo destino conserva todos los incrementos")
    void unlinkReport_concurrentFromMultipleOriginsToSameDestination_preservesAllIncrements() throws Exception {
        int concurrentUnlinks = 4;
        Usuario operator = buildUser(99L, "operator@urbanpulse.es", RolUsuario.OPERATOR);
        when(usuarioRepository.findByEmail(operator.getEmail())).thenReturn(Optional.of(operator));

        Incidencia destination = buildIncident(100L, "Alumbrado");
        UUID destPublicId = UUID.randomUUID();
        destination.setPublicId(destPublicId);
        destination.setStatus(EstadoIncidencia.OPEN);
        destination.setReportCount(1);
        when(incidenciaRepository.findByPublicId(destPublicId)).thenReturn(Optional.of(destination));

        AtomicInteger destinationCounter = new AtomicInteger(1);
        when(incidenciaRepository.incrementReportCount(destination.getId()))
                .thenAnswer(invocation -> destinationCounter.incrementAndGet());

        List<UUID> originIds = new ArrayList<>();
        List<UUID> reportIds = new ArrayList<>();
        List<CitizenReport> reports = new ArrayList<>();

        for (int i = 0; i < concurrentUnlinks; i++) {
            Incidencia origin = buildIncident(200L + i, "Alumbrado");
            UUID originPublicId = UUID.randomUUID();
            origin.setPublicId(originPublicId);
            origin.setStatus(EstadoIncidencia.OPEN);
            origin.setReportCount(2);

            CitizenReport report = CitizenReport.builder()
                    .id(300L + i)
                    .publicId(UUID.randomUUID())
                    .incident(origin)
                    .reporter(operator)
                    .title("Reporte " + i)
                    .description("Desc " + i)
                    .category("Alumbrado")
                    .latitude(36.7)
                    .longitude(-4.4)
                    .reviewStatus(CitizenReportReviewStatus.PENDING)
                    .build();

            originIds.add(originPublicId);
            reportIds.add(report.getPublicId());
            reports.add(report);

            when(incidenciaRepository.findByPublicIdForUpdate(originPublicId)).thenReturn(Optional.of(origin));
            when(citizenReportRepository.findByPublicId(report.getPublicId())).thenReturn(Optional.of(report));
            when(citizenReportRepository.countByIncidentId(origin.getId())).thenReturn(2L);
            when(incidenciaRepository.decrementReportCount(origin.getId())).thenReturn(1);
        }

        when(citizenReportRepository.save(any(CitizenReport.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ExecutorService executor = Executors.newFixedThreadPool(concurrentUnlinks);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(concurrentUnlinks);

        for (int i = 0; i < concurrentUnlinks; i++) {
            final int idx = i;
            executor.submit(() -> {
                try {
                    start.await();
                    citizenReportService.unlinkReport(originIds.get(idx), reportIds.get(idx),
                            destPublicId, operator.getEmail());
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }

        start.countDown();
        assertTrue(done.await(10, TimeUnit.SECONDS), "Las desvinculaciones concurrentes no terminaron a tiempo");
        executor.shutdown();
        executor.awaitTermination(5, TimeUnit.SECONDS);

        assertEquals(1 + concurrentUnlinks, destinationCounter.get());
        // La entidad destino en memoria no debe sobrescribirse con valores obsoletos tras el UPDATE JPQL.
        assertEquals(1, destination.getReportCount());
        assertTrue(reports.stream().allMatch(r -> r.getIncident() == destination));
    }
}
