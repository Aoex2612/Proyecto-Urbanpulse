package org.bulbaseros.service;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

import org.bulbaseros.dto.CreateIncidentRequest;
import org.bulbaseros.dto.ExternalObservationResponse;
import org.bulbaseros.dto.IncidentAssetResponse;
import org.bulbaseros.dto.IncidentFilterCriteria;
import org.bulbaseros.dto.IncidentResponse;
import org.bulbaseros.dto.IncidentStatusResponse;
import org.bulbaseros.dto.PageResponse;
import org.bulbaseros.dto.ReverseGeocodeResponse;
import org.bulbaseros.dto.StatusChangeResponse;
import org.bulbaseros.dto.UpdateIncidentStatusRequest;
import org.bulbaseros.dto.v2.IncidentMapResponseV2;
import org.bulbaseros.dto.v2.IncidentResponseV2;
import org.bulbaseros.entity.CambiosEstado;
import org.bulbaseros.entity.Departamento;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.entity.RolUsuario;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.exception.IncidentNotFoundException;
import org.bulbaseros.mappers.IncidentMapper;
import org.bulbaseros.mappers.IncidentMapMapperV2;
import org.bulbaseros.mappers.StatusChangeMapper;
import org.bulbaseros.repository.CambiosEstadoRepository;
import org.bulbaseros.repository.DepartamentoRepository;
import org.bulbaseros.repository.IncidenciaRepository;
import org.bulbaseros.entity.Tareas;
import org.bulbaseros.repository.TareasRepository;
import org.bulbaseros.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias con Mockito para la clase de servicio {@link IncidentService}.
 * <p>
 * Verifica el comportamiento de la logica transaccional de incidencias y auditoria:
 * filtrado cartografico de avisos activos, alta asignando metadatos por defecto,
 * actualizacion atomica de estados con persistencia inmutable en {@link CambiosEstado},
 * gestion de excepciones 404 e historial cronologico ordenado.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@ExtendWith(MockitoExtension.class)
class IncidentServiceTest {

    private ListAppender<ILoggingEvent> logbackAppender;

    /**
     * Mock del repositorio de datos para la entidad {@link Incidencia}.
     */
    @Mock
    private IncidenciaRepository incidenciaRepository;

    /**
     * Mock del repositorio de datos para la entidad {@link CambiosEstado}.
     */
    @Mock
    private CambiosEstadoRepository cambiosEstadoRepository;

    /**
     * Mock del repositorio de datos para la entidad {@link Usuario}.
     */
    @Mock
    private UserRepository userRepository;

    @Mock
    private TareasRepository tareasRepository;

    /**
     * Mock del mapeador ligero del mapa para verificar que no se resuelven relaciones derivadas.
     */
    @Mock
    private IncidentMapMapperV2 incidentMapMapperV2;

    @Mock
    private UrbanAssetService urbanAssetService;

    @Mock
    private ExternalContextService externalContextService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private DuplicateDetectionService duplicateDetectionService;

    /**
     * Mock del servicio de integracion con datos abiertos de Malaga.
     */
    @Mock
    private MalagaOpenDataService malagaOpenDataService;

    /**
     * Mock del repositorio de departamentos municipales para la resolucion de UUID en API v2.
     */
    @Mock
    private DepartamentoRepository departamentoRepository;

    /**
     * Instancia real del mapeador de incidencias.
     */
    @org.mockito.Spy
    private IncidentMapper incidentMapper = new IncidentMapper();

    /**
     * Instancia real del mapeador de cambios de estado.
     */
    @org.mockito.Spy
    private StatusChangeMapper statusChangeMapper = new StatusChangeMapper();

    /**
     * Instancia bajo prueba del servicio de logica de incidencias con mocks inyectados.
     */
    @InjectMocks
    private IncidentService incidentService;

    /**
     * Usuario de prueba con rol ciudadano para asignacion en altas de incidencias.
     */
    private Usuario testCitizen;

    /**
     * Usuario de prueba con rol operador para autorizacion de cambios de estado.
     */
    private Usuario testOperator;

    /**
     * Entidad de prueba de incidencia urbana base.
     */
    private Incidencia testIncident;

    /**
     * Inicializacion de fixtures y objetos de prueba antes de cada test.
     */
    @BeforeEach
    void setUp() {
        Logger logger = (Logger) LoggerFactory.getLogger(IncidentService.class);
        logbackAppender = new ListAppender<>();
        logbackAppender.start();
        logger.addAppender(logbackAppender);
        logger.setLevel(Level.DEBUG);

        testCitizen = new Usuario("ciudadano@urbanpulse.es", "hash123", "Juan Perez", RolUsuario.CITIZEN);
        testCitizen.setId(10L);

        testOperator = new Usuario("operador@urbanpulse.es", "hash456", "Maria Lopez", RolUsuario.OPERATOR);
        testOperator.setId(20L);

        testIncident = new Incidencia(
                "Farola rota",
                "Farola fundida en calle Larios",
                "Alumbrado",
                36.7213,
                -4.4214,
                testCitizen
        );
        testIncident.setId(1L);
        testIncident.setStatus(EstadoIncidencia.REPORTED);
        testIncident.setPriority(PrioridadIncidencia.MEDIUM);
        testIncident.setCreatedAt(OffsetDateTime.now());
        testIncident.setUpdatedAt(OffsetDateTime.now());

        org.mockito.Mockito.lenient().when(malagaOpenDataService.isWithinMalagaBounds(any(), any()))
                .thenAnswer(invocation -> {
                    Double lat = invocation.getArgument(0);
                    Double lon = invocation.getArgument(1);
                    if (lat == null || lon == null) {
                        return false;
                    }
                    return lat >= MalagaOpenDataService.MIN_LATITUDE && lat <= MalagaOpenDataService.MAX_LATITUDE
                            && lon >= MalagaOpenDataService.MIN_LONGITUDE && lon <= MalagaOpenDataService.MAX_LONGITUDE;
                });
    }

    @AfterEach
    void tearDown() {
                Logger logger = (Logger) LoggerFactory.getLogger(IncidentService.class);
                logger.detachAppender(logbackAppender);
                logbackAppender.stop();
    }

    /**
     * Verifica que getActiveIncidents invoque la consulta excluyendo CLOSED y REJECTED
     * y retorne los registros transformados a DTOs IncidentResponse.
     */
    @Test
    @DisplayName("Debería retornar lista de incidencias activas excluyendo CLOSED y REJECTED")
    void shouldReturnActiveIncidentsExcludingClosedAndRejected() {
        Incidencia incident2 = new Incidencia("Bache peligroso", "Bache en asfalto", "Vías Públicas", 36.7190, -4.4200, testCitizen);
        incident2.setId(2L);
        incident2.setStatus(EstadoIncidencia.IN_PROGRESS);

        when(incidenciaRepository.findByStatusNotIn(argThat(statuses ->
                statuses.contains(EstadoIncidencia.CLOSED) && statuses.contains(EstadoIncidencia.REJECTED) && statuses.size() == 2
        ))).thenReturn(List.of(testIncident, incident2));

        List<IncidentResponse> result = incidentService.getActiveIncidents();

        assertNotNull(result);
        assertEquals(2, result.size());
        assertEquals(1L, result.get(0).getId());
        assertEquals("Farola rota", result.get(0).getTitle());
        assertEquals(EstadoIncidencia.REPORTED, result.get(0).getStatus());
        assertEquals(2L, result.get(1).getId());
        assertEquals(EstadoIncidencia.IN_PROGRESS, result.get(1).getStatus());

        verify(incidenciaRepository).findByStatusNotIn(any());
    }

    @Test
    @DisplayName("getActiveIncidentsMapV2 debe usar el mapper ligero sin resolver asignaciones")
    void shouldReturnActiveIncidentsMapUsingLightMapper() {
        List<Incidencia> activeIncidents = List.of(testIncident);
        IncidentMapResponseV2 lightIncident = IncidentMapResponseV2.builder()
                .id("L1sO4F7a9b2e4c3d8e5f6a7b")
                .title("Farola rota")
                .category("AL")
                .latitude(36.7213)
                .longitude(-4.4214)
                .status("R")
                .priority("M")
                .createdAt("2026-11-26")
                .build();

        when(incidenciaRepository.findByStatusNotIn(argThat(statuses ->
                statuses.contains(EstadoIncidencia.CLOSED)
                        && statuses.contains(EstadoIncidencia.REJECTED)
                        && statuses.size() == 2
        ))).thenReturn(activeIncidents);
        when(incidentMapMapperV2.toDtoList(activeIncidents)).thenReturn(List.of(lightIncident));

        List<IncidentMapResponseV2> result = incidentService.getActiveIncidentsMapV2();

        assertEquals(List.of(lightIncident), result);
        verify(incidenciaRepository).findByStatusNotIn(any());
        verify(incidentMapMapperV2).toDtoList(activeIncidents);
        verifyNoInteractions(tareasRepository, urbanAssetService, externalContextService);
    }

    @Test
    @DisplayName("getActiveIncidentsMapV2 con filtros debe usar especificacion y DTO ligero sin PII")
    void shouldReturnFilteredActiveIncidentsMapUsingLightMapper() {
        List<Incidencia> matchedIncidents = List.of(testIncident);
        IncidentMapResponseV2 lightIncident = IncidentMapResponseV2.builder()
                .id("L1sO4F7a9b2e4c3d8e5f6a7b")
                .title("Farola filtrada")
                .category("AL")
                .latitude(36.7213)
                .longitude(-4.4214)
                .status("R")
                .priority("M")
                .createdAt("2026-11-26")
                .build();

        when(incidenciaRepository.findAll(any(Specification.class))).thenReturn(matchedIncidents);
        when(incidentMapMapperV2.toDtoList(matchedIncidents)).thenReturn(List.of(lightIncident));

        List<IncidentMapResponseV2> result = incidentService.getActiveIncidentsMapV2(
                "bache", null, null, null, null, "Centro", null, null, false, "operador@malaga.es");

        assertEquals(List.of(lightIncident), result);
        verify(incidenciaRepository).findAll(any(Specification.class));
        verify(incidentMapMapperV2).toDtoList(matchedIncidents);
        verifyNoInteractions(tareasRepository, urbanAssetService, externalContextService);
    }

    @Test
    @DisplayName("getActiveIncidentsV2 debe precargar asignaciones en una sola consulta por lote")
    void shouldLoadAssignmentsInSingleBatchForActiveIncidentsV2() {
        when(incidenciaRepository.findByStatusNotIn(any())).thenReturn(List.of(testIncident));
        when(tareasRepository.findActiveByIncidentIdsWithDetails(List.of(testIncident.getId())))
                .thenReturn(List.of());

        List<IncidentResponseV2> result = incidentService.getActiveIncidentsV2();

        assertEquals(1, result.size());
        verify(tareasRepository, times(1)).findActiveByIncidentIdsWithDetails(List.of(testIncident.getId()));
    }

    @Test
    @DisplayName("getActiveIncidentsV2 paginado debe cargar ciudadanos en una sola consulta por lote")
    void shouldLoadCitizensInSingleBatchForPagedIncidentsV2() {
        Usuario batchedCitizen = new Usuario("lote@urbanpulse.es", "hash", "Ciudadano del lote", RolUsuario.CITIZEN);
        batchedCitizen.setId(testCitizen.getId());
        Page<Incidencia> page = new PageImpl<>(
                List.of(testIncident), PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt", "id")), 1);
        when(incidenciaRepository.findByStatusNotIn(any(), any(Pageable.class))).thenReturn(page);
        when(userRepository.findAllById(any())).thenReturn(List.of(batchedCitizen));

        PageResponse<IncidentResponseV2> result = incidentService.getActiveIncidentsV2(0, 10);

        assertEquals("lote@urbanpulse.es", result.getContent().get(0).getCitizenEmail());
        assertEquals("Ciudadano del lote", result.getContent().get(0).getCitizenName());
        verify(userRepository, times(1)).findAllById(List.of(testCitizen.getId()));
    }

    @Test
    @DisplayName("getActiveIncidentsV2 paginado debe aplicar orden estable por createdAt y id")
    void shouldReturnActiveIncidentsPageWithStableSort() {
        Page<Incidencia> page = new PageImpl<>(
                List.of(testIncident), PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt", "id")), 1);
        when(incidenciaRepository.findByStatusNotIn(any(), any(Pageable.class))).thenReturn(page);
        when(tareasRepository.findActiveByIncidentIdsWithDetails(List.of(testIncident.getId())))
                .thenReturn(List.of());

        PageResponse<IncidentResponseV2> result = incidentService.getActiveIncidentsV2(0, 10);

        assertEquals(1, result.getContent().size());
        assertEquals(1L, result.getTotalElements());
        assertEquals(1, result.getTotalPages());
        assertEquals(0, result.getPage());
        assertEquals(10, result.getSize());

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(incidenciaRepository).findByStatusNotIn(any(), pageableCaptor.capture());
        Pageable captured = pageableCaptor.getValue();
        assertEquals(0, captured.getPageNumber());
        assertEquals(10, captured.getPageSize());
        assertEquals(Sort.Direction.DESC, captured.getSort().getOrderFor("createdAt").getDirection());
        assertEquals(Sort.Direction.DESC, captured.getSort().getOrderFor("id").getDirection());
    }

    @Test
    @DisplayName("getActiveIncidentsV2 paginado debe devolver pagina fuera de rango con metadatos coherentes")
    void shouldReturnEmptyContentForOutOfRangePage() {
        Page<Incidencia> page = new PageImpl<>(
                List.of(), PageRequest.of(2, 10, Sort.by(Sort.Direction.DESC, "createdAt", "id")), 25);
        when(incidenciaRepository.findByStatusNotIn(any(), any(Pageable.class))).thenReturn(page);

        PageResponse<IncidentResponseV2> result = incidentService.getActiveIncidentsV2(2, 10);

        assertTrue(result.getContent().isEmpty());
        assertEquals(25L, result.getTotalElements());
        assertEquals(3, result.getTotalPages());
        assertEquals(2, result.getPage());
    }

    @Test
    @DisplayName("getActiveIncidentsV2 paginado debe rechazar page negativa y size fuera de rango")
    void shouldRejectInvalidPaginationParameters() {
        ResponseStatusException negativePage = assertThrows(ResponseStatusException.class,
                () -> incidentService.getActiveIncidentsV2(-1, 10));
        assertEquals(HttpStatus.BAD_REQUEST, negativePage.getStatusCode());

        ResponseStatusException zeroSize = assertThrows(ResponseStatusException.class,
                () -> incidentService.getActiveIncidentsV2(0, 0));
        assertEquals(HttpStatus.BAD_REQUEST, zeroSize.getStatusCode());

        ResponseStatusException largeSize = assertThrows(ResponseStatusException.class,
                () -> incidentService.getActiveIncidentsV2(0, 101));
        assertEquals(HttpStatus.BAD_REQUEST, largeSize.getStatusCode());
    }

    @Test
    @DisplayName("searchIncidentsV2 debe precargar asignaciones en una sola consulta por lote")
    void shouldLoadAssignmentsInSingleBatchForSearchV2() {
        when(incidenciaRepository.findAll(any(Specification.class))).thenReturn(List.of(testIncident));
        when(tareasRepository.findActiveByIncidentIdsWithDetails(List.of(testIncident.getId())))
                .thenReturn(List.of());

        List<IncidentResponseV2> result = incidentService.searchIncidentsV2(
                null, null, null, null, null, null, null, null, false, null);

        assertEquals(1, result.size());
        verify(tareasRepository, times(1)).findActiveByIncidentIdsWithDetails(List.of(testIncident.getId()));
    }

    @Test
    @DisplayName("getActiveIncidents: para rol TECHNICIAN debe retornar únicamente incidencias asignadas activas (RF-25)")
    void shouldReturnOnlyAssignedIncidentsForTechnician() {
        Usuario technician = new Usuario("tech@urbanpulse.es", "hash", "Técnico Campo", RolUsuario.TECHNICIAN);
        technician.setId(33L);

        Incidencia inc1 = new Incidencia("Bache calzada", "Bache profundo", "Vías", 36.72, -4.42, testCitizen);
        inc1.setId(10L);
        inc1.setStatus(EstadoIncidencia.ASSIGNED);

        Tareas task1 = new Tareas();
        task1.setId(101L);
        task1.setIncident(inc1);
        task1.setIsActive(true);

        when(userRepository.findByEmail("tech@urbanpulse.es")).thenReturn(Optional.of(technician));
        when(tareasRepository.findByTechnicianIdAndIsActiveTrue(33L)).thenReturn(List.of(task1));
        when(incidenciaRepository.findAllById(any())).thenReturn(List.of(inc1));

        List<IncidentResponse> result = incidentService.getActiveIncidents("tech@urbanpulse.es");

        assertNotNull(result);
        assertEquals(1, result.size());
        assertEquals(10L, result.get(0).getId());
        verify(incidenciaRepository, never()).findByStatusNotIn(any());
    }

    @Test
    @DisplayName("getActiveIncidents: para rol TECHNICIAN sin asignaciones activas debe retornar lista vacía (RF-25)")
    void shouldReturnEmptyListWhenTechnicianHasNoActiveAssignments() {
        Usuario technician = new Usuario("tech@urbanpulse.es", "hash", "Técnico Campo", RolUsuario.TECHNICIAN);
        technician.setId(33L);

        when(userRepository.findByEmail("tech@urbanpulse.es")).thenReturn(Optional.of(technician));
        when(tareasRepository.findByTechnicianIdAndIsActiveTrue(33L)).thenReturn(List.of());

        List<IncidentResponse> result = incidentService.getActiveIncidents("tech@urbanpulse.es");

        assertNotNull(result);
        assertTrue(result.isEmpty());
        verify(incidenciaRepository, never()).findAllById(any());
        verify(incidenciaRepository, never()).findByStatusNotIn(any());
    }

    @Test
    @DisplayName("getActiveIncidents: para rol OPERATOR o ADMIN debe retornar todas las incidencias activas")
    void shouldReturnAllActiveIncidentsWhenUserIsOperatorOrAdmin() {
        Usuario operator = new Usuario("operador@urbanpulse.es", "hash", "Operador", RolUsuario.OPERATOR);
        operator.setId(22L);

        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(operator));
        when(incidenciaRepository.findByStatusNotIn(any())).thenReturn(List.of(testIncident));

        List<IncidentResponse> result = incidentService.getActiveIncidents("operador@urbanpulse.es");

        assertNotNull(result);
        assertEquals(1, result.size());
        verify(tareasRepository, never()).findByTechnicianIdAndIsActiveTrue(any());
        verify(incidenciaRepository).findByStatusNotIn(any());
    }

    /**
     * Verifica que getIncidentById retorne el DTO IncidentResponse cuando la incidencia existe.
     */
    @Test
    @DisplayName("Debería retornar IncidentResponse cuando la incidencia existe por id")
    void shouldGetIncidentByIdSuccessfully() {
        when(incidenciaRepository.findById(1L)).thenReturn(Optional.of(testIncident));

        IncidentResponse response = incidentService.getIncidentById(1L);

        assertNotNull(response);
        assertEquals(1L, response.getId());
        assertEquals("Farola rota", response.getTitle());
        assertEquals("Alumbrado", response.getCategory());
        assertEquals(10L, response.getCitizenId());
        assertEquals("Juan Perez", response.getCitizenName());
        verify(incidenciaRepository).findById(1L);
    }

    /**
     * Verifica que getIncidentById lance IncidentNotFoundException cuando la incidencia no existe.
     */
    @Test
    @DisplayName("Debería lanzar IncidentNotFoundException cuando la incidencia no existe por id")
    void shouldThrowIncidentNotFoundExceptionWhenIncidentDoesNotExistOnGetById() {
        when(incidenciaRepository.findById(99L)).thenReturn(Optional.empty());

        IncidentNotFoundException ex = assertThrows(
                IncidentNotFoundException.class,
                () -> incidentService.getIncidentById(99L)
        );

        assertEquals("Incidencia no encontrada con id: 99", ex.getMessage());
        verify(incidenciaRepository).findById(99L);
    }

    /**
     * Verifica que getIncidentById lance IllegalArgumentException si el id es nulo.
     */
    @Test
    @DisplayName("Debería lanzar IllegalArgumentException cuando el id es nulo en getIncidentById")
    void shouldThrowIllegalArgumentExceptionWhenIdIsNullOnGetById() {
        assertThrows(IllegalArgumentException.class, () -> incidentService.getIncidentById(null));
        verify(incidenciaRepository, never()).findById(any());
    }

    /**
     * Verifica la creacion exitosa de una incidencia asignando el usuario autenticado,
     * estado REPORTED, prioridad MEDIUM y marcas temporales actuales.
     */
    @Test
    @DisplayName("Debería crear incidencia asignando usuario autenticado, estado REPORTED y prioridad MEDIUM")
    void shouldCreateIncidentSuccessfully() {
        CreateIncidentRequest request = new CreateIncidentRequest(
                "Contenedor desbordado",
                "Basura acumulada en la acera",
                "Limpieza",
                36.7200,
                -4.4250
        );
        request.setDistrict("Centro");
        request.setNeighborhood("La Merced");

        when(userRepository.findByEmail("ciudadano@urbanpulse.es")).thenReturn(Optional.of(testCitizen));

        Incidencia savedMock = new Incidencia(
                request.getTitle(),
                request.getDescription(),
                request.getCategory(),
                request.getLatitude(),
                request.getLongitude(),
                testCitizen
        );
        savedMock.setId(100L);
        savedMock.setDistrict("Centro");
        savedMock.setNeighborhood("La Merced");
        savedMock.setStatus(EstadoIncidencia.REPORTED);
        savedMock.setPriority(PrioridadIncidencia.MEDIUM);
        savedMock.setCreatedAt(OffsetDateTime.now());
        savedMock.setUpdatedAt(OffsetDateTime.now());

        ArgumentCaptor<Incidencia> captor = ArgumentCaptor.forClass(Incidencia.class);
        when(incidenciaRepository.save(captor.capture())).thenReturn(savedMock);

        IncidentResponse response = incidentService.createIncident(request, "ciudadano@urbanpulse.es");

        assertNotNull(response);
        assertEquals(100L, response.getId());
        assertEquals("Contenedor desbordado", response.getTitle());
        assertEquals("Limpieza", response.getCategory());
        assertEquals(EstadoIncidencia.REPORTED, response.getStatus());
        assertEquals(PrioridadIncidencia.MEDIUM, response.getPriority());
        assertEquals(10L, response.getCitizenId());
        assertTrue(logbackAppender.list.stream()
                .anyMatch(event -> event.getLevel() == Level.INFO
                        && event.getFormattedMessage().contains("Incidencia creada con ID 100")));

        Incidencia captured = captor.getValue();
        assertEquals("Contenedor desbordado", captured.getTitle());
        assertEquals(EstadoIncidencia.REPORTED, captured.getStatus());
        assertEquals(PrioridadIncidencia.MEDIUM, captured.getPriority());
        assertEquals(testCitizen, captured.getCitizen());
        assertNotNull(captured.getCreatedAt());
        assertNotNull(captured.getUpdatedAt());

        verify(userRepository).findByEmail("ciudadano@urbanpulse.es");
        verify(incidenciaRepository).save(any(Incidencia.class));
    }

    /**
     * Verifica que createIncident lance ResponseStatusException 404 si el usuario autenticado no existe en la base de datos.
     */
    @Test
    @DisplayName("Debería lanzar ResponseStatusException 404 si el usuario creador no existe")
    void shouldThrowResponseStatusExceptionWhenUserNotFoundOnCreate() {
        CreateIncidentRequest request = new CreateIncidentRequest("Aviso", "Desc", "Alumbrado", 36.7, -4.4);
        when(userRepository.findByEmail("noexiste@urbanpulse.es")).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> incidentService.createIncident(request, "noexiste@urbanpulse.es")
        );

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(incidenciaRepository, never()).save(any());
    }

    /**
     * Verifica que createIncident lance IllegalArgumentException ante argumentos nulos o invalidos.
     */
    @Test
    @DisplayName("Debería lanzar IllegalArgumentException en createIncident con solicitud o email nulo")
    void shouldThrowIllegalArgumentExceptionOnCreateIncidentWithInvalidArgs() {
        CreateIncidentRequest validRequest = new CreateIncidentRequest("Aviso", "Desc", "Alumbrado", 36.7, -4.4);

        assertThrows(IllegalArgumentException.class, () -> incidentService.createIncident(null, "user@test.es"));
        assertThrows(IllegalArgumentException.class, () -> incidentService.createIncident(validRequest, null));
        assertThrows(IllegalArgumentException.class, () -> incidentService.createIncident(validRequest, "   "));
    }

    /**
     * Verifica que updateIncidentStatus actualice el estado de la incidencia y genere
     * atomicamente un registro de auditoria inmutable en CambiosEstado con los datos de transicion.
     */
    @Test
    @DisplayName("Debería actualizar estado de incidencia y registrar transición atómica en CambiosEstado")
    void shouldUpdateIncidentStatusAndCreateAuditChangeAtomically() {
        UpdateIncidentStatusRequest request = new UpdateIncidentStatusRequest(
                EstadoIncidencia.VALIDATED,
                "Incidencia comprobada y validada para derivación"
        );

        when(incidenciaRepository.findById(1L)).thenReturn(Optional.of(testIncident));
        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(testOperator));
        when(incidenciaRepository.save(any(Incidencia.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ArgumentCaptor<CambiosEstado> cambioCaptor = ArgumentCaptor.forClass(CambiosEstado.class);
        when(cambiosEstadoRepository.save(cambioCaptor.capture())).thenAnswer(invocation -> invocation.getArgument(0));

        IncidentStatusResponse response = incidentService.updateIncidentStatus(1L, request, "operador@urbanpulse.es");

        assertNotNull(response);
        assertEquals(1L, response.getId());
        assertEquals(EstadoIncidencia.VALIDATED, response.getStatus());
        assertEquals("Estado de la incidencia actualizado exitosamente", response.getMessage());
        assertTrue(logbackAppender.list.stream()
                .anyMatch(event -> event.getLevel() == Level.INFO
                        && event.getFormattedMessage().contains("Incidencia 1 cambia de estado de REPORTED a VALIDATED")));

        CambiosEstado capturedCambio = cambioCaptor.getValue();
        assertNotNull(capturedCambio);
        assertEquals(testIncident, capturedCambio.getIncident());
        assertEquals("REPORTED", capturedCambio.getFromStatus());
        assertEquals("VALIDATED", capturedCambio.getToStatus());
        assertEquals("Incidencia comprobada y validada para derivación", capturedCambio.getReason());
        assertEquals(testOperator, capturedCambio.getChangedByUser());
        assertNotNull(capturedCambio.getCreatedAt());

        verify(incidenciaRepository).findById(1L);
        verify(userRepository).findByEmail("operador@urbanpulse.es");
        verify(incidenciaRepository).save(any(Incidencia.class));
        verify(cambiosEstadoRepository).save(any(CambiosEstado.class));
    }

    /**
     * Verifica que un fallo recuperable de enriquecimiento se registre con WARN antes
     * de devolver el fallback vacío asociado a la incidencia.
     */
    @Test
    @DisplayName("Debería registrar WARN con ID antes del fallback de activos urbanos")
    void shouldLogWarnBeforeUrbanAssetsFallback() {
        CreateIncidentRequest request = new CreateIncidentRequest(
                "Contenedor desbordado",
                "Basura acumulada en la acera",
                "Limpieza",
                36.7200,
                -4.4250
        );
        request.setDistrict("Centro");
        request.setNeighborhood("La Merced");

        when(userRepository.findByEmail("ciudadano@urbanpulse.es")).thenReturn(Optional.of(testCitizen));
        when(incidenciaRepository.save(any(Incidencia.class))).thenReturn(testIncident);
        org.mockito.Mockito.doThrow(new IllegalStateException("servicio no disponible"))
                .when(urbanAssetService).associateNearbyAssets(testIncident);

        IncidentResponse response = incidentService.createIncident(request, "ciudadano@urbanpulse.es");

        assertNotNull(response);
        assertTrue(response.getUrbanAssets().isEmpty());
        assertTrue(logbackAppender.list.stream()
                .anyMatch(event -> event.getLevel() == Level.WARN
                        && event.getFormattedMessage().contains("incidencia 1")
                        && event.getFormattedMessage().contains("Fallo al asociar activos urbanos")));
        verify(urbanAssetService).associateNearbyAssets(testIncident);
    }

    /**
     * Verifica que updateIncidentStatus lance ResponseStatusException (400 Bad Request)
     * cuando se intente una transición prohibida por la máquina de estados.
     */
    @Test
    @DisplayName("Debería lanzar ResponseStatusException 400 cuando la transición no esté permitida")
    void shouldThrowBadRequestWhenTransitionIsNotAllowedInLifecycle() {
        UpdateIncidentStatusRequest request = new UpdateIncidentStatusRequest(
                EstadoIncidencia.RESOLVED,
                "Intento de salto directo ilegal de REPORTED a RESOLVED"
        );

        when(incidenciaRepository.findById(1L)).thenReturn(Optional.of(testIncident));
        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(testOperator));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> incidentService.updateIncidentStatus(1L, request, "operador@urbanpulse.es")
        );

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason().contains("Transición de estado no permitida"));
        verify(incidenciaRepository, never()).save(any());
        verify(cambiosEstadoRepository, never()).save(any());
    }

    /**
     * Verifica que updateIncidentStatus lance IncidentNotFoundException (404) si la incidencia no existe.
     */
    @Test
    @DisplayName("Debería lanzar IncidentNotFoundException cuando la incidencia no existe al actualizar estado")
    void shouldThrowIncidentNotFoundExceptionWhenIncidentDoesNotExistOnUpdateStatus() {
        UpdateIncidentStatusRequest request = new UpdateIncidentStatusRequest(EstadoIncidencia.IN_PROGRESS, "Motivo");
        when(incidenciaRepository.findById(999L)).thenReturn(Optional.empty());

        IncidentNotFoundException ex = assertThrows(
                IncidentNotFoundException.class,
                () -> incidentService.updateIncidentStatus(999L, request, "operador@urbanpulse.es")
        );

        assertEquals("Incidencia no encontrada con id: 999", ex.getMessage());
        verify(cambiosEstadoRepository, never()).save(any());
        verify(incidenciaRepository, never()).save(any());
    }

    /**
     * Verifica que updateIncidentStatus lance ResponseStatusException si el usuario actor no existe.
     */
    @Test
    @DisplayName("Debería lanzar ResponseStatusException 404 cuando el usuario actor no existe al actualizar estado")
    void shouldThrowResponseStatusExceptionWhenActorUserDoesNotExistOnUpdateStatus() {
        UpdateIncidentStatusRequest request = new UpdateIncidentStatusRequest(EstadoIncidencia.IN_PROGRESS, "Motivo");
        when(incidenciaRepository.findById(1L)).thenReturn(Optional.of(testIncident));
        when(userRepository.findByEmail("desconocido@urbanpulse.es")).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> incidentService.updateIncidentStatus(1L, request, "desconocido@urbanpulse.es")
        );

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(cambiosEstadoRepository, never()).save(any());
    }

    /**
     * Verifica que updateIncidentStatus lance IllegalArgumentException ante parametros nulos o invalidos.
     */
    @Test
    @DisplayName("Debería lanzar IllegalArgumentException ante argumentos inválidos en updateIncidentStatus")
    void shouldThrowIllegalArgumentExceptionOnUpdateStatusWithInvalidArgs() {
        UpdateIncidentStatusRequest validReq = new UpdateIncidentStatusRequest(EstadoIncidencia.RESOLVED);
        UpdateIncidentStatusRequest nullStatusReq = new UpdateIncidentStatusRequest();

        assertThrows(IllegalArgumentException.class, () -> incidentService.updateIncidentStatus(null, validReq, "user@test.es"));
        assertThrows(IllegalArgumentException.class, () -> incidentService.updateIncidentStatus(1L, null, "user@test.es"));
        assertThrows(IllegalArgumentException.class, () -> incidentService.updateIncidentStatus(1L, nullStatusReq, "user@test.es"));
        assertThrows(IllegalArgumentException.class, () -> incidentService.updateIncidentStatus(1L, validReq, null));
        assertThrows(IllegalArgumentException.class, () -> incidentService.updateIncidentStatus(1L, validReq, "   "));
    }

    /**
     * Verifica que getIncidentHistory devuelva la lista de transiciones cronologicas ordenadas.
     */
    @Test
    @DisplayName("Debería devolver la lista cronológica de transiciones de estado para una incidencia existente")
    void shouldReturnIncidentHistoryChronologically() {
        when(incidenciaRepository.existsById(1L)).thenReturn(true);

        CambiosEstado cambio1 = new CambiosEstado(testIncident, "REPORTED", "IN_PROGRESS", testOperator, "Inicio de trabajos");
        cambio1.setId(101L);
        cambio1.setCreatedAt(OffsetDateTime.parse("2026-10-25T10:00:00Z"));

        CambiosEstado cambio2 = new CambiosEstado(testIncident, "IN_PROGRESS", "RESOLVED", testOperator, "Reparacion finalizada");
        cambio2.setId(102L);
        cambio2.setCreatedAt(OffsetDateTime.parse("2026-10-25T11:30:00Z"));

        when(cambiosEstadoRepository.findByIncidentIdOrderByCreatedAtAsc(1L)).thenReturn(List.of(cambio1, cambio2));

        List<StatusChangeResponse> history = incidentService.getIncidentHistory(1L);

        assertNotNull(history);
        assertEquals(2, history.size());

        assertEquals(101L, history.get(0).getId());
        assertEquals(1L, history.get(0).getIncidentId());
        assertEquals("REPORTED", history.get(0).getFromStatus());
        assertEquals("IN_PROGRESS", history.get(0).getToStatus());
        assertEquals(20L, history.get(0).getChangedByUserId());
        assertEquals("Maria Lopez", history.get(0).getChangedByUserName());
        assertEquals("operador@urbanpulse.es", history.get(0).getChangedByUserEmail());
        assertEquals("Inicio de trabajos", history.get(0).getReason());

        assertEquals(102L, history.get(1).getId());
        assertEquals("IN_PROGRESS", history.get(1).getFromStatus());
        assertEquals("RESOLVED", history.get(1).getToStatus());
        assertEquals("Reparacion finalizada", history.get(1).getReason());

        verify(incidenciaRepository).existsById(1L);
        verify(cambiosEstadoRepository).findByIncidentIdOrderByCreatedAtAsc(1L);
    }

    /**
     * Verifica que getIncidentHistory lance IncidentNotFoundException (404) si la incidencia no existe.
     */
    @Test
    @DisplayName("Debería lanzar IncidentNotFoundException cuando la incidencia no existe al solicitar historial")
    void shouldThrowIncidentNotFoundExceptionWhenIncidentDoesNotExistOnGetHistory() {
        when(incidenciaRepository.existsById(999L)).thenReturn(false);

        IncidentNotFoundException ex = assertThrows(
                IncidentNotFoundException.class,
                () -> incidentService.getIncidentHistory(999L)
        );

        assertEquals("Incidencia no encontrada con id: 999", ex.getMessage());
        verify(incidenciaRepository).existsById(999L);
        verify(cambiosEstadoRepository, never()).findByIncidentIdOrderByCreatedAtAsc(any());
    }

    /**
     * Verifica que getIncidentHistory lance IllegalArgumentException si el identificador es nulo.
     */
    @Test
    @DisplayName("Debería lanzar IllegalArgumentException cuando el id es nulo en getIncidentHistory")
    void shouldThrowIllegalArgumentExceptionWhenIdIsNullOnGetHistory() {
        assertThrows(IllegalArgumentException.class, () -> incidentService.getIncidentHistory(null));
        verify(incidenciaRepository, never()).existsById(any());
        verify(cambiosEstadoRepository, never()).findByIncidentIdOrderByCreatedAtAsc(any());
    }

    /**
     * Verifica que createIncident autocompleta direccion, barrio y distrito consultando
     * MalagaOpenDataService cuando no se suministran en la peticion de creacion.
     */
    @Test
    @DisplayName("Debería crear incidencia autocompletando dirección, barrio y distrito desde MalagaOpenDataService")
    void shouldCreateIncidentAutocompletingTerritorialDataFromOpenDataService() {
        CreateIncidentRequest request = new CreateIncidentRequest(
                "Semáforo averiado",
                "Semáforo parpadea en ámbar continuamente",
                "Tráfico",
                36.7213,
                -4.4214
        );

        when(userRepository.findByEmail("ciudadano@urbanpulse.es")).thenReturn(Optional.of(testCitizen));
        when(malagaOpenDataService.resolveLocation(36.7213, -4.4214))
                .thenReturn(new ReverseGeocodeResponse("Calle Marqués de Larios, 4", "Centro", "Centro Histórico"));

        ArgumentCaptor<Incidencia> captor = ArgumentCaptor.forClass(Incidencia.class);
        when(incidenciaRepository.save(captor.capture())).thenAnswer(inv -> {
            Incidencia inc = inv.getArgument(0);
            inc.setId(101L);
            return inc;
        });

        IncidentResponse response = incidentService.createIncident(request, "ciudadano@urbanpulse.es");

        assertNotNull(response);
        assertEquals(101L, response.getId());
        assertEquals("Calle Marqués de Larios, 4", response.getAddress());
        assertEquals("Centro", response.getDistrict());
        assertEquals("Centro Histórico", response.getNeighborhood());
        assertEquals(EstadoIncidencia.REPORTED, response.getStatus());
        assertEquals(PrioridadIncidencia.MEDIUM, response.getPriority());

        Incidencia captured = captor.getValue();
        assertEquals("Calle Marqués de Larios, 4", captured.getAddress());
        assertEquals("Centro", captured.getDistrict());
        assertEquals("Centro Histórico", captured.getNeighborhood());
        assertEquals(EstadoIncidencia.REPORTED, captured.getStatus());
        assertEquals(PrioridadIncidencia.MEDIUM, captured.getPriority());
        assertEquals(testCitizen, captured.getCitizen());

        verify(malagaOpenDataService).resolveLocation(36.7213, -4.4214);
        verify(incidenciaRepository).save(any(Incidencia.class));
    }

    /**
     * Verifica que createIncident aplique degradacion controlada manteniendo nulos los datos
     * territoriales cuando MalagaOpenDataService retorna campos nulos.
     */
    @Test
    @DisplayName("Debería crear incidencia exitosamente ante degradación controlada de MalagaOpenDataService")
    void shouldCreateIncidentSuccessfullyWithControlledDegradationWhenOpenDataReturnsNullFields() {
        CreateIncidentRequest request = new CreateIncidentRequest(
                "Papelera rota",
                "Papelera arrancada en acera",
                "Limpieza",
                36.7213,
                -4.4214
        );

        when(userRepository.findByEmail("ciudadano@urbanpulse.es")).thenReturn(Optional.of(testCitizen));
        when(malagaOpenDataService.resolveLocation(36.7213, -4.4214))
                .thenReturn(new ReverseGeocodeResponse(null, null, null));

        ArgumentCaptor<Incidencia> captor = ArgumentCaptor.forClass(Incidencia.class);
        when(incidenciaRepository.save(captor.capture())).thenAnswer(inv -> {
            Incidencia inc = inv.getArgument(0);
            inc.setId(102L);
            return inc;
        });

        IncidentResponse response = incidentService.createIncident(request, "ciudadano@urbanpulse.es");

        assertNotNull(response);
        assertEquals(102L, response.getId());
        assertNull(response.getAddress());
        assertNull(response.getDistrict());
        assertNull(response.getNeighborhood());
        assertEquals(EstadoIncidencia.REPORTED, response.getStatus());
        assertEquals(PrioridadIncidencia.MEDIUM, response.getPriority());

        Incidencia captured = captor.getValue();
        assertNull(captured.getAddress());
        assertNull(captured.getDistrict());
        assertNull(captured.getNeighborhood());

        verify(malagaOpenDataService).resolveLocation(36.7213, -4.4214);
        verify(incidenciaRepository).save(any(Incidencia.class));
    }

    /**
     * Verifica que createIncident rechace peticiones con HTTP 400 Bad Request si las coordenadas
     * aportadas se situan fuera de los limites del termino municipal de Malaga.
     */
    @Test
    @DisplayName("Debería rechazar createIncident con 400 Bad Request si las coordenadas están fuera de Málaga")
    void shouldRejectCreateIncidentWhenCoordinatesAreOutsideMalagaBounds() {
        // Coordenadas en Madrid (fuera del termino municipal de Malaga)
        CreateIncidentRequest request = new CreateIncidentRequest(
                "Bache en carretera",
                "Bache pronunciado",
                "Vías Públicas",
                40.4168,
                -3.7038
        );

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> incidentService.createIncident(request, "ciudadano@urbanpulse.es")
        );

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason().contains("fuera del término municipal de Málaga"));
        verify(userRepository, never()).findByEmail(any());
        verify(incidenciaRepository, never()).save(any());
    }

    /**
     * Verifica que createIncident rechace peticiones con HTTP 400 Bad Request si alguna coordenada es nula.
     */
    @Test
    @DisplayName("Debería rechazar createIncident con 400 Bad Request si alguna coordenada es nula")
    void shouldRejectCreateIncidentWhenCoordinatesAreNull() {
        CreateIncidentRequest requestWithNullLat = new CreateIncidentRequest(
                "Aviso", "Desc", "Alumbrado", null, -4.4214
        );
        CreateIncidentRequest requestWithNullLon = new CreateIncidentRequest(
                "Aviso", "Desc", "Alumbrado", 36.7213, null
        );

        ResponseStatusException ex1 = assertThrows(
                ResponseStatusException.class,
                () -> incidentService.createIncident(requestWithNullLat, "ciudadano@urbanpulse.es")
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex1.getStatusCode());

        ResponseStatusException ex2 = assertThrows(
                ResponseStatusException.class,
                () -> incidentService.createIncident(requestWithNullLon, "ciudadano@urbanpulse.es")
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex2.getStatusCode());

        verify(incidenciaRepository, never()).save(any());
    }

    /**
     * Verifica que getMyIncidents sin filtro de estado consulte findByCitizenId aplicando
     * por defecto ordenacion descendente por createdAt y retorne el PageResponse correspondiente.
     */
    @Test
    @DisplayName("Debería retornar lista paginada de mis incidencias sin filtro de estado con ordenación createdAt DESC")
    void shouldGetMyIncidentsWithoutStatusFilter() {
        when(userRepository.findByEmail("ciudadano@urbanpulse.es")).thenReturn(Optional.of(testCitizen));

        Pageable requestPageable = PageRequest.of(0, 10);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);

        Page<Incidencia> pageMock = new PageImpl<>(List.of(testIncident), PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt")), 1);
        when(incidenciaRepository.findByCitizenId(eq(10L), pageableCaptor.capture())).thenReturn(pageMock);

        PageResponse<IncidentResponse> response = incidentService.getMyIncidents("ciudadano@urbanpulse.es", null, requestPageable);

        assertNotNull(response);
        assertEquals(1, response.getContent().size());
        assertEquals(1L, response.getTotalElements());
        assertEquals(1, response.getTotalPages());
        assertEquals(0, response.getPage());
        assertEquals(10, response.getSize());
        assertEquals(testIncident.getId(), response.getContent().get(0).getId());

        Pageable capturedPageable = pageableCaptor.getValue();
        Sort.Order order = capturedPageable.getSort().getOrderFor("createdAt");
        assertNotNull(order);
        assertEquals(Sort.Direction.DESC, order.getDirection());

        verify(incidenciaRepository).findByCitizenId(eq(10L), any(Pageable.class));
        verify(incidenciaRepository, never()).findByCitizenIdAndStatus(any(), any(), any());
    }

    /**
     * Verifica que getMyIncidents con filtro de estado consulte findByCitizenIdAndStatus
     * retornando unicamente las incidencias que coincidan con dicho estado.
     */
    @Test
    @DisplayName("Debería retornar lista paginada de mis incidencias filtrando por estado específico")
    void shouldGetMyIncidentsWithStatusFilter() {
        when(userRepository.findByEmail("ciudadano@urbanpulse.es")).thenReturn(Optional.of(testCitizen));

        Pageable requestPageable = PageRequest.of(0, 5, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Incidencia> pageMock = new PageImpl<>(List.of(testIncident), requestPageable, 1);

        when(incidenciaRepository.findByCitizenIdAndStatus(eq(10L), eq(EstadoIncidencia.REPORTED), any(Pageable.class)))
                .thenReturn(pageMock);

        PageResponse<IncidentResponse> response = incidentService.getMyIncidents(
                "ciudadano@urbanpulse.es",
                EstadoIncidencia.REPORTED,
                requestPageable
        );

        assertNotNull(response);
        assertEquals(1, response.getContent().size());
        assertEquals(EstadoIncidencia.REPORTED, response.getContent().get(0).getStatus());

        verify(incidenciaRepository).findByCitizenIdAndStatus(eq(10L), eq(EstadoIncidencia.REPORTED), any(Pageable.class));
        verify(incidenciaRepository, never()).findByCitizenId(any(), any());
    }

    /**
     * Verifica que getMyIncidents lance ResponseStatusException 404 cuando el correo electronico
     * suministrado no corresponde a ningun usuario en el repositorio.
     */
    @Test
    @DisplayName("Debería lanzar ResponseStatusException 404 en getMyIncidents cuando el usuario no existe")
    void shouldThrowNotFoundWhenUserDoesNotExistInGetMyIncidents() {
        when(userRepository.findByEmail("inexistente@urbanpulse.es")).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> incidentService.getMyIncidents("inexistente@urbanpulse.es", null, PageRequest.of(0, 10))
        );

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        assertEquals("Usuario no encontrado", ex.getReason());
        verify(incidenciaRepository, never()).findByCitizenId(any(), any());
        verify(incidenciaRepository, never()).findByCitizenIdAndStatus(any(), any(), any());
    }

    /**
     * Verifica que getMyIncidents lance IllegalArgumentException cuando el correo del usuario es nulo o vacio.
     */
    @Test
    @DisplayName("Debería lanzar IllegalArgumentException en getMyIncidents con email nulo o vacío")
    void shouldThrowIllegalArgumentExceptionWhenUserEmailIsBlankInGetMyIncidents() {
        assertThrows(IllegalArgumentException.class,
                () -> incidentService.getMyIncidents(null, null, PageRequest.of(0, 10)));
        assertThrows(IllegalArgumentException.class,
                () -> incidentService.getMyIncidents("   ", null, PageRequest.of(0, 10)));
        verify(userRepository, never()).findByEmail(any());
    }

    /**
     * Verifica que getMyIncidents aplique paginacion y ordenacion por defecto (createdAt DESC) si pageable es nulo.
     */
    @Test
    @DisplayName("Debería aplicar paginación por defecto si pageable es nulo en getMyIncidents")
    void shouldApplyDefaultPaginationWhenPageableIsNullInGetMyIncidents() {
        when(userRepository.findByEmail("ciudadano@urbanpulse.es")).thenReturn(Optional.of(testCitizen));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        Page<Incidencia> pageMock = new PageImpl<>(List.of(testIncident));
        when(incidenciaRepository.findByCitizenId(eq(10L), captor.capture())).thenReturn(pageMock);

        PageResponse<IncidentResponse> response = incidentService.getMyIncidents("ciudadano@urbanpulse.es", null, null);

        assertNotNull(response);
        Pageable effective = captor.getValue();
        assertEquals(0, effective.getPageNumber());
        assertEquals(10, effective.getPageSize());
        Sort.Order order = effective.getSort().getOrderFor("createdAt");
        assertNotNull(order);
        assertEquals(Sort.Direction.DESC, order.getDirection());
    }

    /**
     * Verifica que reverseGeocode delegue en MalagaOpenDataService y retorne el DTO territorial
     * cuando las coordenadas se encuentran dentro del termino municipal de Malaga.
     */
    @Test
    @DisplayName("Debería resolver geocodificación inversa exitosamente para coordenadas válidas en Málaga")
    void shouldReverseGeocodeSuccessfullyForValidCoordinates() {
        Double lat = 36.7213;
        Double lon = -4.4214;
        ReverseGeocodeResponse mockResponse = new ReverseGeocodeResponse("Calle Marqués de Larios, 4", "Centro", "Centro Histórico");

        when(malagaOpenDataService.resolveLocation(lat, lon)).thenReturn(mockResponse);

        ReverseGeocodeResponse response = incidentService.reverseGeocode(lat, lon);

        assertNotNull(response);
        assertEquals("Calle Marqués de Larios, 4", response.getAddress());
        assertEquals("Centro", response.getDistrict());
        assertEquals("Centro Histórico", response.getNeighborhood());
        verify(malagaOpenDataService).resolveLocation(lat, lon);
    }

    /**
     * Verifica que reverseGeocode rechace con HTTP 400 Bad Request cuando las coordenadas
     * se encuentran fuera del termino municipal de Malaga.
     */
    @Test
    @DisplayName("Debería rechazar reverseGeocode con 400 Bad Request si las coordenadas están fuera de Málaga")
    void shouldRejectReverseGeocodeWhenCoordinatesAreOutsideMalagaBounds() {
        Double lat = 40.4168;
        Double lon = -3.7038;

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> incidentService.reverseGeocode(lat, lon)
        );

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals("Las coordenadas están fuera de Málaga", ex.getReason());
        verify(malagaOpenDataService, never()).resolveLocation(any(), any());
    }

    /**
     * Verifica que reverseGeocode rechace con HTTP 400 Bad Request si alguna coordenada es nula.
     */
    @Test
    @DisplayName("Debería rechazar reverseGeocode con 400 Bad Request si alguna coordenada es nula")
    void shouldRejectReverseGeocodeWhenCoordinatesAreNull() {
        ResponseStatusException ex1 = assertThrows(
                ResponseStatusException.class,
                () -> incidentService.reverseGeocode(null, -4.4214)
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex1.getStatusCode());

        ResponseStatusException ex2 = assertThrows(
                ResponseStatusException.class,
                () -> incidentService.reverseGeocode(36.7213, null)
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex2.getStatusCode());

        verify(malagaOpenDataService, never()).resolveLocation(any(), any());
    }

    // =========================================================================================
    // Pruebas de integración de Activos Urbanos y Contexto Externo (RF-1, RF-5, RF-8, RF-10, RF-15)
    // =========================================================================================

    @Test
    @DisplayName("Debería crear incidencia y enriquecer con activos cercanos y contexto exitosamente")
    void shouldCreateIncidentWithAssetsAndContextSuccessfully() {
        CreateIncidentRequest req = new CreateIncidentRequest(
                "Farola fundida en Larios",
                "Farola no enciende de noche",
                "ALUMBRADO",
                36.7213,
                -4.4214,
                5.0,
                "Calle Marqués de Larios, 1",
                "Centro",
                "Centro Histórico"
        );

        when(userRepository.findByEmail("ciudadano@urbanpulse.es")).thenReturn(Optional.of(testCitizen));
        when(incidenciaRepository.save(any(Incidencia.class))).thenAnswer(invocation -> {
            Incidencia inc = invocation.getArgument(0);
            inc.setId(55L);
            return inc;
        });

        IncidentAssetResponse assetDto = IncidentAssetResponse.builder()
                .assetId(101L)
                .name("Farola Larios 1")
                .type("FAROLA")
                .assetCode("CALLE_LARIOS_01")
                .distanceMeters(12.5)
                .confidenceScore(0.85)
                .isConfirmed(false)
                .build();
        when(urbanAssetService.associateNearbyAssets(any(Incidencia.class))).thenReturn(List.of(assetDto));

        ExternalObservationResponse weatherDto = new ExternalObservationResponse(
                1L, "Open-Meteo", "TEMPERATURE", 21.5, "21.5 °C", OffsetDateTime.now()
        );
        when(externalContextService.captureAndSaveContext(any(Incidencia.class))).thenReturn(List.of(weatherDto));

        IncidentResponse response = incidentService.createIncident(req, "ciudadano@urbanpulse.es");

        assertNotNull(response);
        assertEquals(55L, response.getId());
        assertNotNull(response.getUrbanAssets());
        assertEquals(1, response.getUrbanAssets().size());
        assertEquals("Farola Larios 1", response.getUrbanAssets().get(0).getName());

        assertNotNull(response.getUrbanContext());
        assertEquals(1, response.getUrbanContext().size());
        assertEquals("TEMPERATURE", response.getUrbanContext().get(0).getMetricType());

        verify(urbanAssetService).associateNearbyAssets(any(Incidencia.class));
        verify(externalContextService).captureAndSaveContext(any(Incidencia.class));
    }

    @Test
    @DisplayName("Debería crear incidencia con degradación controlada cuando fallan activos y contexto externo (RF-15)")
    void shouldCreateIncidentWithFallbackWhenAssetOrContextFails() {
        CreateIncidentRequest req = new CreateIncidentRequest(
                "Farola rota",
                "Cristal roto en luminaria",
                "ALUMBRADO",
                36.7213,
                -4.4214,
                5.0,
                "Calle Marqués de Larios, 1",
                "Centro",
                "Centro Histórico"
        );

        when(userRepository.findByEmail("ciudadano@urbanpulse.es")).thenReturn(Optional.of(testCitizen));
        when(incidenciaRepository.save(any(Incidencia.class))).thenAnswer(invocation -> {
            Incidencia inc = invocation.getArgument(0);
            inc.setId(77L);
            return inc;
        });

        // Simular que el servicio de activos arroja una excepción inesperada de base de datos o timeout
        when(urbanAssetService.associateNearbyAssets(any(Incidencia.class)))
                .thenThrow(new RuntimeException("Simulated database timeout in asset lookup"));

        // Simular que el servicio de contexto lanza un error
        when(externalContextService.captureAndSaveContext(any(Incidencia.class)))
                .thenThrow(new RuntimeException("Remote weather API service unavailable"));

        IncidentResponse response = incidentService.createIncident(req, "ciudadano@urbanpulse.es");

        // La incidencia se debe crear sin propagar excepciones (HTTP 201 Created equivalente)
        assertNotNull(response);
        assertEquals(77L, response.getId());
        assertNotNull(response.getUrbanAssets());
        assertTrue(response.getUrbanAssets().isEmpty(), "urbanAssets debe ser lista vacía ante degradación");
        assertNotNull(response.getUrbanContext());
        assertTrue(response.getUrbanContext().isEmpty(), "urbanContext debe ser lista vacía ante degradación");

        verify(incidenciaRepository).save(any(Incidencia.class));
    }

    @Test
    @DisplayName("Debería recuperar incidencia por ID e incorporar activos y contexto asociados (RF-5, RF-10)")
    void shouldGetIncidentByIdWithAssetsAndContext() {
        Long incidentId = 88L;
        testIncident.setId(incidentId);

        when(incidenciaRepository.findById(incidentId)).thenReturn(Optional.of(testIncident));

        IncidentAssetResponse assetDto = IncidentAssetResponse.builder()
                .assetId(202L)
                .name("Contenedor Vidrio")
                .type("CONTENEDOR")
                .assetCode("CONT-VIDRIO-01")
                .distanceMeters(18.0)
                .confidenceScore(0.76)
                .isConfirmed(true)
                .build();
        when(urbanAssetService.getAssetsByIncidentId(incidentId)).thenReturn(List.of(assetDto));

        ExternalObservationResponse contextDto = new ExternalObservationResponse(
                2L, "Malaga-Traffic", "TRAFFIC_LEVEL", 1.0, "FLUIDO", OffsetDateTime.now()
        );
        when(externalContextService.getContextByIncidentId(incidentId)).thenReturn(List.of(contextDto));

        IncidentResponse response = incidentService.getIncidentById(incidentId);

        assertNotNull(response);
        assertEquals(incidentId, response.getId());
        assertNotNull(response.getUrbanAssets());
        assertEquals(1, response.getUrbanAssets().size());
        assertEquals("Contenedor Vidrio", response.getUrbanAssets().get(0).getName());
        assertTrue(response.getUrbanAssets().get(0).getIsConfirmed());

        assertNotNull(response.getUrbanContext());
        assertEquals(1, response.getUrbanContext().size());
        assertEquals("Malaga-Traffic", response.getUrbanContext().get(0).getSource());

        verify(urbanAssetService).getAssetsByIncidentId(incidentId);
        verify(externalContextService).getContextByIncidentId(incidentId);
    }

    @Test
    @DisplayName("Debería recuperar incidencia por ID con degradación elegante si falla consulta de activos o contexto")
    void shouldGetIncidentByIdWithGracefulDegradationWhenSubservicesFail() {
        Long incidentId = 99L;
        testIncident.setId(incidentId);

        when(incidenciaRepository.findById(incidentId)).thenReturn(Optional.of(testIncident));
        when(urbanAssetService.getAssetsByIncidentId(incidentId)).thenThrow(new RuntimeException("Asset repository down"));
        when(externalContextService.getContextByIncidentId(incidentId)).thenThrow(new RuntimeException("Context repository down"));

        IncidentResponse response = incidentService.getIncidentById(incidentId);

        assertNotNull(response);
        assertEquals(incidentId, response.getId());
        assertNotNull(response.getUrbanAssets());
        assertTrue(response.getUrbanAssets().isEmpty());
        assertNotNull(response.getUrbanContext());
        assertTrue(response.getUrbanContext().isEmpty());
    }

    @Test
    @DisplayName("updateIncidentStatus: envia notificacion al ciudadano al actualizar estado")
    void shouldSendNotificationOnUpdateIncidentStatus() {
        Incidencia inc = new Incidencia();
        inc.setId(10L);
        inc.setTitle("Farola rota");
        inc.setStatus(EstadoIncidencia.REPORTED);
        inc.setCitizen(testCitizen);

        when(incidenciaRepository.findById(10L)).thenReturn(Optional.of(inc));
        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(testOperator));
        when(incidenciaRepository.save(any(Incidencia.class))).thenReturn(inc);

        UpdateIncidentStatusRequest request = new UpdateIncidentStatusRequest(EstadoIncidencia.VALIDATED, "Validacion correcta");
        incidentService.updateIncidentStatus(10L, request, "operador@urbanpulse.es");

        verify(notificationService).createNotification(eq(testCitizen), eq(inc), eq("STATUS_CHANGE"), anyString(), anyString());
    }

    @Test
    @DisplayName("buildFilterCriteria: CITIZEN ignora prioridad, departamento y sin departamento (RNF-1)")
    void shouldIgnoreInternalFiltersForCitizen() {
        when(userRepository.findByEmail("ciudadano@urbanpulse.es")).thenReturn(Optional.of(testCitizen));

        IncidentFilterCriteria criteria = incidentService.buildFilterCriteria(
                "farola", "Alumbrado", null, null, EstadoIncidencia.REPORTED, "Centro",
                PrioridadIncidencia.HIGH, 7L, true, "ciudadano@urbanpulse.es");

        assertFalse(criteria.includeInternalFilters());
        assertNull(criteria.status());
        assertNull(criteria.priority());
        assertNull(criteria.departmentId());
        assertFalse(criteria.unassignedDepartment());
        assertEquals("Centro", criteria.district());
        assertEquals("farola", criteria.text());
    }

    @Test
    @DisplayName("buildFilterCriteria: email nulo o vacio no tiene acceso interno y omite los filtros operativos")
    void shouldIgnoreInternalFiltersWhenEmailIsNullOrBlank() {
        assertFalse(incidentService.hasInternalAccess(null));
        assertFalse(incidentService.hasInternalAccess("   "));

        IncidentFilterCriteria criteria = incidentService.buildFilterCriteria(
                null, null, null, null, EstadoIncidencia.VALIDATED, "Centro",
                PrioridadIncidencia.CRITICAL, 9L, true, null);

        assertFalse(criteria.includeInternalFilters());
        assertNull(criteria.status());
        assertNull(criteria.priority());
        assertNull(criteria.departmentId());
        assertFalse(criteria.unassignedDepartment());
    }

    @Test
    @DisplayName("buildFilterCriteria: OPERATOR, TECHNICIAN, ADMIN y ANALYST conservan los filtros internos")
    void shouldPreserveInternalFiltersForInternalRoles() {
        for (RolUsuario role : List.of(RolUsuario.OPERATOR, RolUsuario.TECHNICIAN,
                RolUsuario.ADMIN, RolUsuario.ANALYST)) {
            String email = role.name().toLowerCase() + "@urbanpulse.es";
            when(userRepository.findByEmail(email))
                    .thenReturn(Optional.of(new Usuario(email, "hash", "Interno", role)));

            assertTrue(incidentService.hasInternalAccess(email));

            IncidentFilterCriteria criteria = incidentService.buildFilterCriteria(
                    null, null, null, null, EstadoIncidencia.VALIDATED, "Centro",
                    PrioridadIncidencia.CRITICAL, 9L, true, email);

            assertTrue(criteria.includeInternalFilters());
            assertEquals(EstadoIncidencia.VALIDATED, criteria.status());
            assertEquals(PrioridadIncidencia.CRITICAL, criteria.priority());
            assertEquals(9L, criteria.departmentId());
            assertTrue(criteria.unassignedDepartment());
        }
    }

    @Test
    @DisplayName("hasInternalAccess: un usuario inexistente conserva el comportamiento previo y se trata como interno")
    void shouldTreatUnknownUserAsInternal() {
        when(userRepository.findByEmail("fantasma@urbanpulse.es")).thenReturn(Optional.empty());

        assertTrue(incidentService.hasInternalAccess("fantasma@urbanpulse.es"));

        IncidentFilterCriteria criteria = incidentService.buildFilterCriteria(
                null, null, null, null, EstadoIncidencia.VALIDATED, null,
                PrioridadIncidencia.HIGH, 4L, false, "fantasma@urbanpulse.es");

        assertTrue(criteria.includeInternalFilters());
        assertEquals(PrioridadIncidencia.HIGH, criteria.priority());
        assertEquals(4L, criteria.departmentId());
    }

    @Test
    @DisplayName("searchIncidents: delega en la especificacion y devuelve los DTOs mapeados (RF-12)")
    void shouldSearchIncidentsWithNewCriteria() {
        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(testOperator));
        when(incidenciaRepository.findAll(any(Specification.class))).thenReturn(List.of(testIncident));

        List<IncidentResponse> result = incidentService.searchIncidents("farola", "Alumbrado", null, null,
                EstadoIncidencia.REPORTED, "Centro", PrioridadIncidencia.MEDIUM, 3L, false,
                "operador@urbanpulse.es");

        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).getId());
        assertEquals("Farola rota", result.get(0).getTitle());
        verify(incidenciaRepository).findAll(any(Specification.class));
    }

    @Test
    @DisplayName("searchIncidentsV2: traduce el UUID del departamento a su id numerico y devuelve los DTOs v2")
    void shouldSearchIncidentsV2ResolvingDepartmentPublicId() {
        UUID departmentPublicId = UUID.randomUUID();
        Departamento departamento = new Departamento();
        departamento.setId(55L);
        departamento.setPublicId(departmentPublicId);

        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(testOperator));
        when(departamentoRepository.findByPublicId(departmentPublicId)).thenReturn(Optional.of(departamento));
        when(incidenciaRepository.findAll(any(Specification.class))).thenReturn(List.of(testIncident));

        List<IncidentResponseV2> result = incidentService.searchIncidentsV2("farola", null, null, null,
                null, "Centro", PrioridadIncidencia.LOW, departmentPublicId, false, "operador@urbanpulse.es");

        assertEquals(1, result.size());
        assertEquals("Farola rota", result.get(0).getTitle());
        verify(departamentoRepository).findByPublicId(departmentPublicId);
        verify(incidenciaRepository).findAll(any(Specification.class));
    }

    @Test
    @DisplayName("searchIncidentsV2: UUID de departamento inexistente con rol interno devuelve lista vacia sin consultar incidencias (C-4)")
    void shouldReturnEmptyListWhenDepartmentPublicIdDoesNotExistForInternalUser() {
        UUID departmentPublicId = UUID.randomUUID();
        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(testOperator));
        when(departamentoRepository.findByPublicId(departmentPublicId)).thenReturn(Optional.empty());

        List<IncidentResponseV2> result = incidentService.searchIncidentsV2(null, null, null, null,
                null, null, null, departmentPublicId, false, "operador@urbanpulse.es");

        assertTrue(result.isEmpty());
        verify(incidenciaRepository, never()).findAll(any(Specification.class));
    }

    @Test
    @DisplayName("searchIncidentsV2: UUID de departamento inexistente con CITIZEN se ignora y se consultan incidencias (RF-11)")
    void shouldIgnoreDepartmentPublicIdForCitizenInV2() {
        UUID departmentPublicId = UUID.randomUUID();
        when(userRepository.findByEmail("ciudadano@urbanpulse.es")).thenReturn(Optional.of(testCitizen));
        when(incidenciaRepository.findAll(any(Specification.class))).thenReturn(List.of(testIncident));

        List<IncidentResponseV2> result = incidentService.searchIncidentsV2(null, null, null, null,
                null, null, null, departmentPublicId, true, "ciudadano@urbanpulse.es");

        assertEquals(1, result.size());
        verify(departamentoRepository, never()).findByPublicId(any());
        verify(incidenciaRepository).findAll(any(Specification.class));
    }

    @Test
    @DisplayName("searchIncidentsV2 paginado debe aplicar orden estable y devolver el total correcto")
    void shouldReturnPaginatedSearchResultsWithStableSort() {
        Page<Incidencia> page = new PageImpl<>(
                List.of(testIncident),
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt", "id")),
                37);
        when(incidenciaRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);
        when(tareasRepository.findActiveByIncidentIdsWithDetails(List.of(testIncident.getId())))
                .thenReturn(List.of());

        PageResponse<IncidentResponseV2> result = incidentService.searchIncidentsV2(
                null, "ALUMBRADO", null, null, null, null, null, null, false, null, 0, 10);

        assertEquals(1, result.getContent().size());
        assertEquals(37L, result.getTotalElements());
        assertEquals(4, result.getTotalPages());
        assertEquals(0, result.getPage());
        assertEquals(10, result.getSize());

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(incidenciaRepository).findAll(any(Specification.class), pageableCaptor.capture());
        Pageable captured = pageableCaptor.getValue();
        assertEquals(0, captured.getPageNumber());
        assertEquals(10, captured.getPageSize());
        assertEquals(Sort.Direction.DESC, captured.getSort().getOrderFor("createdAt").getDirection());
        assertEquals(Sort.Direction.DESC, captured.getSort().getOrderFor("id").getDirection());
    }

    @Test
    @DisplayName("searchIncidentsV2 paginado debe devolver pagina fuera de rango con metadatos coherentes")
    void shouldReturnEmptyPageForOutOfRangeSearchPage() {
        Page<Incidencia> page = new PageImpl<>(
                List.of(),
                PageRequest.of(3, 10, Sort.by(Sort.Direction.DESC, "createdAt", "id")),
                25);
        when(incidenciaRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);

        PageResponse<IncidentResponseV2> result = incidentService.searchIncidentsV2(
                null, null, null, null, null, null, null, null, false, null, 3, 10);

        assertTrue(result.getContent().isEmpty());
        assertEquals(25L, result.getTotalElements());
        assertEquals(3, result.getTotalPages());
        assertEquals(3, result.getPage());
    }

    @Test
    @DisplayName("searchIncidentsV2 paginado debe rechazar parametros fuera de rango")
    void shouldRejectInvalidSearchPaginationParameters() {
        ResponseStatusException negativePage = assertThrows(ResponseStatusException.class,
                () -> incidentService.searchIncidentsV2(null, null, null, null, null, null, null, null,
                        false, null, -1, 10));
        assertEquals(HttpStatus.BAD_REQUEST, negativePage.getStatusCode());

        ResponseStatusException largeSize = assertThrows(ResponseStatusException.class,
                () -> incidentService.searchIncidentsV2(null, null, null, null, null, null, null, null,
                        false, null, 0, 101));
        assertEquals(HttpStatus.BAD_REQUEST, largeSize.getStatusCode());
    }

    @Test
    @DisplayName("searchIncidentsV2 paginado con departamento inexistente debe devolver pagina vacia (C-4)")
    void shouldReturnEmptyPageWhenDepartmentPublicIdDoesNotExist() {
        UUID departmentPublicId = UUID.randomUUID();
        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(testOperator));
        when(departamentoRepository.findByPublicId(departmentPublicId)).thenReturn(Optional.empty());

        PageResponse<IncidentResponseV2> result = incidentService.searchIncidentsV2(null, null, null, null,
                null, null, null, departmentPublicId, false, "operador@urbanpulse.es", 0, 10);

        assertTrue(result.getContent().isEmpty());
        assertEquals(0L, result.getTotalElements());
        assertEquals(0, result.getTotalPages());
        assertEquals(0, result.getPage());
        assertEquals(10, result.getSize());
        verify(incidenciaRepository, never()).findAll(any(Specification.class), any(Pageable.class));
    }
}
