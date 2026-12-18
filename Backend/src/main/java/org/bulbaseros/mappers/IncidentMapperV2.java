package org.bulbaseros.mappers;

import org.bulbaseros.dto.PageResponse;
import org.bulbaseros.dto.v2.IncidentResponseV2;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.Tareas;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.repository.TareasRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Mapeador de componentes Spring para la conversion entre entidades {@link Incidencia}
 * y DTOs {@link IncidentResponseV2} en la API v2.
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
@Component
public class IncidentMapperV2 {

    private final TareasRepository tareasRepository;
    private final AssignmentMapperV2 assignmentMapperV2;

    public IncidentMapperV2() {
        this(null, null);
    }

    @Autowired
    public IncidentMapperV2(@Autowired(required = false) TareasRepository tareasRepository,
                            @Autowired(required = false) AssignmentMapperV2 assignmentMapperV2) {
        this.tareasRepository = tareasRepository;
        this.assignmentMapperV2 = assignmentMapperV2;
    }

    /**
     * Convierte una unica incidencia en DTO resolviendo sus asignaciones activas bajo demanda.
     * <p>
     * Se reserva para consultas de detalle: en los listados se usa la sobrecarga que recibe las
     * asignaciones precargadas para no generar una consulta por incidencia (N+1).
     * </p>
     *
     * @param entity Incidencia a convertir.
     * @return DTO v2 de la incidencia, o {@code null} si la entidad es nula.
     */
    public IncidentResponseV2 toDto(Incidencia entity) {
        return toDto(entity, null, null);
    }

    /**
     * Convierte una incidencia en DTO usando, si se proporcionan, las asignaciones activas ya cargadas.
     *
     * @param entity      Incidencia a convertir.
     * @param activeTasks Asignaciones activas precargadas, o {@code null} para resolverlas bajo demanda.
     * @return DTO v2 de la incidencia, o {@code null} si la entidad es nula.
     */
    public IncidentResponseV2 toDto(Incidencia entity, List<Tareas> activeTasks) {
        return toDto(entity, activeTasks, null);
    }

    /**
     * Convierte una incidencia en DTO con asignaciones y ciudadanos precargados por lote.
     * <p>
     * Cuando se entrega un mapa de ciudadanos (incluso vacio) no se accede a los campos de la
     * relacion lazy {@code citizen}: solo se consulta su identificador, que no inicializa el
     * proxy de Hibernate. Es la ruta obligatoria para listados y paginas (RF-18, RNF-5).
     * Con el mapa a {@code null} se mantiene la resolucion bajo demanda de la ficha de detalle.
     * </p>
     *
     * @param entity         Incidencia a convertir.
     * @param activeTasks    Asignaciones activas precargadas, o {@code null} para resolverlas bajo demanda.
     * @param citizensById   Ciudadanos precargados por identificador numerico, o {@code null} en el detalle.
     * @return DTO v2 de la incidencia, o {@code null} si la entidad es nula.
     */
    public IncidentResponseV2 toDto(Incidencia entity, List<Tareas> activeTasks,
                                    Map<Long, Usuario> citizensById) {
        if (entity == null) {
            return null;
        }

        Usuario citizen = resolveCitizen(entity, citizensById);
        String id = entity.getPublicId() != null ? entity.getPublicId().toString() : null;
        String citizenId = (citizen != null && citizen.getPublicId() != null)
                ? citizen.getPublicId().toString() : null;
        String citizenName = citizen != null ? citizen.getFullName() : null;
        String citizenEmail = citizen != null ? citizen.getEmail() : null;

        IncidentResponseV2 dto = IncidentResponseV2.builder()
                .id(id)
                .title(entity.getTitle())
                .description(entity.getDescription())
                .category(entity.getCategory())
                .latitude(entity.getLatitude())
                .longitude(entity.getLongitude())
                .accuracyMeters(entity.getAccuracyMeters())
                .address(entity.getAddress())
                .district(entity.getDistrict())
                .neighborhood(entity.getNeighborhood())
                .status(entity.getStatus())
                .priority(entity.getPriority())
                .priorityReason(entity.getPriorityReason())
                .reportCount(entity.getReportCount() != null ? entity.getReportCount() : 0)
                .citizenId(citizenId)
                .citizenName(citizenName)
                .citizenEmail(citizenEmail)
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .urbanAssets(Collections.emptyList())
                .urbanContext(Collections.emptyList())
                .activeAssignments(Collections.emptyList())
                .build();

        List<Tareas> resolvedTasks = activeTasks;
        if (resolvedTasks == null && tareasRepository != null && assignmentMapperV2 != null && entity.getPublicId() != null) {
            resolvedTasks = tareasRepository.findByIncidentPublicIdAndIsActiveTrue(entity.getPublicId());
        }
        if (assignmentMapperV2 != null) {
            dto.setActiveAssignments(assignmentMapperV2.toDtoList(
                    resolvedTasks != null ? resolvedTasks : Collections.emptyList()));
        }

        return dto;
    }

    /**
     * Resuelve el ciudadano de una incidencia sin inicializar la relacion lazy en los listados.
     *
     * @param entity       Incidencia cuyo ciudadano se necesita.
     * @param citizensById Ciudadanos precargados por identificador, o {@code null} en el detalle.
     * @return Ciudadano resuelto, o {@code null} si no hay relacion o no esta en el mapa.
     */
    private Usuario resolveCitizen(Incidencia entity, Map<Long, Usuario> citizensById) {
        Usuario related = entity.getCitizen();
        if (related == null) {
            return null;
        }
        if (citizensById == null) {
            return related;
        }
        Long citizenId = related.getId();
        return citizenId != null ? citizensById.get(citizenId) : null;
    }

    public List<IncidentResponseV2> toDtoList(List<Incidencia> entities) {
        if (entities == null || entities.isEmpty()) {
            return Collections.emptyList();
        }
        return entities.stream().map(this::toDto).collect(Collectors.toList());
    }

    /**
     * Convierte un listado de incidencias usando las asignaciones activas precargadas por lote.
     * <p>
     * Las incidencias sin entrada en el mapa reciben una lista vacia, de modo que el mapper no
     * consulte el repositorio por elemento. Es la ruta obligatoria para listados completos y paginados.
     * </p>
     *
     * @param entities         Incidencias a convertir.
     * @param tasksByIncidentId Asignaciones activas agrupadas por identificador numerico de incidencia.
     * @return Lista de DTOs v2 en el mismo orden que las entidades de entrada.
     */
    public List<IncidentResponseV2> toDtoList(List<Incidencia> entities,
                                              Map<Long, List<Tareas>> tasksByIncidentId) {
        return toDtoList(entities, tasksByIncidentId, null);
    }

    /**
     * Convierte un listado con asignaciones y ciudadanos precargados por lote.
     *
     * @param entities          Incidencias a convertir.
     * @param tasksByIncidentId Asignaciones activas agrupadas por identificador numerico de incidencia.
     * @param citizensById      Ciudadanos agrupados por identificador numerico, o {@code null} en el detalle.
     * @return Lista de DTOs v2 en el mismo orden que las entidades de entrada.
     */
    public List<IncidentResponseV2> toDtoList(List<Incidencia> entities,
                                              Map<Long, List<Tareas>> tasksByIncidentId,
                                              Map<Long, Usuario> citizensById) {
        if (entities == null || entities.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Long, List<Tareas>> safeTasks = tasksByIncidentId != null ? tasksByIncidentId : Collections.emptyMap();
        return entities.stream()
                .map(entity -> toDto(entity, entity != null
                        ? safeTasks.getOrDefault(entity.getId(), Collections.emptyList())
                        : null, citizensById))
                .collect(Collectors.toList());
    }

    public PageResponse<IncidentResponseV2> toPageResponse(Page<Incidencia> page) {
        if (page == null) {
            return new PageResponse<>(Collections.emptyList(), 0, 0, 0, 0);
        }
        List<IncidentResponseV2> content = toDtoList(page.getContent());
        return new PageResponse<>(content, page.getTotalElements(), page.getTotalPages(), page.getNumber(), page.getSize());
    }

    /**
     * Convierte una pagina de incidencias usando las asignaciones activas precargadas por lote.
     *
     * @param page               Pagina de entidades a convertir.
     * @param tasksByIncidentId  Asignaciones activas agrupadas por identificador numerico de incidencia.
     * @return Respuesta paginada con el contrato canonico {@code content/totalElements/totalPages/page/size}.
     */
    public PageResponse<IncidentResponseV2> toPageResponse(Page<Incidencia> page,
                                                           Map<Long, List<Tareas>> tasksByIncidentId) {
        return toPageResponse(page, tasksByIncidentId, null);
    }

    /**
     * Convierte una pagina con asignaciones y ciudadanos precargados por lote.
     *
     * @param page              Pagina de entidades a convertir.
     * @param tasksByIncidentId Asignaciones activas agrupadas por identificador numerico de incidencia.
     * @param citizensById      Ciudadanos agrupados por identificador numerico, o {@code null} en el detalle.
     * @return Respuesta paginada con el contrato canonico {@code content/totalElements/totalPages/page/size}.
     */
    public PageResponse<IncidentResponseV2> toPageResponse(Page<Incidencia> page,
                                                           Map<Long, List<Tareas>> tasksByIncidentId,
                                                           Map<Long, Usuario> citizensById) {
        if (page == null) {
            return new PageResponse<>(Collections.emptyList(), 0, 0, 0, 0);
        }
        List<IncidentResponseV2> content = toDtoList(page.getContent(), tasksByIncidentId, citizensById);
        return new PageResponse<>(content, page.getTotalElements(), page.getTotalPages(), page.getNumber(), page.getSize());
    }
}
