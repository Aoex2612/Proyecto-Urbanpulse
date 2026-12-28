package org.bulbaseros.service;

import lombok.extern.slf4j.Slf4j;
import org.bulbaseros.dto.CitizenReportDTO;
import org.bulbaseros.dto.MyIncidentDTO;
import org.bulbaseros.dto.PageResponse;
import org.bulbaseros.entity.CambiosEstado;
import org.bulbaseros.entity.CitizenReport;
import org.bulbaseros.entity.CitizenReportReviewStatus;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.exception.IncidentNotFoundException;
import org.bulbaseros.mappers.CitizenReportMapper;
import org.bulbaseros.repository.CambiosEstadoRepository;
import org.bulbaseros.repository.CitizenReportRepository;
import org.bulbaseros.repository.IncidenciaRepository;
import org.bulbaseros.repository.UserRepository;
import org.bulbaseros.service.cache.OperationalDashboardKpisCache;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Servicio de logica de negocio de los reportes ciudadanos y su unificacion en incidencias normalizadas.
 * <p>
 * Gestiona la vinculacion automatica de nuevos reportes a incidencias activas coincidentes,
 * la revision por operador (confirmar y desvincular), el seguimiento ciudadano con privacidad
 * y los eventos de auditoria asociados a cada operacion (RF-1 a RF-10).
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Service
@Slf4j
public class CitizenReportService {

    private final CitizenReportRepository citizenReportRepository;
    private final IncidenciaRepository incidenciaRepository;
    private final CambiosEstadoRepository cambiosEstadoRepository;
    private final UserRepository userRepository;
    private final CitizenReportMapper citizenReportMapper;
    private final DuplicateDetectionService duplicateDetectionService;
    private OperationalDashboardKpisCache operationalDashboardKpisCache;

    @Autowired(required = false)
    private AuditOutboxService auditOutboxService;

    /**
     * URL JDBC activa, usada para saber si el motor soporta advisory locks (PostgreSQL).
     */
    @Value("${spring.datasource.url:}")
    private String datasourceUrl;

    /**
     * Constructor con inyeccion de dependencias.
     *
     * @param citizenReportRepository  Repositorio de reportes ciudadanos.
     * @param incidenciaRepository     Repositorio de incidencias normalizadas.
     * @param cambiosEstadoRepository  Repositorio de auditoria de transiciones.
     * @param userRepository           Repositorio de usuarios.
     * @param citizenReportMapper      Mapeador de reportes a DTO.
     * @param duplicateDetectionService Servicio de criterios espaciotemporales de duplicados.
     */
    @Autowired
    public CitizenReportService(CitizenReportRepository citizenReportRepository,
                                IncidenciaRepository incidenciaRepository,
                                CambiosEstadoRepository cambiosEstadoRepository,
                                UserRepository userRepository,
                                @Autowired(required = false) CitizenReportMapper citizenReportMapper,
                                @Autowired(required = false) DuplicateDetectionService duplicateDetectionService) {
        this.citizenReportRepository = citizenReportRepository;
        this.incidenciaRepository = incidenciaRepository;
        this.cambiosEstadoRepository = cambiosEstadoRepository;
        this.userRepository = userRepository;
        this.citizenReportMapper = citizenReportMapper != null ? citizenReportMapper : new CitizenReportMapper();
        this.duplicateDetectionService = duplicateDetectionService;
    }

    /**
     * Inyecta de forma opcional la caché de KPIs del Dashboard Operativo para invalidarla
     * tras desvincular un reporte ciudadano hacia una nueva incidencia o una incidencia distinta.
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
     * Adquiere la exclusion mutua en base de datos para unificar reportes de una categoria.
     * <p>
     * El lock es transaccional (se libera al confirmar o revertir) y compartido por todas las
     * replicas del backend, sustituyendo a cualquier cerrojo en memoria de la JVM.
     * </p>
     *
     * @param category Categoria tematica que delimita la zona de exclusion mutua.
     */
    @Transactional
    public void lockUnificationZone(String category) {
        if (category == null || category.isBlank()) {
            return;
        }
        // Los advisory locks son especificos de PostgreSQL: en H2 (perfil dev y tests) no existen.
        if (datasourceUrl == null || !datasourceUrl.startsWith("jdbc:postgresql")) {
            return;
        }
        citizenReportRepository.acquireUnificationLock("unification:" + category.trim().toUpperCase());
    }

    /**
     * Busca la incidencia normalizada activa mas adecuada para unificar un nuevo reporte.
     *
     * @param latitude  Latitud del reporte.
     * @param longitude Longitud del reporte.
     * @param category  Categoria del reporte.
     * @return Incidencia activa candidata con mejor distancia y recencia, o vacio si no hay ninguna.
     */
    @Transactional(readOnly = true)
    public Optional<Incidencia> findActiveMatch(Double latitude, Double longitude, String category) {
        if (duplicateDetectionService == null) {
            return Optional.empty();
        }
        List<Incidencia> candidates = duplicateDetectionService.findActiveUnificationCandidates(latitude, longitude, category);
        return candidates.isEmpty() ? Optional.empty() : Optional.of(candidates.get(0));
    }

    /**
     * Registra un reporte ciudadano vinculado a una incidencia e incrementa su contador.
     *
     * @param incident Incidencia normalizada destino.
     * @param reporter Ciudadano autor del reporte.
     * @param data     Datos del reporte (descripcion, coordenadas y territorio).
     * @param status   Estado de revision inicial de la vinculacion.
     * @param actor    Usuario que motiva el evento de auditoria.
     * @return Reporte persistido con su identificador publico.
     */
    @Transactional
    public CitizenReport attachReport(Incidencia incident, Usuario reporter, Incidencia data,
                                      CitizenReportReviewStatus status, Usuario actor) {
        CitizenReport report = CitizenReport.builder()
                .incident(incident)
                .reporter(reporter)
                .description(data.getDescription())
                .latitude(data.getLatitude())
                .longitude(data.getLongitude())
                .accuracyMeters(data.getAccuracyMeters())
                .address(data.getAddress())
                .district(data.getDistrict())
                .neighborhood(data.getNeighborhood())
                .reviewStatus(status)
                .build();
        CitizenReport saved = citizenReportRepository.save(report);

        if (incident.getId() != null) {
            incidenciaRepository.incrementReportCount(incident.getId());
            int current = incident.getReportCount() != null ? incident.getReportCount() : 0;
            incident.setReportCount(current + 1);
        }

        recordAudit(incident, actor, String.format(
                "Reporte ciudadano %s vinculado a la incidencia (estado de revision: %s)",
                saved.getPublicId(), status));
        if (auditOutboxService != null && incident.getPublicId() != null) {
            auditOutboxService.recordEvent(
                    incident.getPublicId(),
                    AuditOutboxService.EVENT_INCIDENT_UNIFIED,
                    actor,
                    java.util.Map.of(
                            "reportPublicId", saved.getPublicId() != null ? saved.getPublicId().toString() : "",
                            "reviewStatus", status != null ? status.name() : "",
                            "reportCount", incident.getReportCount() != null ? incident.getReportCount() : 0
                    )
            );
        }
        log.info("CitizenReportService: Reporte {} vinculado a incidencia {}", saved.getPublicId(), incident.getId());
        return saved;
    }

    /**
     * Recupera el listado paginado de reportes vinculados a una incidencia normalizada.
     *
     * @param incidentPublicId Identificador publico de la incidencia.
     * @param page             Numero de pagina base 0.
     * @param size             Tamano de pagina (1-100).
     * @return Pagina de reportes con autor, descripcion, coordenadas y evidencias.
     */
    @Transactional(readOnly = true)
    public PageResponse<CitizenReportDTO> getReportsByIncident(UUID incidentPublicId, Integer page, Integer size) {
        Incidencia incident = incidenciaRepository.findByPublicId(incidentPublicId)
                .orElseThrow(() -> new IncidentNotFoundException("Incidencia no encontrada con publicId: " + incidentPublicId));

        Pageable pageable = buildPageable(page, size);
        Page<CitizenReport> reportPage = citizenReportRepository.findByIncidentId(incident.getId(), pageable);
        return new PageResponse<>(
                citizenReportMapper.toDtoList(reportPage.getContent()),
                reportPage.getTotalElements(),
                reportPage.getTotalPages(),
                reportPage.getNumber(),
                reportPage.getSize());
    }

    /**
     * Confirma la unificacion de un reporte con su incidencia normalizada.
     *
     * @param incidentPublicId Identificador publico de la incidencia.
     * @param reportPublicId   Identificador publico del reporte.
     * @param actorEmail       Correo del operador que confirma.
     * @return Reporte actualizado.
     */
    @Transactional
    public CitizenReportDTO confirmReport(UUID incidentPublicId, UUID reportPublicId, String actorEmail) {
        CitizenReport report = findReportInIncident(incidentPublicId, reportPublicId);
        Usuario actor = findUserOrThrow(actorEmail);

        report.setReviewStatus(CitizenReportReviewStatus.CONFIRMED);
        CitizenReport saved = citizenReportRepository.save(report);

        recordAudit(saved.getIncident(), actor, String.format(
                "Unificacion del reporte ciudadano %s confirmada por operador", reportPublicId));
        return citizenReportMapper.toDto(saved);
    }

    /**
     * Desvincula un reporte de su incidencia, creando una incidencia nueva o moviendolo a otra activa.
     * <p>
     * La incidencia de origen se recupera con bloqueo pesimista para que dos desvinculaciones
     * concurrentes no puedan dejar la incidencia sin reportes ni desajustar su contador.
     * </p>
     *
     * @param incidentPublicId      Identificador publico de la incidencia actual.
     * @param reportPublicId        Identificador publico del reporte a desvincular.
     * @param targetIncidentPublicId Incidencia destino, o {@code null} para crear una nueva.
     * @param actorEmail            Correo del operador que desvincula.
     * @return Reporte desvinculado y vinculado a su nueva incidencia.
     */
    @Transactional
    public CitizenReportDTO unlinkReport(UUID incidentPublicId, UUID reportPublicId,
                                         UUID targetIncidentPublicId, String actorEmail) {
        Incidencia current = incidenciaRepository.findByPublicIdForUpdate(incidentPublicId)
                .orElseThrow(() -> new IncidentNotFoundException("Incidencia no encontrada con publicId: " + incidentPublicId));
        CitizenReport report = citizenReportRepository.findByPublicId(reportPublicId)
                .orElseThrow(() -> new IncidentNotFoundException("Reporte no encontrado con publicId: " + reportPublicId));
        validateReportBelongsToIncident(report, current);
        Usuario actor = findUserOrThrow(actorEmail);

        long currentCount = citizenReportRepository.countByIncidentId(current.getId());
        if (currentCount <= 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede dejar una incidencia activa sin reportes vinculados");
        }

        Incidencia destination;
        if (targetIncidentPublicId != null) {
            destination = incidenciaRepository.findByPublicId(targetIncidentPublicId)
                    .orElseThrow(() -> new IncidentNotFoundException("Incidencia destino no encontrada: " + targetIncidentPublicId));
            if (destination.getId().equals(current.getId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "La incidencia destino debe ser distinta de la incidencia actual");
            }
            if (destination.getStatus() == EstadoIncidencia.RESOLVED
                    || destination.getStatus() == EstadoIncidencia.CLOSED
                    || destination.getStatus() == EstadoIncidencia.REJECTED) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "La incidencia destino no esta activa");
            }
        } else {
            destination = createIncidentFromReport(report, current);
        }

        report.setIncident(destination);
        report.setReviewStatus(CitizenReportReviewStatus.CONFIRMED);
        CitizenReport saved = citizenReportRepository.save(report);

        incidenciaRepository.decrementReportCount(current.getId());
        incidenciaRepository.incrementReportCount(destination.getId());

        recordAudit(current, actor, String.format(
                "Reporte ciudadano %s desvinculado por operador", reportPublicId));
        recordAudit(destination, actor, String.format(
                "Reporte ciudadano %s vinculado manualmente por operador", reportPublicId));

        evictKpisCacheAfterCommit();

        return citizenReportMapper.toDto(saved);
    }

    /**
     * Recupera las incidencias consolidadas del ciudadano autenticado con unicamente su reporte propio.
     *
     * @param userEmail    Correo del ciudadano.
     * @param statusFilter Filtro opcional por estado o "TODOS".
     * @param page         Numero de pagina base 0.
     * @param size         Tamano de pagina (1-100).
     * @return Pagina de incidencias consolidadas en formato {@link MyIncidentDTO}.
     */
    @Transactional(readOnly = true)
    public PageResponse<MyIncidentDTO> getMyIncidents(String userEmail, String statusFilter, Integer page, Integer size) {
        Usuario citizen = findUserOrThrow(userEmail);
        Pageable pageable = buildPageable(page, size);

        Page<Incidencia> incidents;
        if (statusFilter != null && !statusFilter.trim().isEmpty() && !"TODOS".equalsIgnoreCase(statusFilter.trim())) {
            EstadoIncidencia status;
            try {
                status = EstadoIncidencia.valueOf(statusFilter.trim().toUpperCase());
            } catch (IllegalArgumentException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Estado de incidencia no valido: " + statusFilter);
            }
            incidents = citizenReportRepository.findDistinctIncidentsByReporterIdAndStatus(citizen.getId(), status, pageable);
        } else {
            incidents = citizenReportRepository.findDistinctIncidentsByReporterId(citizen.getId(), pageable);
        }

        List<MyIncidentDTO> content = incidents.getContent().stream()
                .map(incident -> toMyIncident(incident, citizen))
                .toList();
        return new PageResponse<>(content, incidents.getTotalElements(), incidents.getTotalPages(),
                incidents.getNumber(), incidents.getSize());
    }

    /**
     * Construye la vista ciudadana de una incidencia con el reporte propio del usuario.
     *
     * @param incident Incidencia consolidada.
     * @param citizen  Ciudadano autenticado.
     * @return DTO de seguimiento ciudadano.
     */
    private MyIncidentDTO toMyIncident(Incidencia incident, Usuario citizen) {
        List<CitizenReport> own = citizenReportRepository.findByIncidentIdAndReporterId(incident.getId(), citizen.getId());
        CitizenReportDTO myReport = own.isEmpty() ? null : citizenReportMapper.toDto(own.get(0));

        return MyIncidentDTO.builder()
                .id(incident.getPublicId() != null ? incident.getPublicId().toString() : null)
                .title(incident.getTitle())
                .description(incident.getDescription())
                .category(incident.getCategory())
                .status(incident.getStatus())
                .priority(incident.getPriority())
                .latitude(incident.getLatitude())
                .longitude(incident.getLongitude())
                .address(incident.getAddress())
                .district(incident.getDistrict())
                .neighborhood(incident.getNeighborhood())
                .createdAt(incident.getCreatedAt())
                .updatedAt(incident.getUpdatedAt())
                .reportCount(incident.getReportCount() != null ? incident.getReportCount() : 0)
                .myReport(myReport)
                .build();
    }

    /**
     * Crea una nueva incidencia normalizada a partir de los datos de un reporte desvinculado.
     *
     * @param report  Reporte que pasa a ser el origen de la nueva incidencia.
     * @param current Incidencia de la que se desvincula (para heredar la categoria).
     * @return Nueva incidencia persistida.
     */
    private Incidencia createIncidentFromReport(CitizenReport report, Incidencia current) {
        Incidencia incident = new Incidencia();
        String description = report.getDescription() != null ? report.getDescription() : "Reporte ciudadano";
        incident.setTitle(description.length() > 200 ? description.substring(0, 200) : description);
        incident.setDescription(description);
        incident.setCategory(current.getCategory());
        incident.setLatitude(report.getLatitude());
        incident.setLongitude(report.getLongitude());
        incident.setAccuracyMeters(report.getAccuracyMeters());
        incident.setAddress(report.getAddress());
        incident.setDistrict(report.getDistrict());
        incident.setNeighborhood(report.getNeighborhood());
        incident.setCitizen(report.getReporter());
        incident.setStatus(EstadoIncidencia.REPORTED);
        incident.setPriority(PrioridadIncidencia.MEDIUM);
        incident.setReportCount(0);
        incident.setCreatedAt(OffsetDateTime.now());
        incident.setUpdatedAt(OffsetDateTime.now());
        return incidenciaRepository.save(incident);
    }

    /**
     * Localiza un reporte y verifica que pertenezca a la incidencia indicada.
     *
     * @param incidentPublicId UUID publico de la incidencia.
     * @param reportPublicId   UUID publico del reporte.
     * @return Reporte validado.
     */
    private CitizenReport findReportInIncident(UUID incidentPublicId, UUID reportPublicId) {
        Incidencia incident = incidenciaRepository.findByPublicId(incidentPublicId)
                .orElseThrow(() -> new IncidentNotFoundException("Incidencia no encontrada con publicId: " + incidentPublicId));
        CitizenReport report = citizenReportRepository.findByPublicId(reportPublicId)
                .orElseThrow(() -> new IncidentNotFoundException("Reporte no encontrado con publicId: " + reportPublicId));
        validateReportBelongsToIncident(report, incident);
        return report;
    }

    /**
     * Verifica que un reporte este efectivamente vinculado a la incidencia indicada.
     *
     * @param report   Reporte ciudadano.
     * @param incident Incidencia que deberia contenerlo.
     */
    private void validateReportBelongsToIncident(CitizenReport report, Incidencia incident) {
        if (report.getIncident() == null || !incident.getId().equals(report.getIncident().getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El reporte indicado no pertenece a la incidencia");
        }
    }

    /**
     * Registra un evento de auditoria asociado a la incidencia.
     *
     * @param incident Incidencia auditada.
     * @param actor    Usuario responsable.
     * @param reason   Descripcion del evento.
     */
    private void recordAudit(Incidencia incident, Usuario actor, String reason) {
        if (cambiosEstadoRepository == null || incident == null || actor == null) {
            log.info("CitizenReportService AUDIT: {}", reason);
            return;
        }
        String status = incident.getStatus() != null ? incident.getStatus().name() : EstadoIncidencia.REPORTED.name();
        CambiosEstado event = new CambiosEstado(incident, status, status, actor, reason);
        event.setCreatedAt(OffsetDateTime.now());
        cambiosEstadoRepository.save(event);
    }

    /**
     * Construye un {@link Pageable} validado y sin ordenacion (las consultas JPQL ya ordenan).
     *
     * @param page Numero de pagina (por defecto 0).
     * @param size Tamano de pagina (por defecto 10).
     * @return Pageable validado.
     */
    private Pageable buildPageable(Integer page, Integer size) {
        int effectivePage = page != null ? page : 0;
        int effectiveSize = size != null ? size : 10;
        if (effectivePage < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El parametro page debe ser mayor o igual que 0");
        }
        if (effectiveSize < 1 || effectiveSize > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El parametro size debe estar entre 1 y 100");
        }
        return PageRequest.of(effectivePage, effectiveSize);
    }

    /**
     * Busca un usuario por correo o lanza 404.
     *
     * @param email Correo del usuario.
     * @return Usuario encontrado.
     */
    private Usuario findUserOrThrow(String email) {
        if (email == null || email.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no autenticado");
        }
        return userRepository.findByEmail(email.trim().toLowerCase())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
    }
}
