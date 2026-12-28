package org.bulbaseros.service;

import lombok.extern.slf4j.Slf4j;
import org.bulbaseros.dto.IncidentFilterCriteria;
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
import org.bulbaseros.mappers.IncidentMapperV2;
import org.bulbaseros.mappers.OperationalDashboardMapperV2;
import org.bulbaseros.repository.CambiosEstadoRepository;
import org.bulbaseros.repository.DepartamentoRepository;
import org.bulbaseros.repository.IncidenciaRepository;
import org.bulbaseros.repository.MapClusterCellProjection;
import org.bulbaseros.repository.TareasRepository;
import org.bulbaseros.repository.UserRepository;
import org.bulbaseros.service.cache.OperationalDashboardKpisCache;
import org.bulbaseros.service.cache.OperationalDashboardKpisCacheKey;
import org.bulbaseros.specification.IncidentSpecifications;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Servicio de lógica de negocio para el Dashboard Operativo unificado de operadores,
 * administradores y técnicos de mantenimiento en la API v2.
 * <p>
 * Centraliza el cálculo de los seis indicadores generales operativos (KPIs), las agrupaciones
 * geográficas del mapa por área visible, el listado paginado de solo consulta y la obtención
 * del detalle operativo en modo solo lectura, garantizando aislamiento obligatorio por rol
 * ({@link RolUsuario#TECHNICIAN} acotado a sus asignaciones activas) y reutilizando
 * {@link IncidentSpecifications}, {@link AnalyticsService} e {@link IncidentService}.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
@Slf4j
@Service
@Transactional(readOnly = true)
public class OperationalDashboardService {

    private static final int MAP_CLUSTER_THRESHOLD = 50;
    private static final int MAP_MAX_CLUSTER_ZOOM = 19;
    private static final int MAP_MARKERS_HARD_LIMIT = 100;
    private static final int MAP_MAX_GRID_DIVISIONS = 12;
    private static final int MAP_MIN_ZOOM = 0;
    private static final int MAP_MAX_ALLOWED_ZOOM = 22;
    private static final int MAP_DEFAULT_ZOOM = 13;

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 100;
    private static final double SLA_AT_RISK_CONSUMED_RATIO = 0.80;
    private static final long RECENTLY_RESOLVED_DAYS = 7L;

    private static final Set<EstadoIncidencia> ACTIVE_STATUSES = EnumSet.of(
            EstadoIncidencia.REPORTED,
            EstadoIncidencia.VALIDATED,
            EstadoIncidencia.ASSIGNED,
            EstadoIncidencia.IN_PROGRESS,
            EstadoIncidencia.REOPENED
    );

    private static final Set<EstadoIncidencia> ASSIGNED_OR_IN_PROGRESS_STATUSES = EnumSet.of(
            EstadoIncidencia.ASSIGNED,
            EstadoIncidencia.IN_PROGRESS
    );

    private static final Set<EstadoIncidencia> RESOLVED_STATUSES = EnumSet.of(
            EstadoIncidencia.RESOLVED,
            EstadoIncidencia.CLOSED
    );

    private final IncidenciaRepository incidenciaRepository;
    private final CambiosEstadoRepository cambiosEstadoRepository;
    private final TareasRepository tareasRepository;
    private final DepartamentoRepository departamentoRepository;
    private final UserRepository userRepository;
    private final AnalyticsService analyticsService;
    private final IncidentService incidentService;
    private final OperationalDashboardMapperV2 operationalDashboardMapperV2;
    private final IncidentMapperV2 incidentMapperV2;
    private final IncidentMapClusterMapperV2 incidentMapClusterMapperV2;
    private final Clock clock;
    private OperationalDashboardKpisCache operationalDashboardKpisCache;

    /**
     * Constructor principal con inyección de dependencias de Spring utilizando reloj UTC del sistema.
     *
     * @param incidenciaRepository         Repositorio JPA de incidencias urbanas.
     * @param cambiosEstadoRepository      Repositorio JPA de historial de cambios de estado.
     * @param tareasRepository             Repositorio JPA de tareas y asignaciones activas.
     * @param departamentoRepository       Repositorio JPA de departamentos municipales.
     * @param userRepository               Repositorio JPA de usuarios.
     * @param analyticsService             Servicio analítico para reglas de SLA y tiempos de resolución.
     * @param incidentService              Servicio de incidencias para consulta de detalle completo.
     * @param operationalDashboardMapperV2 Mapeador de KPIs operativos.
     * @param incidentMapperV2             Mapeador v2 de incidencias y páginas.
     * @param incidentMapClusterMapperV2   Mapeador v2 de clusters y marcadores del mapa.
     */
    @Autowired
    public OperationalDashboardService(
            IncidenciaRepository incidenciaRepository,
            CambiosEstadoRepository cambiosEstadoRepository,
            TareasRepository tareasRepository,
            DepartamentoRepository departamentoRepository,
            UserRepository userRepository,
            AnalyticsService analyticsService,
            IncidentService incidentService,
            OperationalDashboardMapperV2 operationalDashboardMapperV2,
            IncidentMapperV2 incidentMapperV2,
            IncidentMapClusterMapperV2 incidentMapClusterMapperV2) {
        this(incidenciaRepository, cambiosEstadoRepository, tareasRepository, departamentoRepository,
                userRepository, analyticsService, incidentService, operationalDashboardMapperV2,
                incidentMapperV2, incidentMapClusterMapperV2, Clock.systemUTC());
    }

    /**
     * Constructor con inyección opcional de {@link Clock} para pruebas unitarias deterministas
     * sobre ventanas temporales y evaluación de riesgo SLA.
     *
     * @param incidenciaRepository         Repositorio JPA de incidencias urbanas.
     * @param cambiosEstadoRepository      Repositorio JPA de historial de cambios de estado.
     * @param tareasRepository             Repositorio JPA de tareas y asignaciones activas.
     * @param departamentoRepository       Repositorio JPA de departamentos municipales.
     * @param userRepository               Repositorio JPA de usuarios.
     * @param analyticsService             Servicio analítico para reglas de SLA y tiempos de resolución.
     * @param incidentService              Servicio de incidencias para consulta de detalle completo.
     * @param operationalDashboardMapperV2 Mapeador de KPIs operativos.
     * @param incidentMapperV2             Mapeador v2 de incidencias y páginas.
     * @param incidentMapClusterMapperV2   Mapeador v2 de clusters y marcadores del mapa.
     * @param clock                        Reloj temporal del sistema (si es {@code null}, usa UTC).
     */
    public OperationalDashboardService(
            IncidenciaRepository incidenciaRepository,
            CambiosEstadoRepository cambiosEstadoRepository,
            TareasRepository tareasRepository,
            DepartamentoRepository departamentoRepository,
            UserRepository userRepository,
            AnalyticsService analyticsService,
            IncidentService incidentService,
            OperationalDashboardMapperV2 operationalDashboardMapperV2,
            IncidentMapperV2 incidentMapperV2,
            IncidentMapClusterMapperV2 incidentMapClusterMapperV2,
            Clock clock) {
        this.incidenciaRepository = incidenciaRepository;
        this.cambiosEstadoRepository = cambiosEstadoRepository;
        this.tareasRepository = tareasRepository;
        this.departamentoRepository = departamentoRepository;
        this.userRepository = userRepository;
        this.analyticsService = analyticsService;
        this.incidentService = incidentService;
        this.operationalDashboardMapperV2 = operationalDashboardMapperV2;
        this.incidentMapperV2 = incidentMapperV2;
        this.incidentMapClusterMapperV2 = incidentMapClusterMapperV2;
        this.clock = (clock != null) ? clock : Clock.systemUTC();
    }

    /**
     * Inyecta opcionalmente el componente de caché de KPIs del Dashboard Operativo.
     * <p>
     * Se configura como dependencia opcional mediante setter para mantener retrocompatibilidad
     * total con los constructores públicos existentes usados en pruebas unitarias sin caché.
     * </p>
     *
     * @param operationalDashboardKpisCache Componente de caché de KPIs operativos (puede ser {@code null}).
     */
    @Autowired(required = false)
    public void setOperationalDashboardKpisCache(OperationalDashboardKpisCache operationalDashboardKpisCache) {
        this.operationalDashboardKpisCache = operationalDashboardKpisCache;
    }

    /**
     * Representa el ámbito operativo resuelto para el usuario autenticado.
     *
     * @param technician   {@code true} si el usuario tiene rol {@link RolUsuario#TECHNICIAN}.
     * @param technicianId Identificador numérico del técnico cuando {@code technician} es {@code true}.
     */
    public record CallerScope(boolean technician, Long technicianId) {
    }

    /**
     * Resuelve el ámbito operativo del usuario autenticado a partir de su correo electrónico.
     * <p>
     * Si el usuario posee rol {@link RolUsuario#TECHNICIAN}, fuerza el aislamiento obligatorio
     * a sus incidencias con asignación activa ({@code Tareas.isActive = true}) e ignora filtros
     * de departamento. Para {@link RolUsuario#OPERATOR} y {@link RolUsuario#ADMIN} aplica el ámbito global.
     * Si el correo es vacío o no existe en base de datos, aplica un fallo restrictivo (HTTP 403)
     * para evitar escalar por error a ámbito global.
     * </p>
     *
     * @param userEmail Correo electrónico del usuario autenticado.
     * @return Ámbito operativo {@link CallerScope} resuelto.
     * @throws ResponseStatusException con HTTP 403 si no es posible resolver el usuario autenticado.
     */
    public CallerScope resolveCallerScope(String userEmail) {
        if (userEmail == null || userEmail.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "No se pudo determinar el ámbito operativo del usuario autenticado");
        }
        String normalizedEmail = userEmail.trim();
        Optional<Usuario> userOpt = userRepository.findByEmail(normalizedEmail);
        if (userOpt.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "No se pudo resolver el perfil operativo del usuario autenticado");
        }
        if (userOpt.get().getRole() == RolUsuario.TECHNICIAN) {
            return new CallerScope(true, userOpt.get().getId());
        }
        return new CallerScope(false, null);
    }

    /**
     * Valida la coherencia de un rango temporal de filtrado.
     * <p>
     * Admite rangos completos, abiertos por un extremo ({@code start == null} o {@code end == null})
     * y fechas iguales; rechaza rangos invertidos donde {@code start.isAfter(end)}.
     * </p>
     *
     * @param start Fecha y hora de inicio del filtro (opcional).
     * @param end   Fecha y hora de fin del filtro (opcional).
     * @throws ResponseStatusException con HTTP 400 si {@code start} es posterior a {@code end}.
     */
    public void validateDateRange(OffsetDateTime start, OffsetDateTime end) {
        if (start != null && end != null && start.isAfter(end)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La fecha de inicio no puede ser posterior a la fecha de fin");
        }
    }

    /**
     * Calcula los seis indicadores generales operativos (KPIs) para el conjunto de incidencias
     * coincidente con los filtros activos y el ámbito del usuario autenticado.
     * <p>
     * Valida primero el rango de fechas y resuelve el ámbito operativo ({@link CallerScope})
     * antes de consultar la caché, evitando accesos indebidos ante errores HTTP 400 o 403.
     * Cuando existe {@link OperationalDashboardKpisCache} y no hay texto libre de búsqueda,
     * delega la lectura/almacenamiento en caché mediante una clave canónica normalizada; si hay
     * texto libre no vacío (tras {@code trim()}) o la caché no está disponible, calcula los KPIs
     * directamente sobre el origen de datos.
     * </p>
     * <p>
     * Cuando {@code status == null}, incluye todos los estados en la consulta base para evaluar
     * con precisión {@code recentlyResolved} y {@code slaComplianceRate}. Si {@code status != null},
     * evalúa estrictamente ese estado.
     * </p>
     *
     * @param text                 Texto libre de búsqueda (opcional).
     * @param category             Categoría de incidencia (opcional).
     * @param start                Inicio del rango de creación (opcional).
     * @param end                  Fin del rango de creación (opcional).
     * @param status               Estado explícito de filtrado (opcional).
     * @param district             Distrito municipal (opcional).
     * @param priority             Prioridad técnica (opcional).
     * @param departmentPublicId   UUID público del departamento (opcional, ignorado para {@code TECHNICIAN}).
     * @param unassignedDepartment {@code true} para incidencias sin departamento activo (ignorado para {@code TECHNICIAN}).
     * @param userEmail            Correo del usuario autenticado.
     * @return DTO {@link OperationalDashboardKpisResponseV2} con los seis indicadores calculados.
     * @throws ResponseStatusException con HTTP 400 si el rango de fechas es inválido o HTTP 403 si el usuario no es resoluble.
     */
    public OperationalDashboardKpisResponseV2 getOperationalKpis(
            String text,
            String category,
            OffsetDateTime start,
            OffsetDateTime end,
            EstadoIncidencia status,
            String district,
            PrioridadIncidencia priority,
            UUID departmentPublicId,
            boolean unassignedDepartment,
            String userEmail) {
        validateDateRange(start, end);
        CallerScope scope = resolveCallerScope(userEmail);

        boolean hasFreeText = text != null && !text.trim().isEmpty();
        if (operationalDashboardKpisCache == null || hasFreeText) {
            return computeOperationalKpis(
                    text, category, start, end, status, district, priority,
                    departmentPublicId, unassignedDepartment, scope);
        }

        OperationalDashboardKpisCacheKey key = OperationalDashboardKpisCacheKey.from(
                scope, category, start, end, status, district, priority,
                departmentPublicId, unassignedDepartment);
        return operationalDashboardKpisCache.getOrCompute(key, () -> computeOperationalKpis(
                text, category, start, end, status, district, priority,
                departmentPublicId, unassignedDepartment, scope));
    }

    /**
     * Ejecuta el cálculo efectivo de los seis KPIs operativos sobre el repositorio de incidencias
     * y el historial de cambios de estado para el ámbito ya resuelto.
     *
     * @param text                 Texto libre de búsqueda (opcional).
     * @param category             Categoría de incidencia (opcional).
     * @param start                Inicio del rango de creación (opcional).
     * @param end                  Fin del rango de creación (opcional).
     * @param status               Estado explícito de filtrado (opcional).
     * @param district             Distrito municipal (opcional).
     * @param priority             Prioridad técnica (opcional).
     * @param departmentPublicId   UUID público del departamento (opcional, ignorado para {@code TECHNICIAN}).
     * @param unassignedDepartment {@code true} para incidencias sin departamento activo (ignorado para {@code TECHNICIAN}).
     * @param scope                Ámbito operativo previamente resuelto del usuario autenticado.
     * @return DTO {@link OperationalDashboardKpisResponseV2} con los indicadores calculados.
     */
    private OperationalDashboardKpisResponseV2 computeOperationalKpis(
            String text,
            String category,
            OffsetDateTime start,
            OffsetDateTime end,
            EstadoIncidencia status,
            String district,
            PrioridadIncidencia priority,
            UUID departmentPublicId,
            boolean unassignedDepartment,
            CallerScope scope) {
        OffsetDateTime now = OffsetDateTime.now(clock);

        Optional<Specification<Incidencia>> specOpt = buildOperationalSpec(
                text, category, start, end, status, district, priority,
                departmentPublicId, unassignedDepartment, scope, false);
        if (specOpt.isEmpty()) {
            return emptyKpisResponse(now);
        }

        List<Incidencia> filteredIncidents = incidenciaRepository.findAll(specOpt.get());
        if (filteredIncidents == null || filteredIncidents.isEmpty()) {
            return emptyKpisResponse(now);
        }

        List<Long> resolvedIds = filteredIncidents.stream()
                .filter(i -> i != null && i.getId() != null && isResolvedStatus(i.getStatus()))
                .map(Incidencia::getId)
                .distinct()
                .toList();

        Map<Long, List<CambiosEstado>> statusChangesByIncident = loadStatusChangesByIncident(resolvedIds);

        long activeIncidents = 0L;
        long pendingValidation = 0L;
        long assignedOrInProgress = 0L;
        long criticalOrSlaAtRisk = 0L;
        long recentlyResolved = 0L;
        long operationalFilteredCount = 0L;

        boolean hasDateFilter = (start != null || end != null);
        OffsetDateTime recentThreshold = now.minusDays(RECENTLY_RESOLVED_DAYS);

        for (Incidencia incident : filteredIncidents) {
            if (incident == null) {
                continue;
            }
            EstadoIncidencia incidentStatus = incident.getStatus();
            if (status != null || (incidentStatus != EstadoIncidencia.CLOSED && incidentStatus != EstadoIncidencia.REJECTED)) {
                operationalFilteredCount++;
            }
            if (incidentStatus != null && ACTIVE_STATUSES.contains(incidentStatus)) {
                activeIncidents++;
                if (incidentStatus == EstadoIncidencia.REPORTED) {
                    pendingValidation++;
                }
                if (ASSIGNED_OR_IN_PROGRESS_STATUSES.contains(incidentStatus)) {
                    assignedOrInProgress++;
                }
                if (isCriticalOrSlaAtRisk(incident, now)) {
                    criticalOrSlaAtRisk++;
                }
            } else if (isResolvedStatus(incidentStatus)) {
                if (hasDateFilter) {
                    recentlyResolved++;
                } else {
                    List<CambiosEstado> changes = incident.getId() != null
                            ? statusChangesByIncident.getOrDefault(incident.getId(), Collections.emptyList())
                            : Collections.emptyList();
                    OffsetDateTime resolveTime = analyticsService.findResolutionTime(incident, changes);
                    if (resolveTime != null && !resolveTime.isBefore(recentThreshold)) {
                        recentlyResolved++;
                    }
                }
            }
        }

        AnalyticsService.SlaEvaluationResult slaResult = analyticsService.evaluateSla(
                filteredIncidents, statusChangesByIncident, now);
        long evaluableSlaCount = slaResult.totalCompliant() + slaResult.totalBreached();
        Double slaComplianceRate = (evaluableSlaCount > 0L) ? slaResult.complianceRate() : null;

        return operationalDashboardMapperV2.toKpisResponse(
                activeIncidents,
                pendingValidation,
                assignedOrInProgress,
                criticalOrSlaAtRisk,
                recentlyResolved,
                slaComplianceRate,
                evaluableSlaCount,
                operationalFilteredCount,
                now
        );
    }

    /**
     * Recupera las agrupaciones geográficas o marcadores ligeros del mapa operativo dentro del
     * área visible solicitada, aplicando los filtros activos y el aislamiento por rol.
     * <p>
     * Si {@code status == null}, excluye {@code CLOSED} y {@code REJECTED}. Si se indica un estado
     * explícito (incluidos {@code CLOSED} o {@code REJECTED}), lo consulta directamente.
     * </p>
     *
     * @param minLat               Latitud mínima del área visible.
     * @param maxLat               Latitud máxima del área visible.
     * @param minLng               Longitud mínima del área visible.
     * @param maxLng               Longitud máxima del área visible.
     * @param zoom                 Nivel de zoom del mapa ({@code 0} a {@code 22}, opcional).
     * @param text                 Texto libre de búsqueda (opcional).
     * @param category             Categoría de incidencia (opcional).
     * @param start                Inicio del rango de creación (opcional).
     * @param end                  Fin del rango de creación (opcional).
     * @param status               Estado explícito de filtrado (opcional).
     * @param district             Distrito municipal (opcional).
     * @param priority             Prioridad técnica (opcional).
     * @param departmentPublicId   UUID público del departamento (opcional, ignorado para {@code TECHNICIAN}).
     * @param unassignedDepartment {@code true} para incidencias sin departamento activo (ignorado para {@code TECHNICIAN}).
     * @param userEmail            Correo del usuario autenticado.
     * @return Respuesta unificada {@link IncidentMapClustersResponseV2} con clusters o marcadores.
     * @throws ResponseStatusException con HTTP 400 si las coordenadas, el zoom o las fechas son inválidos.
     */
    public IncidentMapClustersResponseV2 getOperationalMapClusters(
            Double minLat,
            Double maxLat,
            Double minLng,
            Double maxLng,
            Integer zoom,
            String text,
            String category,
            OffsetDateTime start,
            OffsetDateTime end,
            EstadoIncidencia status,
            String district,
            PrioridadIncidencia priority,
            UUID departmentPublicId,
            boolean unassignedDepartment,
            String userEmail) {
        validateMapBbox(minLat, maxLat, minLng, maxLng);
        int resolvedZoom = validateAndResolveZoom(zoom);
        validateDateRange(start, end);

        CallerScope scope = resolveCallerScope(userEmail);
        Optional<Specification<Incidencia>> specOpt = buildOperationalSpec(
                text, category, start, end, status, district, priority,
                departmentPublicId, unassignedDepartment, scope, true);
        if (specOpt.isEmpty()) {
            return emptyMapClustersResponse();
        }

        Specification<Incidencia> spec = IncidentSpecifications.withinBoundingBox(minLat, maxLat, minLng, maxLng)
                .and(specOpt.get());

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
     * Recupera una página de incidencias operativas con ordenación estable por fecha de creación
     * descendente y desempate por identificador, aplicando filtros multicriterio y aislamiento por rol.
     *
     * @param text                 Texto libre de búsqueda (opcional).
     * @param category             Categoría de incidencia (opcional).
     * @param start                Inicio del rango de creación (opcional).
     * @param end                  Fin del rango de creación (opcional).
     * @param status               Estado explícito de filtrado (opcional).
     * @param district             Distrito municipal (opcional).
     * @param priority             Prioridad técnica (opcional).
     * @param departmentPublicId   UUID público del departamento (opcional, ignorado para {@code TECHNICIAN}).
     * @param unassignedDepartment {@code true} para incidencias sin departamento activo (ignorado para {@code TECHNICIAN}).
     * @param userEmail            Correo del usuario autenticado.
     * @param page                 Número de página basado en 0 (por defecto {@code 0}).
     * @param size                 Tamaño de página entre {@code 1} y {@code 100} (por defecto {@code 10}).
     * @return Página {@link PageResponse} de {@link IncidentResponseV2}.
     * @throws ResponseStatusException con HTTP 400 si el rango de fechas o la paginación son inválidos.
     */
    public PageResponse<IncidentResponseV2> getOperationalIncidentsPage(
            String text,
            String category,
            OffsetDateTime start,
            OffsetDateTime end,
            EstadoIncidencia status,
            String district,
            PrioridadIncidencia priority,
            UUID departmentPublicId,
            boolean unassignedDepartment,
            String userEmail,
            Integer page,
            Integer size) {
        validateDateRange(start, end);
        Pageable pageable = buildStablePageable(page, size);

        CallerScope scope = resolveCallerScope(userEmail);
        Optional<Specification<Incidencia>> specOpt = buildOperationalSpec(
                text, category, start, end, status, district, priority,
                departmentPublicId, unassignedDepartment, scope, true);
        if (specOpt.isEmpty()) {
            return new PageResponse<>(List.of(), 0L, 0, pageable.getPageNumber(), pageable.getPageSize());
        }

        Page<Incidencia> resultsPage = incidenciaRepository.findAll(specOpt.get(), pageable);
        return incidentMapperV2.toPageResponse(
                resultsPage,
                loadActiveAssignmentsByIncident(resultsPage.getContent()),
                loadCitizensById(resultsPage.getContent())
        );
    }

    /**
     * Recupera el detalle completo de una incidencia para el Dashboard Operativo en modo solo lectura,
     * verificando el aislamiento obligatorio para usuarios con rol {@link RolUsuario#TECHNICIAN}.
     *
     * @param publicId  Identificador público UUID de la incidencia.
     * @param userEmail Correo electrónico del usuario autenticado.
     * @return DTO completo {@link IncidentResponseV2} con activos urbanos, contexto externo y asignaciones.
     * @throws ResponseStatusException con HTTP 400 si {@code publicId} es nulo, HTTP 404 si no existe,
     *                                 o HTTP 403 si el técnico no tiene asignación activa sobre ella.
     */
    public IncidentResponseV2 getOperationalIncidentDetail(UUID publicId, String userEmail) {
        if (publicId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El identificador público de la incidencia es obligatorio");
        }

        Incidencia incident = incidenciaRepository.findByPublicId(publicId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Incidencia no encontrada con publicId: " + publicId));

        CallerScope scope = resolveCallerScope(userEmail);
        if (scope.technician()) {
            boolean hasActiveAssignment = tareasRepository.existsByIncidentIdAndTechnicianIdAndIsActiveTrue(
                    incident.getId(), scope.technicianId());
            if (!hasActiveAssignment) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Acceso denegado: la incidencia no tiene una asignación activa para este técnico");
            }
        }

        return incidentService.getIncidentByPublicId(publicId);
    }

    /**
     * Construye la especificación JPA operativa combinando los criterios activos, el ámbito del técnico
     * cuando corresponda y la exclusión por defecto de estados finales cuando {@code status == null}.
     *
     * @return {@link Optional} vacío si el departamento solicitado no existe (para roles globales);
     *         en caso contrario, la {@link Specification} lista para consultar.
     */
    private Optional<Specification<Incidencia>> buildOperationalSpec(
            String text,
            String category,
            OffsetDateTime start,
            OffsetDateTime end,
            EstadoIncidencia status,
            String district,
            PrioridadIncidencia priority,
            UUID departmentPublicId,
            boolean unassignedDepartment,
            CallerScope scope,
            boolean excludeClosedAndRejectedWhenNoStatus) {

        Long resolvedDepartmentId = null;
        boolean effectiveUnassignedDepartment = false;

        if (!scope.technician()) {
            effectiveUnassignedDepartment = unassignedDepartment;
            if (departmentPublicId != null) {
                Optional<Departamento> departmentOpt = departamentoRepository.findByPublicId(departmentPublicId);
                if (departmentOpt.isEmpty()) {
                    return Optional.empty();
                }
                resolvedDepartmentId = departmentOpt.get().getId();
            }
        }

        IncidentFilterCriteria criteria = new IncidentFilterCriteria(
                text,
                category,
                start,
                end,
                status,
                district,
                priority,
                resolvedDepartmentId,
                effectiveUnassignedDepartment,
                true
        );

        Specification<Incidencia> spec = IncidentSpecifications.build(criteria);
        if (excludeClosedAndRejectedWhenNoStatus && status == null) {
            spec = spec.and(IncidentSpecifications.isActiveOperationalStatus());
        }
        if (scope.technician()) {
            spec = spec.and(IncidentSpecifications.hasAssignedTechnician(scope.technicianId()));
        }
        return Optional.of(spec);
    }

    private boolean isResolvedStatus(EstadoIncidencia status) {
        return status != null && RESOLVED_STATUSES.contains(status);
    }

    private boolean isCriticalOrSlaAtRisk(Incidencia incident, OffsetDateTime now) {
        if (incident.getPriority() == PrioridadIncidencia.CRITICAL) {
            return true;
        }
        if (incident.getCreatedAt() == null) {
            return false;
        }
        double threshold = analyticsService.getSlaThresholdHours(incident.getPriority());
        double elapsedHours = Math.max(0.0, Duration.between(incident.getCreatedAt(), now).toSeconds() / 3600.0);
        // Más del 80% consumido (< 20% restante) incluye también las ya vencidas (> 100%).
        return elapsedHours > (threshold * SLA_AT_RISK_CONSUMED_RATIO);
    }

    private Map<Long, List<CambiosEstado>> loadStatusChangesByIncident(List<Long> resolvedIds) {
        if (resolvedIds == null || resolvedIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<CambiosEstado> changes = cambiosEstadoRepository.findByIncidentIdInOrderByCreatedAtAsc(resolvedIds);
        if (changes == null || changes.isEmpty()) {
            return Collections.emptyMap();
        }
        return changes.stream()
                .filter(c -> c != null && c.getIncident() != null && c.getIncident().getId() != null)
                .collect(Collectors.groupingBy(c -> c.getIncident().getId()));
    }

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

    private int validateAndResolveZoom(Integer zoom) {
        int resolvedZoom = zoom != null ? zoom : MAP_DEFAULT_ZOOM;
        if (resolvedZoom < MAP_MIN_ZOOM || resolvedZoom > MAP_MAX_ALLOWED_ZOOM) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El parametro zoom debe estar entre 0 y 22");
        }
        return resolvedZoom;
    }

    private Pageable buildStablePageable(Integer page, Integer size) {
        int effectivePage = page != null ? page : 0;
        int effectiveSize = size != null ? size : DEFAULT_PAGE_SIZE;
        if (effectivePage < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El parametro page debe ser mayor o igual que 0");
        }
        if (effectiveSize < 1 || effectiveSize > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El parametro size debe estar entre 1 y 100");
        }
        return PageRequest.of(effectivePage, effectiveSize, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
    }

    private OperationalDashboardKpisResponseV2 emptyKpisResponse(OffsetDateTime generatedAt) {
        return operationalDashboardMapperV2.toKpisResponse(
                0L, 0L, 0L, 0L, 0L, null, 0L, 0L, generatedAt);
    }

    private IncidentMapClustersResponseV2 emptyMapClustersResponse() {
        return IncidentMapClustersResponseV2.builder()
                .mode("MARKERS")
                .totalElements(0L)
                .clusters(Collections.emptyList())
                .incidents(Collections.emptyList())
                .truncated(false)
                .build();
    }
}
