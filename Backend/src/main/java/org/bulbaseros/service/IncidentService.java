package org.bulbaseros.service;

import org.bulbaseros.dto.CreateIncidentRequest;
import org.bulbaseros.dto.ExternalObservationResponse;
import org.bulbaseros.dto.IncidentAssetResponse;
import org.bulbaseros.dto.IncidentFilterCriteria;
import org.bulbaseros.dto.IncidentResponse;
import org.bulbaseros.dto.IncidentStatusResponse;
import org.bulbaseros.dto.PageResponse;
import org.bulbaseros.dto.MyIncidentDTO;
import org.bulbaseros.dto.ReverseGeocodeResponse;
import org.bulbaseros.dto.StatusChangeResponse;
import org.bulbaseros.dto.UpdateIncidentStatusRequest;
import org.bulbaseros.entity.CambiosEstado;
import org.bulbaseros.entity.CitizenReport;
import org.bulbaseros.entity.CitizenReportReviewStatus;
import org.bulbaseros.entity.Departamento;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.dto.v2.IncidentMapClustersResponseV2;
import org.bulbaseros.dto.v2.IncidentMapResponseV2;
import org.bulbaseros.dto.v2.IncidentResponseV2;
import org.bulbaseros.dto.v2.IncidentStatusResponseV2;
import org.bulbaseros.dto.v2.StatusChangeResponseV2;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.exception.IncidentNotFoundException;
import org.bulbaseros.mappers.IncidentMapper;
import org.bulbaseros.mappers.IncidentMapperV2;
import org.bulbaseros.mappers.IncidentMapClusterMapperV2;
import org.bulbaseros.mappers.IncidentMapMapperV2;
import org.bulbaseros.mappers.StatusChangeMapper;
import org.bulbaseros.mappers.StatusChangeMapperV2;

import java.util.UUID;
import org.bulbaseros.repository.CambiosEstadoRepository;
import org.bulbaseros.repository.CitizenReportRepository;
import org.bulbaseros.repository.DepartamentoRepository;
import org.bulbaseros.repository.IncidenciaRepository;
import org.bulbaseros.repository.MapClusterCellProjection;
import org.bulbaseros.entity.RolUsuario;
import org.bulbaseros.entity.Tareas;
import org.bulbaseros.repository.TareasRepository;
import org.bulbaseros.specification.IncidentSpecifications;
import org.springframework.data.jpa.domain.Specification;
import org.bulbaseros.repository.UserRepository;
import org.bulbaseros.service.cache.OperationalDashboardKpisCache;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Servicio de logica de negocio transaccional para la gestion de incidencias y auditoria transversal en UrbanPulse.
 * <p>
 * Proporciona metodos para la consulta georreferenciada de avisos activos en la cartografia,
 * el alta de incidencias vinculadas al ciudadano emisor, la modificacion de estados de triaje
 * con registro inmutable de auditoria en una unica transaccion atómica, y la recuperacion
 * del historial cronologico de transiciones para inspeccion administrativa.
 * Incorpora enriquecimiento territorial automático, asociación por proximidad de activos urbanos
 * y captura de contexto externo (meteorología y tráfico) bajo degradación controlada absoluta (RF-1, RF-5, RF-8, RF-10, RF-15).
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Slf4j
@Service
public class IncidentService {

    /**
     * Repositorio de datos JPA para la gestion de persistencia y consultas de {@link Incidencia}.
     */
    private final IncidenciaRepository incidenciaRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private AuditOutboxService auditOutboxService;

    /**
     * Repositorio de datos JPA para el registro inmutable de auditoria de transiciones {@link CambiosEstado}.
     */
    private final CambiosEstadoRepository cambiosEstadoRepository;

    /**
     * Repositorio de datos JPA para la busqueda y verificacion de usuarios {@link Usuario}.
     */
    private final UserRepository userRepository;

    /**
     * Mapeador para transformar entidades {@link Incidencia} en DTOs {@link IncidentResponse}.
     */
    private final IncidentMapper incidentMapper;

    /**
     * Mapeador para transformar entidades {@link CambiosEstado} en DTOs {@link StatusChangeResponse}.
     */
    private final StatusChangeMapper statusChangeMapper;

    /**
     * Servicio de integracion con el portal de datos abiertos de Malaga para resolucion territorial.
     */
    private final MalagaOpenDataService malagaOpenDataService;

    /**
     * Repositorio de datos JPA para la gestion de tareas y asignaciones operativas ({@link Tareas}).
     */
    private final TareasRepository tareasRepository;
    private final NotificationService notificationService;
    private final DuplicateDetectionService duplicateDetectionService;
    private final UrbanAssetService urbanAssetService;
    private final ExternalContextService externalContextService;
    private final IncidentMapperV2 incidentMapperV2;
    private final StatusChangeMapperV2 statusChangeMapperV2;

    /**
     * Mapeador opcional de incidencias al DTO ligero de mapa {@link IncidentMapResponseV2}.
     * <p>
     * Se usa exclusivamente en la ruta {@code /api/v2/incidents/map} para evitar resolver
     * asignaciones u otras relaciones derivadas. Si no se inyecta, se instancia uno por defecto.
     * </p>
     */
    private final IncidentMapMapperV2 incidentMapMapperV2;

    /**
     * Mapeador opcional de agrupaciones geograficas y marcadores ligeros del mapa v2.
     */
    private final IncidentMapClusterMapperV2 incidentMapClusterMapperV2;

    /**
     * Repositorio opcional de reportes ciudadanos para resolver autores y notificaciones.
     */
    private final CitizenReportRepository citizenReportRepository;

    /**
     * Servicio opcional de reportes ciudadanos y unificacion automatica.
     */
    private final CitizenReportService citizenReportService;

    /**
     * Repositorio opcional de departamentos municipales para la resolucion de identificadores publicos (UUID) en API v2.
     */
    private final DepartamentoRepository departamentoRepository;

    /**
     * Componente opcional de caché de KPIs del Dashboard Operativo para su invalidación tras commit.
     */
    private OperationalDashboardKpisCache operationalDashboardKpisCache;

    private static final int MAP_CLUSTER_THRESHOLD = 50;
    private static final int MAP_MAX_CLUSTER_ZOOM = 19;
    private static final int MAP_MARKERS_HARD_LIMIT = 100;
    private static final int MAP_MAX_GRID_DIVISIONS = 12;
    private static final int MAP_MIN_ZOOM = 0;
    private static final int MAP_MAX_ALLOWED_ZOOM = 22;
    private static final int MAP_DEFAULT_ZOOM = 13;

    /**
     * Roles internos con acceso a los filtros operativos (estado, prioridad y departamento).
     */
    private static final Set<RolUsuario> INTERNAL_ROLES =
            Set.of(RolUsuario.OPERATOR, RolUsuario.TECHNICIAN, RolUsuario.ADMIN, RolUsuario.ANALYST, RolUsuario.AUDITOR);

    public static final Map<EstadoIncidencia, Set<EstadoIncidencia>> ALLOWED_TRANSITIONS = Map.of(
            EstadoIncidencia.REPORTED, Set.of(EstadoIncidencia.VALIDATED, EstadoIncidencia.REJECTED),
            EstadoIncidencia.VALIDATED, Set.of(EstadoIncidencia.ASSIGNED),
            EstadoIncidencia.ASSIGNED, Set.of(EstadoIncidencia.IN_PROGRESS),
            EstadoIncidencia.IN_PROGRESS, Set.of(EstadoIncidencia.RESOLVED),
            EstadoIncidencia.RESOLVED, Set.of(EstadoIncidencia.CLOSED, EstadoIncidencia.REOPENED),
            EstadoIncidencia.REOPENED, Set.of(EstadoIncidencia.ASSIGNED),
            EstadoIncidencia.REJECTED, Set.of(),
            EstadoIncidencia.CLOSED, Set.of()
    );

    /**
     * Constructor con inyeccion de dependencias para el servicio de incidencias.
     *
     * @param incidenciaRepository       Repositorio JPA de incidencias urbanas.
     * @param cambiosEstadoRepository    Repositorio JPA de transiciones de estado de auditoria.
     * @param userRepository             Repositorio JPA de usuarios del sistema.
     * @param incidentMapper             Mapeador de incidencias a DTOs.
     * @param statusChangeMapper         Mapeador de cambios de estado a DTOs.
     * @param malagaOpenDataService      Servicio de integracion territorial con datos abiertos de Malaga.
     * @param tareasRepository           Repositorio opcional de tareas operativas y asignaciones.
     * @param urbanAssetService          Servicio opcional de activos urbanos y cálculo de proximidad.
     * @param externalContextService     Servicio opcional de ingesta y consulta de contexto externo.
     * @param notificationService        Servicio opcional de notificaciones in-app.
     * @param duplicateDetectionService  Servicio opcional de detección y notificación de duplicados.
     * @param incidentMapperV2           Mapeador opcional de incidencias a DTOs v2.
     * @param statusChangeMapperV2       Mapeador opcional de cambios de estado a DTOs v2.
     * @param departamentoRepository     Repositorio opcional de departamentos municipales (resolucion de UUID en API v2).
     * @param incidentMapMapperV2        Mapeador opcional de incidencias al DTO ligero del mapa v2.
     * @param citizenReportRepository    Repositorio opcional de reportes ciudadanos.
     * @param citizenReportService       Servicio opcional de reportes ciudadanos y unificacion.
     * @param incidentMapClusterMapperV2 Mapeador opcional de agrupaciones geograficas del mapa v2.
     */
    @Autowired
    public IncidentService(IncidenciaRepository incidenciaRepository,
                           CambiosEstadoRepository cambiosEstadoRepository,
                           UserRepository userRepository,
                           IncidentMapper incidentMapper,
                           StatusChangeMapper statusChangeMapper,
                           MalagaOpenDataService malagaOpenDataService,
                           @Autowired(required = false) TareasRepository tareasRepository,
                           @Autowired(required = false) UrbanAssetService urbanAssetService,
                           @Autowired(required = false) ExternalContextService externalContextService,
                           @Autowired(required = false) NotificationService notificationService,
                           @Autowired(required = false) DuplicateDetectionService duplicateDetectionService,
                           @Autowired(required = false) IncidentMapperV2 incidentMapperV2,
                           @Autowired(required = false) StatusChangeMapperV2 statusChangeMapperV2,
                           @Autowired(required = false) DepartamentoRepository departamentoRepository,
                           @Autowired(required = false) IncidentMapMapperV2 incidentMapMapperV2,
                           @Autowired(required = false) CitizenReportRepository citizenReportRepository,
                           @Autowired(required = false) CitizenReportService citizenReportService,
                           @Autowired(required = false) IncidentMapClusterMapperV2 incidentMapClusterMapperV2) {
        this.incidenciaRepository = incidenciaRepository;
        this.cambiosEstadoRepository = cambiosEstadoRepository;
        this.userRepository = userRepository;
        this.incidentMapper = incidentMapper;
        this.statusChangeMapper = statusChangeMapper;
        this.malagaOpenDataService = malagaOpenDataService;
        this.tareasRepository = tareasRepository;
        this.urbanAssetService = urbanAssetService;
        this.externalContextService = externalContextService;
        this.notificationService = notificationService;
        this.duplicateDetectionService = duplicateDetectionService;
        this.incidentMapperV2 = incidentMapperV2 != null ? incidentMapperV2 : new IncidentMapperV2();
        this.statusChangeMapperV2 = statusChangeMapperV2 != null ? statusChangeMapperV2 : new StatusChangeMapperV2();
        this.departamentoRepository = departamentoRepository;
        this.incidentMapMapperV2 = incidentMapMapperV2 != null ? incidentMapMapperV2 : new IncidentMapMapperV2();
        this.citizenReportRepository = citizenReportRepository;
        this.citizenReportService = citizenReportService;
        this.incidentMapClusterMapperV2 = incidentMapClusterMapperV2 != null
                ? incidentMapClusterMapperV2
                : new IncidentMapClusterMapperV2(this.incidentMapMapperV2);
    }

    public IncidentService(IncidenciaRepository incidenciaRepository,
                           CambiosEstadoRepository cambiosEstadoRepository,
                           UserRepository userRepository,
                           IncidentMapper incidentMapper,
                           StatusChangeMapper statusChangeMapper,
                           MalagaOpenDataService malagaOpenDataService,
                           TareasRepository tareasRepository,
                           UrbanAssetService urbanAssetService,
                           ExternalContextService externalContextService,
                           NotificationService notificationService,
                           DuplicateDetectionService duplicateDetectionService,
                           IncidentMapperV2 incidentMapperV2,
                           StatusChangeMapperV2 statusChangeMapperV2,
                           DepartamentoRepository departamentoRepository,
                           IncidentMapMapperV2 incidentMapMapperV2,
                           CitizenReportRepository citizenReportRepository,
                           CitizenReportService citizenReportService) {
        this(incidenciaRepository, cambiosEstadoRepository, userRepository, incidentMapper, statusChangeMapper,
                malagaOpenDataService, tareasRepository, urbanAssetService, externalContextService, notificationService,
                duplicateDetectionService, incidentMapperV2, statusChangeMapperV2, departamentoRepository,
                incidentMapMapperV2, citizenReportRepository, citizenReportService, null);
    }

    public IncidentService(IncidenciaRepository incidenciaRepository,
                           CambiosEstadoRepository cambiosEstadoRepository,
                           UserRepository userRepository,
                           IncidentMapper incidentMapper,
                           StatusChangeMapper statusChangeMapper,
                           MalagaOpenDataService malagaOpenDataService) {
        this(incidenciaRepository, cambiosEstadoRepository, userRepository, incidentMapper, statusChangeMapper,
                malagaOpenDataService, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    /**
     * Inyecta de forma opcional la caché de KPIs del Dashboard Operativo para invalidarla
     * tras confirmar cambios relevantes en las incidencias.
     *
     * @param operationalDashboardKpisCache Componente de gestión de caché de KPIs operativos.
     */
    @Autowired(required = false)
    public void setOperationalDashboardKpisCache(OperationalDashboardKpisCache operationalDashboardKpisCache) {
        this.operationalDashboardKpisCache = operationalDashboardKpisCache;
    }

    /**
     * Programa la invalidación de la caché de KPIs operativos tras el commit transaccional
     * si el componente de caché está disponible.
     */
    private void evictKpisCacheAfterCommit() {
        if (operationalDashboardKpisCache != null) {
            operationalDashboardKpisCache.evictAfterCommit();
        }
    }

    /**
     * Recupera las incidencias urbanas activas en la plataforma según el perfil del usuario autenticado (RF-25).
     * <p>
     * Si el usuario autenticado posee rol {@link RolUsuario#TECHNICIAN}, se segregan y devuelven únicamente
     * aquellas incidencias que tienen una asignación técnica activa vinculada a su identificador, excluyendo
     * estados finales ({@link EstadoIncidencia#CLOSED} y {@link EstadoIncidencia#REJECTED}).
     * Para usuarios con rol {@link RolUsuario#ADMIN}, {@link RolUsuario#OPERATOR}, ciudadanos o consultas sin contexto,
     * se retornan todas las incidencias urbanas activas.
     * </p>
     *
     * @param userEmail Dirección de correo electrónico del usuario autenticado (opcional).
     * @return Lista de DTOs {@link IncidentResponse} correspondientes a las incidencias activas autorizadas.
     */
    @Transactional(readOnly = true)
    public List<IncidentResponse> getActiveIncidents(String userEmail) {
        if (userEmail != null && !userEmail.trim().isEmpty() && tareasRepository != null) {
            Optional<Usuario> userOpt = userRepository.findByEmail(userEmail);
            if (userOpt.isPresent() && userOpt.get().getRole() == RolUsuario.TECHNICIAN) {
                List<Tareas> activeTasks = tareasRepository.findByTechnicianIdAndIsActiveTrue(userOpt.get().getId());
                if (activeTasks == null || activeTasks.isEmpty()) {
                    return List.of();
                }
                Set<Long> incidentIds = activeTasks.stream()
                        .filter(t -> t.getIncident() != null && t.getIncident().getId() != null)
                        .map(t -> t.getIncident().getId())
                        .collect(Collectors.toSet());
                if (incidentIds.isEmpty()) {
                    return List.of();
                }
                List<Incidencia> activeAssigned = incidenciaRepository.findAllById(incidentIds).stream()
                        .filter(i -> i.getStatus() != EstadoIncidencia.CLOSED && i.getStatus() != EstadoIncidencia.REJECTED)
                        .toList();
                return incidentMapper.toDtoList(activeAssigned);
            }
        }
        return getActiveIncidents();
    }

    /**
     * Recupera todas las incidencias urbanas activas en la plataforma para su representacion en el mapa cartografico.
     * <p>
     * Excluye deliberadamente los estados finales de ciclo de vida ({@link EstadoIncidencia#CLOSED}
     * y {@link EstadoIncidencia#REJECTED}) con el proposito de no saturar la vista interactiva.
     * </p>
     *
     * @return Lista de DTOs {@link IncidentResponse} representando las incidencias activas.
     */
    @Transactional(readOnly = true)
    public List<IncidentResponse> getActiveIncidents() {
        List<Incidencia> activeIncidents = incidenciaRepository.findByStatusNotIn(
                List.of(EstadoIncidencia.CLOSED, EstadoIncidencia.REJECTED)
        );
        return incidentMapper.toDtoList(activeIncidents);
    }

    /**
     * Obtiene los datos detallados de una incidencia urbana a partir de su identificador unico.
     * <p>
     * Enriquecida con las asignaciones activas, los activos urbanos vinculados o sugeridos
     * y las observaciones contextuales externas (meteorología y tráfico) bajo degradación controlada (RF-5, RF-10, RF-15).
     * </p>
     *
     * @param id Identificador unico de la incidencia a recuperar.
     * @return DTO {@link IncidentResponse} con la informacion completa de la incidencia.
     * @throws IllegalArgumentException  si el identificador suministrado es nulo.
     * @throws IncidentNotFoundException si no existe una incidencia registrada con el identificador provisto.
     */
    @Transactional(readOnly = true)
    public IncidentResponse getIncidentById(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("El identificador de la incidencia no puede ser nulo");
        }
        Incidencia incidencia = incidenciaRepository.findById(id)
                .orElseThrow(() -> new IncidentNotFoundException("Incidencia no encontrada con id: " + id));

        IncidentResponse response = incidentMapper.toDto(incidencia);

        // Enriquecer con activos urbanos vinculados (RF-5) bajo degradación controlada
        if (urbanAssetService != null) {
            try {
                List<IncidentAssetResponse> assets = urbanAssetService.getAssetsByIncidentId(id);
                response.setUrbanAssets(assets != null ? assets : Collections.emptyList());
            } catch (Exception ex) {
                log.warn("IncidentService: Error no bloqueante al recuperar activos urbanos para incidencia {}: {}", id, ex.getMessage());
                response.setUrbanAssets(Collections.emptyList());
            }
        }

        // Enriquecer con observaciones de contexto externo (RF-10, RF-15) bajo degradación controlada
        if (externalContextService != null) {
            try {
                List<ExternalObservationResponse> context = externalContextService.getContextByIncidentId(id);
                response.setUrbanContext(context != null ? context : Collections.emptyList());
            } catch (Exception ex) {
                log.warn("IncidentService: Error no bloqueante al recuperar contexto externo para incidencia {}: {}", id, ex.getMessage());
                response.setUrbanContext(Collections.emptyList());
            }
        }

        return response;
    }

    /**
     * Registra una nueva incidencia urbana en el sistema asociandola al ciudadano emisor autenticado.
     * <p>
     * Valida que las coordenadas geograficas pertenezcan estrictamente al termino municipal de Malaga
     * (latitud [36.5000, 36.9000], longitud [-4.7000, -4.2000]). Si los datos de direccion, distrito o barrio
     * no vienen especificados (o vienen vacios), consulta el servicio de Datos Abiertos de Malaga ({@link MalagaOpenDataService})
     * para autocompletar la informacion territorial aplicando degradacion controlada.
     * Inicializa los valores por defecto del ciclo de vida (estado {@link EstadoIncidencia#REPORTED},
     * prioridad {@link PrioridadIncidencia#MEDIUM} y marcas temporales actuales) y persiste la entidad
     * en la base de datos relacional.
     * Tras la persistencia exitosa, orquesta la asociación de activos urbanos próximos (RF-1, RF-5)
     * y la captura de contexto meteorológico y vial (RF-8, RF-10) bajo degradación controlada absoluta (RF-15),
     * garantizando que ante fallos en estos servicios la incidencia retorne siempre HTTP 201 Created.
     * </p>
     *
     * @param request   DTO con los datos validados del reporte (titulo, descripcion, categoria y coordenadas).
     * @param userEmail Correo electronico del usuario autenticado extraido del token JWT.
     * @return DTO {@link IncidentResponse} con los datos persistidos de la incidencia creada y sus enriquecimientos.
     * @throws IllegalArgumentException si la peticion recibida o el correo electronico son nulos o vacios.
     * @throws ResponseStatusException  con estado 400 si las coordenadas estan fuera del termino municipal de Malaga,
     *                                  o con estado 404 si el usuario autenticado no existe en la base de datos.
     */
    @Transactional
    public IncidentResponse createIncident(CreateIncidentRequest request, String userEmail) {
        if (request == null) {
            throw new IllegalArgumentException("La solicitud de creacion de incidencia no puede ser nula");
        }
        if (userEmail == null || userEmail.trim().isEmpty()) {
            throw new IllegalArgumentException("El correo electronico del usuario no puede estar vacio");
        }

        if (request.getLatitude() == null || request.getLongitude() == null
                || !malagaOpenDataService.isWithinMalagaBounds(request.getLatitude(), request.getLongitude())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Las coordenadas se encuentran fuera del término municipal de Málaga"
            );
        }

        String normalizedEmail = userEmail.trim().toLowerCase();
        Usuario citizen = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario emisor no encontrado con email: " + userEmail));

        String address = request.getAddress();
        String district = request.getDistrict();
        String neighborhood = request.getNeighborhood();

        boolean needsEnrichment = (address == null || address.trim().isEmpty())
                || (district == null || district.trim().isEmpty())
                || (neighborhood == null || neighborhood.trim().isEmpty());

        if (needsEnrichment) {
            ReverseGeocodeResponse geo = malagaOpenDataService.resolveLocation(request.getLatitude(), request.getLongitude());
            if (geo != null) {
                if (address == null || address.trim().isEmpty()) {
                    address = geo.getAddress();
                }
                if (district == null || district.trim().isEmpty()) {
                    district = geo.getDistrict();
                }
                if (neighborhood == null || neighborhood.trim().isEmpty()) {
                    neighborhood = geo.getNeighborhood();
                }
            }
        }

        Incidencia incidencia = new Incidencia();
        incidencia.setTitle(request.getTitle());
        incidencia.setDescription(request.getDescription());
        incidencia.setCategory(request.getCategory());
        incidencia.setLatitude(request.getLatitude());
        incidencia.setLongitude(request.getLongitude());
        incidencia.setAccuracyMeters(request.getAccuracyMeters());
        incidencia.setAddress(address);
        incidencia.setDistrict(district);
        incidencia.setNeighborhood(neighborhood);
        incidencia.setCitizen(citizen);
        incidencia.setStatus(EstadoIncidencia.REPORTED);
        incidencia.setPriority(PrioridadIncidencia.MEDIUM);
        incidencia.setCreatedAt(OffsetDateTime.now());
        incidencia.setUpdatedAt(OffsetDateTime.now());

        // Unificacion automatica con una incidencia normalizada activa (RF-2, RF-3, RF-4).
        // La exclusion mutua se toma en base de datos (advisory lock transaccional por categoria),
        // por lo que dos replicas del backend no pueden crear dos incidencias normalizadas del mismo suceso.
        if (citizenReportService != null) {
            citizenReportService.lockUnificationZone(incidencia.getCategory());
            Optional<Incidencia> match = citizenReportService.findActiveMatch(
                    incidencia.getLatitude(), incidencia.getLongitude(), incidencia.getCategory());
            if (match.isPresent()) {
                Incidencia target = match.get();
                CitizenReport report = citizenReportService.attachReport(
                        target, citizen, incidencia, CitizenReportReviewStatus.PENDING, citizen);
                IncidentResponse unified = incidentMapper.toDto(target);
                unified.setCitizenReportId(report.getPublicId() != null ? report.getPublicId().toString() : null);
                unified.setReportCount(target.getReportCount());
                log.info("IncidentService: Reporte unificado automaticamente a la incidencia {}", target.getId());
                return unified;
            }
        }

        Incidencia savedIncident = incidenciaRepository.save(incidencia);
        log.info("IncidentService: Incidencia creada con ID {}", savedIncident.getId());

        if (auditOutboxService != null) {
            auditOutboxService.recordEvent(
                    savedIncident.getPublicId(),
                    AuditOutboxService.EVENT_INCIDENT_CREATED,
                    citizen,
                    java.util.Map.of(
                            "category", String.valueOf(savedIncident.getCategory()),
                            "status", savedIncident.getStatus() != null ? savedIncident.getStatus().name() : "",
                            "priority", savedIncident.getPriority() != null ? savedIncident.getPriority().name() : ""
                    )
            );
        }

        String citizenReportId = null;
        if (citizenReportService != null) {
            CitizenReport initialReport = citizenReportService.attachReport(
                    savedIncident, citizen, savedIncident, CitizenReportReviewStatus.CONFIRMED, citizen);
            citizenReportId = initialReport.getPublicId() != null ? initialReport.getPublicId().toString() : null;
        }

        if (duplicateDetectionService != null) {
            List<Incidencia> potentialDuplicates = duplicateDetectionService.findPotentialDuplicates(
                    savedIncident.getLatitude(), savedIncident.getLongitude(),
                    savedIncident.getCategory(), savedIncident.getTitle(),
                    savedIncident.getDescription(), savedIncident.getId()
            );
            duplicateDetectionService.notifyPotentialDuplicates(savedIncident, potentialDuplicates);
        }

        IncidentResponse response = incidentMapper.toDto(savedIncident);

        // Asociación defensiva de activos urbanos próximos (RF-1, RF-5, RF-15)
        List<IncidentAssetResponse> assets = Collections.emptyList();
        if (urbanAssetService != null) {
            try {
                assets = urbanAssetService.associateNearbyAssets(savedIncident);
                if (assets == null) {
                    assets = Collections.emptyList();
                }
            } catch (Exception ex) {
                log.warn("IncidentService: Fallo al asociar activos urbanos próximos para la incidencia {}: {}", savedIncident.getId(), ex.getMessage());
                assets = Collections.emptyList();
            }
        }
        response.setUrbanAssets(assets);

        // Captura defensiva de contexto meteorológico y vial (RF-8, RF-10, RF-15)
        List<ExternalObservationResponse> context = Collections.emptyList();
        if (externalContextService != null) {
            try {
                context = externalContextService.captureAndSaveContext(savedIncident);
                if (context == null) {
                    context = Collections.emptyList();
                }
            } catch (Exception ex) {
                log.warn("IncidentService: Fallo al capturar contexto externo para la incidencia {}: {}", savedIncident.getId(), ex.getMessage());
                context = Collections.emptyList();
            }
        }
        response.setUrbanContext(context);

        response.setCitizenReportId(citizenReportId);

        evictKpisCacheAfterCommit();

        return response;
    }

    /**
     * Actualiza el estado de una incidencia urbana en el flujo de triaje operativo y registra
     * simultaneamente una entrada inmutable de auditoria en la tabla de transiciones de estado.
     * <p>
     * Ambas operaciones (actualizacion de {@link Incidencia} y creacion de {@link CambiosEstado})
     * se ejecutan de manera indivisible bajo una unica transaccion gestionada por {@link Transactional}.
     * </p>
     *
     * @param id        Identificador numerico de la incidencia que experimenta el cambio de estado.
     * @param request   DTO con el nuevo estado a asignar y el motivo o comentario de justificacion.
     * @param userEmail Correo electronico del operador o administrador que autoriza la transicion.
     * @return DTO {@link IncidentStatusResponse} confirmando el cambio aplicado y la marca temporal de actualizacion.
     * @throws IllegalArgumentException  si el identificador, la solicitud, el estado o el correo son nulos o invalidos.
     * @throws IncidentNotFoundException si no existe ninguna incidencia registrada con el identificador provisto.
     * @throws ResponseStatusException   con estado 404 si el usuario actor no existe en la base de datos.
     */
    @Transactional
    public IncidentStatusResponse updateIncidentStatus(Long id, UpdateIncidentStatusRequest request, String userEmail) {
        if (id == null) {
            throw new IllegalArgumentException("El identificador de la incidencia no puede ser nulo");
        }
        if (request == null || request.getStatus() == null) {
            throw new IllegalArgumentException("La solicitud de actualizacion y el estado destino no pueden ser nulos");
        }
        if (userEmail == null || userEmail.trim().isEmpty()) {
            throw new IllegalArgumentException("El correo electronico del usuario operador no puede estar vacio");
        }

        Incidencia incidencia = incidenciaRepository.findById(id)
                .orElseThrow(() -> new IncidentNotFoundException("Incidencia no encontrada con id: " + id));

        String normalizedEmail = userEmail.trim().toLowerCase();
        Usuario actor = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario actor no encontrado con email: " + userEmail));

        EstadoIncidencia currentStatus = (incidencia.getStatus() != null)
                ? incidencia.getStatus()
                : EstadoIncidencia.REPORTED;
        EstadoIncidencia toStatus = request.getStatus();

        Set<EstadoIncidencia> allowedNextStates = ALLOWED_TRANSITIONS.getOrDefault(currentStatus, Set.of());
        if (!allowedNextStates.contains(toStatus)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    String.format("Transición de estado no permitida: no se puede pasar de %s a %s en el ciclo de vida",
                            currentStatus, toStatus)
            );
        }

        String fromStatus = currentStatus.name();

        incidencia.setStatus(toStatus);
        incidencia.setUpdatedAt(OffsetDateTime.now());
        Incidencia updatedIncident = incidenciaRepository.save(incidencia);
        log.info("IncidentService: Incidencia {} cambia de estado de {} a {}", updatedIncident.getId(), fromStatus, toStatus);

        CambiosEstado cambio = new CambiosEstado(
                updatedIncident,
                fromStatus,
                toStatus.name(),
                actor,
                request.getComment()
        );
        cambio.setCreatedAt(OffsetDateTime.now());
        cambiosEstadoRepository.save(cambio);

        sendStatusNotificationsFromService(updatedIncident, fromStatus, toStatus.name());

        evictKpisCacheAfterCommit();

        return new IncidentStatusResponse(
                id,
                toStatus,
                "Estado de la incidencia actualizado exitosamente",
                updatedIncident.getUpdatedAt()
        );
    }

    /**
     * Recupera la secuencia cronologica completa de transiciones de estado de una incidencia para fines de auditoria.
     * <p>
     * Comprueba en primera instancia la existencia de la incidencia en el sistema (arrojando un error 404 si no existe)
     * y posteriormente consulta el historial ordenado ascendentemente por marca temporal.
     * </p>
     *
     * @param id Identificador unico de la incidencia cuyo historial se desea auditar.
     * @return Lista cronologica de DTOs {@link StatusChangeResponse} con los hitos de cambio de estado.
     * @throws IllegalArgumentException  si el identificador suministrado es nulo.
     * @throws IncidentNotFoundException si la incidencia solicitada no existe en la base de datos.
     */
    @Transactional(readOnly = true)
    public List<StatusChangeResponse> getIncidentHistory(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("El identificador de la incidencia no puede ser nulo");
        }

        if (!incidenciaRepository.existsById(id)) {
            throw new IncidentNotFoundException("Incidencia no encontrada con id: " + id);
        }

        List<CambiosEstado> statusChanges = cambiosEstadoRepository.findByIncidentIdOrderByCreatedAtAsc(id);
        return statusChangeMapper.toDtoList(statusChanges);
    }

    /**
     * Recupera de forma paginada y ordenada las incidencias urbanas reportadas por el ciudadano autenticado.
     * <p>
     * Permite el filtrado opcional por estado del ciclo de vida ({@link EstadoIncidencia}).
     * Si el parametro {@link Pageable} no define una ordenacion explicita, aplica por defecto
     * ordenacion descendente por fecha de creacion ({@code createdAt DESC}).
     * </p>
     *
     * @param userEmail Correo electronico del ciudadano autenticado obtenido del token JWT.
     * @param status    Filtro de estado del ciclo de vida (opcional, {@code null} para no filtrar por estado).
     * @param pageable  Parametros de paginacion y ordenacion de Spring Data.
     * @return DTO {@link PageResponse} estructurado con las incidencias del usuario y metadatos de paginacion.
     * @throws IllegalArgumentException si el correo electronico es nulo o vacio.
     * @throws ResponseStatusException  con estado 404 si el usuario autenticado no existe en la base de datos.
     */
    @Transactional(readOnly = true)
    public PageResponse<IncidentResponse> getMyIncidents(String userEmail, EstadoIncidencia status, Pageable pageable) {
        if (userEmail == null || userEmail.trim().isEmpty()) {
            throw new IllegalArgumentException("El correo electronico del usuario no puede estar vacio");
        }

        String normalizedEmail = userEmail.trim().toLowerCase();
        Usuario citizen = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));

        Pageable effectivePageable = pageable;
        if (effectivePageable == null) {
            effectivePageable = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt"));
        } else if (effectivePageable.getSort().isUnsorted()) {
            effectivePageable = PageRequest.of(
                    effectivePageable.getPageNumber(),
                    effectivePageable.getPageSize(),
                    Sort.by(Sort.Direction.DESC, "createdAt")
            );
        }

        Page<Incidencia> page;
        if (status == null) {
            page = incidenciaRepository.findByCitizenId(citizen.getId(), effectivePageable);
        } else {
            page = incidenciaRepository.findByCitizenIdAndStatus(citizen.getId(), status, effectivePageable);
        }

        return incidentMapper.toPageResponse(page);
    }

    /**
     * Resuelve territorialmente una direccion postal, distrito y barrio en Malaga a partir de coordenadas geograficas.
     * <p>
     * Valida que las coordenadas pertenezcan al termino municipal de Malaga (latitud [36.5000, 36.9000],
     * longitud [-4.7000, -4.2000]). Si exceden los limites municipales o son nulas, lanza {@link ResponseStatusException}
     * con codigo HTTP 400 Bad Request. En caso contrario, delega en {@link MalagaOpenDataService#resolveLocation(Double, Double)}.
     * </p>
     *
     * @param latitude  Coordenada de latitud en grados decimales.
     * @param longitude Coordenada de longitud en grados decimales.
     * @return DTO {@link ReverseGeocodeResponse} con los datos territoriales obtenidos, o nulos ante degradacion controlada.
     * @throws ResponseStatusException con estado 400 si las coordenadas estan fuera de los limites de Malaga o son nulas.
     */
    public ReverseGeocodeResponse reverseGeocode(Double latitude, Double longitude) {
        if (latitude == null || longitude == null || !malagaOpenDataService.isWithinMalagaBounds(latitude, longitude)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Las coordenadas están fuera de Málaga");
        }
        return malagaOpenDataService.resolveLocation(latitude, longitude);
    }

    /**
     * Envía notificaciones de cambio de estado al ciudadano propietario y técnicos asignados activos.
     *
     * @param incident   Incidencia actualizada.
     * @param fromStatus Nombre del estado anterior.
     * @param toStatus   Nombre del estado nuevo.
     */
    private void sendStatusNotificationsFromService(Incidencia incident, String fromStatus, String toStatus) {
        if (notificationService == null) {
            return;
        }
        String title = "Incidencia #" + incident.getId() + " actualizada a " + toStatus;
        String message = "La incidencia '" + incident.getTitle() + "' ha cambiado de estado de " + fromStatus + " a " + toStatus + ".";

        // Un unico aviso por usuario, aunque tenga varios reportes vinculados (RF-10).
        Map<Long, Usuario> recipients = new java.util.LinkedHashMap<>();
        if (incident.getCitizen() != null && incident.getCitizen().getId() != null) {
            recipients.put(incident.getCitizen().getId(), incident.getCitizen());
        }
        if (citizenReportRepository != null && incident.getId() != null) {
            for (CitizenReport report : citizenReportRepository.findByIncidentId(incident.getId())) {
                Usuario reporter = report.getReporter();
                if (reporter != null && reporter.getId() != null) {
                    recipients.putIfAbsent(reporter.getId(), reporter);
                }
            }
        }
        for (Usuario recipient : recipients.values()) {
            notificationService.createNotification(recipient, incident, "STATUS_CHANGE", title, message);
        }

        if (tareasRepository != null) {
            List<Tareas> activeTasks = tareasRepository.findByIncidentIdAndIsActiveTrue(incident.getId());
            for (Tareas task : activeTasks) {
                if (task.getTechnician() != null) {
                    notificationService.createNotification(task.getTechnician(), incident, "STATUS_CHANGE", title, message);
                }
            }
        }
    }

    /**
     * Busca incidencias aplicando filtros multicriterio mediante JPA Specifications.
     *
     * @param text          Texto libre para buscar en título y descripción.
     * @param category      Categoría de la incidencia.
     * @param start         Fecha de inicio del rango.
     * @param end           Fecha de fin del rango.
     * @param status        Estado del ciclo de vida (ignorado si includeStatus es false).
     * @param includeStatus Si true aplica el filtro de estado; si false lo omite (para CITIZEN).
     * @return Lista de DTOs {@link IncidentResponse} que cumplen los criterios de búsqueda.
     */
    @Transactional(readOnly = true)
    public List<IncidentResponse> searchIncidents(String text, String category,
                                                   OffsetDateTime start, OffsetDateTime end,
                                                   EstadoIncidencia status, boolean includeStatus) {
        Specification<Incidencia> spec = IncidentSpecifications.build(text, category, start, end, status, includeStatus);
        List<Incidencia> results = incidenciaRepository.findAll(spec);
        return incidentMapper.toDtoList(results);
    }

    /**
     * Busca incidencias aplicando filtros multicriterio con control de acceso RBAC centralizado (RF-6, RF-11, RF-12).
     * <p>
     * Los filtros de texto, categoría, fechas y distrito se aplican siempre. Los filtros internos
     * (estado, prioridad, departamento y "sin departamento") solo se aplican si el usuario autenticado
     * posee un rol interno; en caso contrario se ignoran silenciosamente (RNF-1).
     * </p>
     *
     * @param text                 Texto libre para buscar en título y descripción (opcional).
     * @param category             Categoría de la incidencia (opcional).
     * @param start                Fecha de inicio del rango de creación (opcional).
     * @param end                  Fecha de fin del rango de creación (opcional).
     * @param status               Estado del ciclo de vida (filtro interno, ignorado sin acceso).
     * @param district             Distrito municipal (filtro público).
     * @param priority             Prioridad técnica (filtro interno, ignorado sin acceso).
     * @param departmentId         Identificador numérico del departamento (filtro interno, ignorado sin acceso).
     * @param unassignedDepartment {@code true} para incidencias sin departamento activo (filtro interno, ignorado sin acceso).
     * @param userEmail            Correo electrónico del usuario autenticado (opcional).
     * @return Lista de DTOs {@link IncidentResponse} que cumplen los criterios autorizados.
     */
    @Transactional(readOnly = true)
    public List<IncidentResponse> searchIncidents(String text, String category,
                                                   OffsetDateTime start, OffsetDateTime end,
                                                   EstadoIncidencia status, String district,
                                                   PrioridadIncidencia priority, Long departmentId,
                                                   boolean unassignedDepartment, String userEmail) {
        IncidentFilterCriteria criteria = buildFilterCriteria(text, category, start, end, status, district,
                priority, departmentId, unassignedDepartment, userEmail);
        List<Incidencia> results = incidenciaRepository.findAll(IncidentSpecifications.build(criteria));
        return incidentMapper.toDtoList(results);
    }

    /**
     * Determina si el usuario autenticado dispone de acceso a los filtros internos según su rol.
     * <p>
     * Se consideran roles internos {@code OPERATOR}, {@code TECHNICIAN}, {@code ADMIN} y {@code ANALYST}.
     * Un correo nulo o vacío implica ausencia de acceso. Un usuario no encontrado en la base de datos
     * conserva el comportamiento previo del controlador y se trata como interno.
     * </p>
     *
     * @param userEmail Correo electrónico del usuario autenticado (opcional).
     * @return {@code true} si puede aplicar filtros internos; {@code false} en caso contrario.
     */
    boolean hasInternalAccess(String userEmail) {
        if (userEmail == null || userEmail.trim().isEmpty()) {
            return false;
        }
        Optional<Usuario> user = userRepository.findByEmail(userEmail.trim().toLowerCase());
        if (user.isEmpty()) {
            return true;
        }
        return INTERNAL_ROLES.contains(user.get().getRole());
    }

    /**
     * Construye los criterios de búsqueda aplicando la guarda RBAC sobre los filtros internos (RNF-1).
     *
     * @param text                 Texto libre para buscar en título y descripción (opcional).
     * @param category             Categoría de la incidencia (opcional).
     * @param start                Fecha de inicio del rango de creación (opcional).
     * @param end                  Fecha de fin del rango de creación (opcional).
     * @param status               Estado del ciclo de vida (filtro interno).
     * @param district             Distrito municipal (filtro público).
     * @param priority             Prioridad técnica (filtro interno).
     * @param departmentId         Identificador numérico del departamento (filtro interno).
     * @param unassignedDepartment {@code true} para incidencias sin departamento activo (filtro interno).
     * @param userEmail            Correo electrónico del usuario autenticado (opcional).
     * @return Criterios de búsqueda con los filtros internos anulados si el usuario carece de acceso.
     */
    IncidentFilterCriteria buildFilterCriteria(String text, String category,
                                               OffsetDateTime start, OffsetDateTime end,
                                               EstadoIncidencia status, String district,
                                               PrioridadIncidencia priority, Long departmentId,
                                               boolean unassignedDepartment, String userEmail) {
        return buildFilterCriteria(text, category, start, end, status, district, priority, departmentId,
                unassignedDepartment, hasInternalAccess(userEmail));
    }

    /**
     * Construye los criterios de búsqueda con un veredicto de acceso ya calculado.
     *
     * @param text                 Texto libre para buscar en título y descripción (opcional).
     * @param category             Categoría de la incidencia (opcional).
     * @param start                Fecha de inicio del rango de creación (opcional).
     * @param end                  Fecha de fin del rango de creación (opcional).
     * @param status               Estado del ciclo de vida (filtro interno).
     * @param district             Distrito municipal (filtro público).
     * @param priority             Prioridad técnica (filtro interno).
     * @param departmentId         Identificador numérico del departamento (filtro interno).
     * @param unassignedDepartment {@code true} para incidencias sin departamento activo (filtro interno).
     * @param internalAccess       {@code true} si el usuario puede aplicar filtros internos.
     * @return Criterios de búsqueda con los filtros internos anulados si {@code internalAccess} es {@code false}.
     */
    private IncidentFilterCriteria buildFilterCriteria(String text, String category,
                                                       OffsetDateTime start, OffsetDateTime end,
                                                       EstadoIncidencia status, String district,
                                                       PrioridadIncidencia priority, Long departmentId,
                                                       boolean unassignedDepartment, boolean internalAccess) {
        return new IncidentFilterCriteria(
                text,
                category,
                start,
                end,
                internalAccess ? status : null,
                district,
                internalAccess ? priority : null,
                internalAccess ? departmentId : null,
                internalAccess && unassignedDepartment,
                internalAccess
        );
    }

    @Transactional(readOnly = true)
    public List<IncidentResponseV2> getActiveIncidentsV2() {
        List<Incidencia> activeIncidents = incidenciaRepository.findByStatusNotIn(
                List.of(EstadoIncidencia.CLOSED, EstadoIncidencia.REJECTED)
        );
        return incidentMapperV2.toDtoList(activeIncidents,
                loadActiveAssignmentsByIncident(activeIncidents),
                loadCitizensById(activeIncidents));
    }

    /**
     * Recupera las incidencias activas en el DTO ligero destinado a la cartografia (RF-1 a RF-5).
     * <p>
     * Solo se consultan los estados no finales y se mapead con {@link IncidentMapMapperV2}, que no
     * resuelve asignaciones, activos, contexto externo ni datos personales del ciudadano.
     * Las incidencias sin coordenadas validas quedan excluidas por el mapper.
     * </p>
     *
     * @return Lista de DTOs ligeros {@link IncidentMapResponseV2} de las incidencias activas.
     */
    @Transactional(readOnly = true)
    public List<IncidentMapResponseV2> getActiveIncidentsMapV2() {
        List<Incidencia> activeIncidents = incidenciaRepository.findByStatusNotIn(
                List.of(EstadoIncidencia.CLOSED, EstadoIncidencia.REJECTED)
        );
        return incidentMapMapperV2.toDtoList(activeIncidents);
    }

    /**
     * Recupera incidencias activas filtradas en el DTO ligero destinado a la cartografia (RF-2, RNF-3, ADR-14).
     * <p>
     * Reutiliza los criterios y el control RBAC de {@code /search} para que el mapa filtrado no
     * consulte {@code /incidents/search}. La especificacion resultante mantiene la exclusion de
     * estados finales y solo lee campos escalares de {@link Incidencia}; el mapeo sigue a cargo de
     * {@link IncidentMapMapperV2}, que no resuelve ciudadanos, asignaciones ni activos. Un
     * departamento publico inexistente produce una lista vacia, igual que en la busqueda completa.
     * </p>
     *
     * @param text                 Texto libre para buscar en titulo y descripcion (opcional).
     * @param category             Categoria de la incidencia (opcional).
     * @param start                Fecha de inicio del rango de creacion (opcional).
     * @param end                  Fecha de fin del rango de creacion (opcional).
     * @param status               Estado del ciclo de vida (filtro interno, ignorado sin acceso).
     * @param district             Distrito municipal (filtro publico).
     * @param priority             Prioridad tecnica (filtro interno, ignorada sin acceso).
     * @param departmentPublicId   Identificador publico del departamento (filtro interno, ignorado sin acceso).
     * @param unassignedDepartment {@code true} para incidencias sin departamento activo (filtro interno).
     * @param userEmail            Correo electronico del usuario autenticado (opcional).
     * @return Lista de DTOs ligeros que cumplen los criterios autorizados; vacia si no hay resultados.
     */
    @Transactional(readOnly = true)
    public List<IncidentMapResponseV2> getActiveIncidentsMapV2(String text, String category,
                                                               OffsetDateTime start, OffsetDateTime end,
                                                               EstadoIncidencia status, String district,
                                                               PrioridadIncidencia priority, UUID departmentPublicId,
                                                               boolean unassignedDepartment, String userEmail) {
        IncidentFilterCriteria criteria = buildSearchCriteria(text, category, start, end, status, district,
                priority, departmentPublicId, unassignedDepartment, hasInternalAccess(userEmail));
        if (criteria == null) {
            return List.of();
        }
        Specification<Incidencia> activeOnly = (root, query, cb) -> cb.not(
                root.get("status").in(List.of(EstadoIncidencia.CLOSED, EstadoIncidencia.REJECTED)));
        List<Incidencia> incidents = incidenciaRepository.findAll(
                activeOnly.and(IncidentSpecifications.build(criteria)));
        return incidentMapMapperV2.toDtoList(incidents);
    }

    /**
     * Recupera de forma paginada las incidencias activas dentro de un área visible (Bounding Box)
     * en formato ligero de mapa, aplicando opcionalmente filtros de búsqueda y control RBAC.
     *
     * @param minLat               Latitud mínima del área visible (obligatoria, [-90, 90]).
     * @param maxLat               Latitud máxima del área visible (obligatoria, [-90, 90]).
     * @param minLng               Longitud mínima del área visible (obligatoria, [-180, 180]).
     * @param maxLng               Longitud máxima del área visible (obligatoria, [-180, 180]).
     * @param page                 Número de página basado en 0 (por defecto 0).
     * @param size                 Tamaño de página entre 1 y 100 (por defecto 100).
     * @param text                 Texto libre (opcional).
     * @param category             Categoría (opcional).
     * @param start                Fecha inicial (opcional).
     * @param end                  Fecha final (opcional).
     * @param status               Estado (opcional).
     * @param district             Distrito (opcional).
     * @param priority             Prioridad (opcional).
     * @param departmentPublicId   Departamento (opcional).
     * @param unassignedDepartment Sin departamento (opcional).
     * @param userEmail            Correo del usuario autenticado (opcional).
     * @return Respuesta paginada con los DTOs ligeros dentro del área visible.
     */
    @Transactional(readOnly = true)
    public PageResponse<IncidentMapResponseV2> getActiveIncidentsMapV2(
            Double minLat, Double maxLat, Double minLng, Double maxLng,
            Integer page, Integer size,
            String text, String category, OffsetDateTime start, OffsetDateTime end,
            EstadoIncidencia status, String district, PrioridadIncidencia priority,
            UUID departmentPublicId, boolean unassignedDepartment, String userEmail) {
        validateMapBbox(minLat, maxLat, minLng, maxLng);

        Pageable pageable = buildStablePageable(page, size != null ? size : 100);
        IncidentFilterCriteria criteria = buildSearchCriteria(text, category, start, end, status, district,
                priority, departmentPublicId, unassignedDepartment, hasInternalAccess(userEmail));
        if (criteria == null) {
            return new PageResponse<>(List.of(), 0L, 0, pageable.getPageNumber(), pageable.getPageSize());
        }

        Specification<Incidencia> bboxAndActive = buildActiveMapBboxSpec(minLat, maxLat, minLng, maxLng);

        Page<Incidencia> mapPage = incidenciaRepository.findAll(
                bboxAndActive.and(IncidentSpecifications.build(criteria)), pageable);
        List<IncidentMapResponseV2> content = incidentMapMapperV2.toDtoList(mapPage.getContent());
        return new PageResponse<>(
                content,
                mapPage.getTotalElements(),
                mapPage.getTotalPages(),
                mapPage.getNumber(),
                mapPage.getSize()
        );
    }

    /**
     * Recupera las agrupaciones geograficas o marcadores individuales ligeros del mapa v2 dentro
     * del area visible y del nivel de zoom solicitados.
     * <p>
     * Aplica validacion estricta del Bounding Box y de {@code zoom} en {@code [0, 22]}, controla
     * rangos temporales invertidos devolviendo respuesta vacia sin error interno, y respeta los
     * mismos criterios de filtrado y reglas RBAC que la consulta de mapa existente:
     * </p>
     * <ul>
     *   <li>{@code totalElements <= 50} (a cualquier zoom): devuelve marcadores individuales ({@code MARKERS}).</li>
     *   <li>{@code totalElements > 50} y {@code zoom >= 19}: devuelve hasta 100 marcadores recientes ({@code MARKERS}, {@code truncated = totalElements > 100}).</li>
     *   <li>{@code totalElements > 50} y {@code zoom < 19}: agrupa en SQL por cuadricula determinista con cota defensiva {@code 12x12} (maximo 144 celdas), devolviendo celdas con {@code count >= 2} como {@code clusters} y celdas aisladas ({@code count == 1}) en una unica consulta por lote {@code findAllById}.</li>
     * </ul>
     *
     * @param minLat               Latitud minima del area visible (obligatoria, {@code [-90, 90]}).
     * @param maxLat               Latitud maxima del area visible (obligatoria, {@code [-90, 90]}).
     * @param minLng               Longitud minima del area visible (obligatoria, {@code [-180, 180]}).
     * @param maxLng               Longitud maxima del area visible (obligatoria, {@code [-180, 180]}).
     * @param zoom                 Nivel de zoom del mapa en {@code [0, 22]} (opcional; por defecto {@code 13}).
     * @param text                 Texto libre sobre titulo o descripcion (opcional).
     * @param category             Categoria tematica (opcional).
     * @param start                Fecha inicial del rango de creacion (opcional).
     * @param end                  Fecha final del rango de creacion (opcional).
     * @param status               Estado de triaje (opcional, ignorado sin acceso interno).
     * @param district             Distrito municipal (opcional).
     * @param priority             Prioridad tecnica (opcional, ignorada sin acceso interno).
     * @param departmentPublicId   UUID publico del departamento (opcional, ignorado sin acceso interno).
     * @param unassignedDepartment {@code true} para incidencias sin departamento activo.
     * @param userEmail            Correo del usuario autenticado (opcional).
     * @return Respuesta unificada {@link IncidentMapClustersResponseV2} con agrupaciones y/o marcadores ligeros.
     * @throws ResponseStatusException con HTTP 400 si las coordenadas o el {@code zoom} son invalidos.
     */
    @Transactional(readOnly = true)
    public IncidentMapClustersResponseV2 getMapClustersV2(
            Double minLat, Double maxLat, Double minLng, Double maxLng, Integer zoom,
            String text, String category, OffsetDateTime start, OffsetDateTime end,
            EstadoIncidencia status, String district, PrioridadIncidencia priority,
            UUID departmentPublicId, boolean unassignedDepartment, String userEmail) {
        validateMapBbox(minLat, maxLat, minLng, maxLng);
        int resolvedZoom = zoom != null ? zoom : MAP_DEFAULT_ZOOM;
        if (resolvedZoom < MAP_MIN_ZOOM || resolvedZoom > MAP_MAX_ALLOWED_ZOOM) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El parametro zoom debe estar entre 0 y 22");
        }

        if (start != null && end != null && start.isAfter(end)) {
            return emptyMapClustersResponse();
        }

        IncidentFilterCriteria criteria = buildSearchCriteria(text, category, start, end, status, district,
                priority, departmentPublicId, unassignedDepartment, hasInternalAccess(userEmail));
        if (criteria == null) {
            return emptyMapClustersResponse();
        }

        Specification<Incidencia> spec = buildActiveMapBboxSpec(minLat, maxLat, minLng, maxLng)
                .and(IncidentSpecifications.build(criteria));

        long totalElements = incidenciaRepository.count(spec);
        if (totalElements == 0L) {
            return emptyMapClustersResponse();
        }

        Sort stableSort = Sort.by(Sort.Direction.DESC, "createdAt", "id");
        if (totalElements <= MAP_CLUSTER_THRESHOLD) {
            List<Incidencia> directIncidents = incidenciaRepository
                    .findAll(spec, PageRequest.of(0, MAP_CLUSTER_THRESHOLD, stableSort))
                    .getContent();
            return incidentMapClusterMapperV2.toClustersResponse(
                    "MARKERS", totalElements, Collections.emptyList(), directIncidents, false);
        }

        if (resolvedZoom >= MAP_MAX_CLUSTER_ZOOM) {
            List<Incidencia> cappedIncidents = incidenciaRepository
                    .findAll(spec, PageRequest.of(0, MAP_MARKERS_HARD_LIMIT, stableSort))
                    .getContent();
            return incidentMapClusterMapperV2.toClustersResponse(
                    "MARKERS", totalElements, Collections.emptyList(), cappedIncidents,
                    totalElements > MAP_MARKERS_HARD_LIMIT);
        }

        double zoomStep = 180.0 / Math.pow(2.0, resolvedZoom + 1.0);
        double cellLatSize = Math.max(zoomStep, (maxLat - minLat) / MAP_MAX_GRID_DIVISIONS);
        double cellLngSize = Math.max(zoomStep, (maxLng - minLng) / MAP_MAX_GRID_DIVISIONS);

        List<MapClusterCellProjection> rawCells = incidenciaRepository.findMapClusters(spec, cellLatSize, cellLngSize);
        List<MapClusterCellProjection> multiCells = new ArrayList<>();
        List<Long> singleIncidentIds = new ArrayList<>();
        for (MapClusterCellProjection cell : rawCells) {
            if (cell == null) {
                continue;
            }
            if (cell.count() >= 2L) {
                multiCells.add(cell);
            } else if (cell.count() == 1L && cell.singleIncidentId() != null) {
                singleIncidentIds.add(cell.singleIncidentId());
            }
        }

        List<Incidencia> singleIncidents = singleIncidentIds.isEmpty()
                ? Collections.emptyList()
                : incidenciaRepository.findAllById(singleIncidentIds);
        return incidentMapClusterMapperV2.toClustersResponse(
                "CLUSTERS", totalElements, multiCells, singleIncidents, false);
    }

    /**
     * Valida las coordenadas del area visible (Bounding Box) del mapa.
     *
     * @param minLat Latitud minima.
     * @param maxLat Latitud maxima.
     * @param minLng Longitud minima.
     * @param maxLng Longitud maxima.
     * @throws ResponseStatusException con HTTP 400 si falta alguna coordenada o esta fuera de rango.
     */
    private void validateMapBbox(Double minLat, Double maxLat, Double minLng, Double maxLng) {
        if (minLat == null || maxLat == null || minLng == null || maxLng == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Los parametros minLat, maxLat, minLng y maxLng son obligatorios");
        }
        if (Double.isNaN(minLat) || Double.isNaN(maxLat) || Double.isInfinite(minLat) || Double.isInfinite(maxLat)
                || minLat < -90.0 || maxLat > 90.0 || minLat > maxLat) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Rango de latitud invalido: debe cumplir -90 <= minLat <= maxLat <= 90");
        }
        if (Double.isNaN(minLng) || Double.isNaN(maxLng) || Double.isInfinite(minLng) || Double.isInfinite(maxLng)
                || minLng < -180.0 || maxLng > 180.0 || minLng > maxLng) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Rango de longitud invalido: debe cumplir -180 <= minLng <= maxLng <= 180");
        }
    }

    /**
     * Construye la especificacion JPA base para incidencias activas con coordenadas validas
     * dentro del Bounding Box indicado.
     *
     * @param minLat Latitud minima.
     * @param maxLat Latitud maxima.
     * @param minLng Longitud minima.
     * @param maxLng Longitud maxima.
     * @return Especificacion JPA de filtrado geografico y de ciclo de vida activo.
     */
    private Specification<Incidencia> buildActiveMapBboxSpec(Double minLat, Double maxLat, Double minLng, Double maxLng) {
        return (root, query, cb) -> cb.and(
                cb.not(root.get("status").in(List.of(EstadoIncidencia.CLOSED, EstadoIncidencia.REJECTED))),
                cb.isNotNull(root.get("latitude")),
                cb.isNotNull(root.get("longitude")),
                cb.between(root.get("latitude"), minLat, maxLat),
                cb.between(root.get("longitude"), minLng, maxLng)
        );
    }

    /**
     * Construye una respuesta vacia de agrupaciones del mapa sin resultados ni truncado.
     *
     * @return Respuesta vacia en modo {@code MARKERS}.
     */
    private IncidentMapClustersResponseV2 emptyMapClustersResponse() {
        return IncidentMapClustersResponseV2.builder()
                .mode("MARKERS")
                .totalElements(0L)
                .clusters(Collections.emptyList())
                .incidents(Collections.emptyList())
                .truncated(false)
                .build();
    }

    /**
     * Recupera una pagina de incidencias activas con el contrato canonico de paginacion (RF-6 a RF-9).
     * <p>
     * La pagina es base 0, el tamano por defecto es 10 cuando solo se envia {@code page} y la pagina
     * por defecto es 0 cuando solo se envia {@code size}. Se ordena por {@code createdAt} descendente
     * con {@code id} descendente como desempate para garantizar estabilidad entre paginas (NFR-6).
     * Una pagina fuera de rango devuelve {@code content} vacio con los metadatos reales del total.
     * </p>
     *
     * @param page Numero de pagina basado en 0, o {@code null} para usar la primera.
     * @param size Cantidad de elementos por pagina, o {@code null} para usar 10.
     * @return Respuesta paginada con las incidencias activas.
     * @throws ResponseStatusException con HTTP 400 si {@code page} es negativo o {@code size} esta fuera de [1, 100].
     */
    @Transactional(readOnly = true)
    public PageResponse<IncidentResponseV2> getActiveIncidentsV2(Integer page, Integer size) {
        Pageable pageable = buildStablePageable(page, size);
        Page<Incidencia> activePage = incidenciaRepository.findByStatusNotIn(
                List.of(EstadoIncidencia.CLOSED, EstadoIncidencia.REJECTED), pageable);
        return incidentMapperV2.toPageResponse(activePage,
                loadActiveAssignmentsByIncident(activePage.getContent()),
                loadCitizensById(activePage.getContent()));
    }

    /**
     * Construye el {@link Pageable} con la validacion comun de los listados paginados.
     *
     * @param page Numero de pagina recibido, opcional.
     * @param size Tamano de pagina recibido, opcional.
     * @return Pageable con pagina base 0, tamano validado y orden estable.
     * @throws ResponseStatusException con HTTP 400 si los parametros estan fuera de rango.
     */
    private Pageable buildStablePageable(Integer page, Integer size) {
        int effectivePage = page != null ? page : 0;
        int effectiveSize = size != null ? size : 20;
        if (effectivePage < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El parametro page debe ser mayor o igual que 0");
        }
        if (effectiveSize < 1 || effectiveSize > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El parametro size debe estar entre 1 y 100");
        }
        return PageRequest.of(effectivePage, effectiveSize,
                Sort.by(Sort.Direction.DESC, "createdAt", "id"));
    }

    @Transactional(readOnly = true)
    public IncidentResponseV2 getIncidentByPublicId(UUID publicId) {
        if (publicId == null) {
            throw new IllegalArgumentException("El identificador público de la incidencia no puede ser nulo");
        }
        Incidencia incidencia = incidenciaRepository.findByPublicId(publicId)
                .orElseThrow(() -> new IncidentNotFoundException("Incidencia no encontrada con publicId: " + publicId));

        IncidentResponseV2 response = incidentMapperV2.toDto(incidencia);

        if (urbanAssetService != null) {
            try {
                response.setUrbanAssets(urbanAssetService.getAssetsByIncidentPublicId(publicId));
            } catch (Exception ex) {
                log.warn("IncidentService: Error al recuperar activos urbanos para incidencia {}: {}", publicId, ex.getMessage());
                response.setUrbanAssets(Collections.emptyList());
            }
        }

        if (externalContextService != null) {
            try {
                response.setUrbanContext(externalContextService.getContextByIncidentPublicId(publicId));
            } catch (Exception ex) {
                log.warn("IncidentService: Error al recuperar contexto externo para incidencia {}: {}", publicId, ex.getMessage());
                response.setUrbanContext(Collections.emptyList());
            }
        }

        return response;
    }

    @Transactional
    public IncidentResponseV2 createIncidentV2(CreateIncidentRequest request, String userEmail) {
        IncidentResponse v1Response = createIncident(request, userEmail);
        IncidentResponseV2 response = getIncidentByPublicId(incidenciaRepository.findById(v1Response.getId())
                .orElseThrow(() -> new IllegalStateException("Incidencia recién creada no encontrada"))
                .getPublicId());
        response.setCitizenReportId(v1Response.getCitizenReportId());
        return response;
    }

    /**
     * Recupera las incidencias normalizadas en las que el ciudadano tiene al menos un reporte
     * vinculado, exponiendo unicamente su reporte propio (RF-8, RF-9).
     *
     * @param page         Numero de pagina base 0.
     * @param size         Tamano de pagina.
     * @param statusFilter Filtro opcional por estado o "TODOS".
     * @param userEmail    Correo del ciudadano autenticado.
     * @return Pagina de incidencias consolidadas en formato {@link MyIncidentDTO}.
     */
    @Transactional(readOnly = true)
    public PageResponse<MyIncidentDTO> getMyIncidentsV2(int page, int size, String statusFilter, String userEmail) {
        if (citizenReportService == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Servicio de reportes ciudadanos no disponible");
        }
        return citizenReportService.getMyIncidents(userEmail, statusFilter, page, size);
    }

    @Transactional
    public IncidentStatusResponseV2 updateIncidentStatusV2(UUID publicId, UpdateIncidentStatusRequest request, String userEmail) {
        Incidencia incident = incidenciaRepository.findByPublicId(publicId)
                .orElseThrow(() -> new IncidentNotFoundException("Incidencia no encontrada con publicId: " + publicId));

        updateIncidentStatus(incident.getId(), request, userEmail);

        Incidencia updated = incidenciaRepository.findByPublicId(publicId)
                .orElseThrow(() -> new IncidentNotFoundException("Incidencia no encontrada con publicId: " + publicId));

        return IncidentStatusResponseV2.builder()
                .id(updated.getPublicId().toString())
                .status(updated.getStatus())
                .updatedAt(updated.getUpdatedAt())
                .reason(request.getComment())
                .updatedBy(userEmail)
                .build();
    }

    @Transactional(readOnly = true)
    public List<StatusChangeResponseV2> getIncidentStatusHistoryV2(UUID publicId) {
        if (publicId == null) {
            throw new IllegalArgumentException("El identificador público no puede ser nulo");
        }

        if (!incidenciaRepository.existsByPublicId(publicId)) {
            throw new IncidentNotFoundException("Incidencia no encontrada con publicId: " + publicId);
        }

        List<CambiosEstado> statusChanges = cambiosEstadoRepository.findByIncidentPublicIdOrderByCreatedAtAsc(publicId);
        return statusChangeMapperV2.toDtoList(statusChanges);
    }

    @Transactional(readOnly = true)
    public List<IncidentResponseV2> searchIncidentsV2(String text, String category,
                                                     OffsetDateTime start, OffsetDateTime end,
                                                     EstadoIncidencia status, boolean includeStatus) {
        Specification<Incidencia> spec = IncidentSpecifications.build(text, category, start, end, status, includeStatus);
        List<Incidencia> results = incidenciaRepository.findAll(spec);
        return incidentMapperV2.toDtoList(results,
                loadActiveAssignmentsByIncident(results),
                loadCitizensById(results));
    }

    /**
     * Busca incidencias en API v2 aplicando filtros multicriterio con control de acceso RBAC (RF-6, RF-11, RF-12, C-4).
     * <p>
     * El departamento se recibe como identificador público (UUID) y se resuelve a su clave numérica. Si el
     * identificador no existe se devuelve una lista vacía sin lanzar excepciones (caso límite C-4). Sin acceso
     * interno, el UUID y los demás filtros internos se ignoran silenciosamente (RNF-1).
     * </p>
     *
     * @param text                 Texto libre para buscar en título y descripción (opcional).
     * @param category             Categoría de la incidencia (opcional).
     * @param start                Fecha de inicio del rango de creación (opcional).
     * @param end                  Fecha de fin del rango de creación (opcional).
     * @param status               Estado del ciclo de vida (filtro interno, ignorado sin acceso).
     * @param district             Distrito municipal (filtro público).
     * @param priority             Prioridad técnica (filtro interno, ignorado sin acceso).
     * @param departmentPublicId   Identificador público del departamento (filtro interno, ignorado sin acceso).
     * @param unassignedDepartment {@code true} para incidencias sin departamento activo (filtro interno, ignorado sin acceso).
     * @param userEmail            Correo electrónico del usuario autenticado (opcional).
     * @return Lista de DTOs {@link IncidentResponseV2} que cumplen los criterios autorizados.
     */
    @Transactional(readOnly = true)
    public List<IncidentResponseV2> searchIncidentsV2(String text, String category,
                                                      OffsetDateTime start, OffsetDateTime end,
                                                      EstadoIncidencia status, String district,
                                                      PrioridadIncidencia priority, UUID departmentPublicId,
                                                      boolean unassignedDepartment, String userEmail) {
        boolean internalAccess = hasInternalAccess(userEmail);
        IncidentFilterCriteria criteria = buildSearchCriteria(text, category, start, end, status, district,
                priority, departmentPublicId, unassignedDepartment, internalAccess);
        if (criteria == null) {
            return List.of();
        }
        List<Incidencia> results = incidenciaRepository.findAll(IncidentSpecifications.build(criteria));
        return incidentMapperV2.toDtoList(results,
                loadActiveAssignmentsByIncident(results),
                loadCitizensById(results));
    }

    /**
     * Busca incidencias aplicando filtros multicriterio y devuelve una pagina acotada (RF-10, RF-11, RNF-4, RNF-6).
     * <p>
     * Conserva las reglas de acceso de la busqueda completa: los filtros internos se ignoran sin acceso y
     * un identificador de departamento inexistente produce una pagina vacia con metadatos coherentes (C-4).
     * La pagina es base 0, con tamano por defecto 10 y orden estable por {@code createdAt DESC, id DESC}.
     * </p>
     *
     * @param text                 Texto libre para buscar en titulo y descripcion (opcional).
     * @param category             Categoria de la incidencia (opcional).
     * @param start                Fecha de inicio del rango de creacion (opcional).
     * @param end                  Fecha de fin del rango de creacion (opcional).
     * @param status               Estado del ciclo de vida (filtro interno, ignorado sin acceso).
     * @param district             Distrito municipal (filtro publico).
     * @param priority             Prioridad tecnica (filtro interno, ignorada sin acceso).
     * @param departmentPublicId   Identificador publico del departamento (filtro interno, ignorado sin acceso).
     * @param unassignedDepartment {@code true} para incidencias sin departamento activo (filtro interno).
     * @param userEmail            Correo electronico del usuario autenticado (opcional).
     * @param page                 Numero de pagina basado en 0, o {@code null} para la primera.
     * @param size                 Cantidad de elementos por pagina, o {@code null} para 10.
     * @return Respuesta paginada con las incidencias que cumplen los criterios autorizados.
     * @throws ResponseStatusException con HTTP 400 si {@code page} es negativo o {@code size} esta fuera de [1, 100].
     */
    @Transactional(readOnly = true)
    public PageResponse<IncidentResponseV2> searchIncidentsV2(String text, String category,
                                                               OffsetDateTime start, OffsetDateTime end,
                                                               EstadoIncidencia status, String district,
                                                               PrioridadIncidencia priority, UUID departmentPublicId,
                                                               boolean unassignedDepartment, String userEmail,
                                                               Integer page, Integer size) {
        Pageable pageable = buildStablePageable(page, size);
        boolean internalAccess = hasInternalAccess(userEmail);
        IncidentFilterCriteria criteria = buildSearchCriteria(text, category, start, end, status, district,
                priority, departmentPublicId, unassignedDepartment, internalAccess);
        if (criteria == null) {
            return new PageResponse<>(List.of(), 0L, 0, pageable.getPageNumber(), pageable.getPageSize());
        }
        Page<Incidencia> resultsPage = incidenciaRepository.findAll(IncidentSpecifications.build(criteria), pageable);
        return incidentMapperV2.toPageResponse(resultsPage,
                loadActiveAssignmentsByIncident(resultsPage.getContent()),
                loadCitizensById(resultsPage.getContent()));
    }

    /**
     * Resuelve los criterios de busqueda, devolviendo {@code null} cuando se solicita un departamento
     * publico inexistente (caso limite C-4).
     *
     * @param text                 Texto libre para buscar en titulo y descripcion (opcional).
     * @param category             Categoria de la incidencia (opcional).
     * @param start                Fecha de inicio del rango de creacion (opcional).
     * @param end                  Fecha de fin del rango de creacion (opcional).
     * @param status               Estado del ciclo de vida (filtro interno).
     * @param district             Distrito municipal (filtro publico).
     * @param priority             Prioridad tecnica (filtro interno).
     * @param departmentPublicId   Identificador publico del departamento (filtro interno).
     * @param unassignedDepartment {@code true} para incidencias sin departamento activo (filtro interno).
     * @param internalAccess       {@code true} si el usuario puede aplicar filtros internos.
     * @return Criterios de busqueda, o {@code null} si el departamento solicitado no existe.
     */
    private IncidentFilterCriteria buildSearchCriteria(String text, String category,
                                                        OffsetDateTime start, OffsetDateTime end,
                                                        EstadoIncidencia status, String district,
                                                        PrioridadIncidencia priority, UUID departmentPublicId,
                                                        boolean unassignedDepartment, boolean internalAccess) {
        Long departmentId = null;
        if (internalAccess && departmentPublicId != null) {
            Optional<Departamento> departamento = departamentoRepository == null
                    ? Optional.empty()
                    : departamentoRepository.findByPublicId(departmentPublicId);
            if (departamento.isEmpty()) {
                return null;
            }
            departmentId = departamento.get().getId();
        }
        return buildFilterCriteria(text, category, start, end, status, district, priority, departmentId,
                unassignedDepartment, internalAccess);
    }

    /**
     * Precarga en una sola consulta las asignaciones activas de un conjunto de incidencias.
     * <p>
     * El resultado se agrupa por identificador numerico de incidencia para que el mapper pueda
     * resolver {@code activeAssignments} sin consultar el repositorio una vez por elemento (RF-18, RNF-5).
     * Si no hay repositorio de tareas o no hay incidencias, se devuelve un mapa vacio y el mapper
     * tampoco realiza consultas adicionales.
     * </p>
     *
     * @param incidents Incidencias del listado o de la pagina que se van a mapear.
     * @return Mapa de asignaciones activas por identificador de incidencia, vacio si no hay resultados.
     */
    private Map<Long, List<Tareas>> loadActiveAssignmentsByIncident(List<Incidencia> incidents) {
        if (tareasRepository == null || incidents == null || incidents.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> incidentIds = incidents.stream()
                .filter(incident -> incident != null && incident.getId() != null)
                .map(Incidencia::getId)
                .distinct()
                .toList();
        if (incidentIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Tareas> activeTasks = tareasRepository.findActiveByIncidentIdsWithDetails(incidentIds);
        if (activeTasks == null || activeTasks.isEmpty()) {
            return Collections.emptyMap();
        }
        return activeTasks.stream()
                .filter(task -> task != null && task.getIncident() != null && task.getIncident().getId() != null)
                .collect(Collectors.groupingBy(task -> task.getIncident().getId()));
    }

    /**
     * Precarga en una sola consulta los ciudadanos referenciados por un conjunto de incidencias.
     * <p>
     * Solo se lee el identificador de la relacion lazy {@code citizen}, que no inicializa el proxy
     * de Hibernate. El mapa resultante permite al mapper resolver nombre, correo e identificador
     * publico sin emitir una consulta por ciudadano (RF-18, RNF-5, ADR-13).
     * </p>
     *
     * @param incidents Incidencias del listado o de la pagina que se van a mapear.
     * @return Mapa de ciudadanos por identificador numerico, vacio si no hay resultados.
     */
    private Map<Long, Usuario> loadCitizensById(List<Incidencia> incidents) {
        if (incidents == null || incidents.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> citizenIds = incidents.stream()
                .filter(incident -> incident != null && incident.getCitizen() != null)
                .map(incident -> incident.getCitizen().getId())
                .filter(citizenId -> citizenId != null)
                .distinct()
                .toList();
        if (citizenIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Usuario> citizens = userRepository.findAllById(citizenIds);
        if (citizens == null || citizens.isEmpty()) {
            return Collections.emptyMap();
        }
        return citizens.stream()
                .filter(citizen -> citizen != null && citizen.getId() != null)
                .collect(Collectors.toMap(Usuario::getId, citizen -> citizen, (first, second) -> first));
    }
}
