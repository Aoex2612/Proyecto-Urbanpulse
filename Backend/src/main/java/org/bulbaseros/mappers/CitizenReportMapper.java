package org.bulbaseros.mappers;

import org.bulbaseros.dto.AttachmentResponse;
import org.bulbaseros.dto.CitizenReportDTO;
import org.bulbaseros.entity.ArchivoAdjunto;
import org.bulbaseros.entity.CitizenReport;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.repository.ArchivoAdjuntoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/**
 * Mapeador de componentes Spring para la conversion entre {@link CitizenReport} y {@link CitizenReportDTO}.
 * <p>
 * Resuelve las evidencias propias del reporte y expone unicamente identificadores publicos (UUID)
 * de la incidencia y del autor.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Component
public class CitizenReportMapper {

    private final ArchivoAdjuntoRepository archivoAdjuntoRepository;
    private final AttachmentMapper attachmentMapper;

    /**
     * Constructor por defecto para pruebas desacopladas sin persistencia.
     */
    public CitizenReportMapper() {
        this(null, new AttachmentMapper());
    }

    /**
     * Constructor principal con inyeccion de dependencias.
     *
     * @param archivoAdjuntoRepository Repositorio de evidencias multimedia.
     * @param attachmentMapper         Mapeador de adjuntos a DTO.
     */
    @Autowired
    public CitizenReportMapper(@Autowired(required = false) ArchivoAdjuntoRepository archivoAdjuntoRepository,
                               @Autowired(required = false) AttachmentMapper attachmentMapper) {
        this.archivoAdjuntoRepository = archivoAdjuntoRepository;
        this.attachmentMapper = attachmentMapper != null ? attachmentMapper : new AttachmentMapper();
    }

    /**
     * Convierte una entidad {@link CitizenReport} en su DTO completo.
     *
     * @param entity Reporte de origen, o {@code null}.
     * @return DTO mapeado o {@code null} si la entidad es nula.
     */
    public CitizenReportDTO toDto(CitizenReport entity) {
        if (entity == null) {
            return null;
        }

        Incidencia incident = entity.getIncident();
        Usuario reporter = entity.getReporter();

        return CitizenReportDTO.builder()
                .id(entity.getPublicId() != null ? entity.getPublicId().toString() : null)
                .incidentId(incident != null && incident.getPublicId() != null ? incident.getPublicId().toString() : null)
                .reporterId(reporter != null && reporter.getPublicId() != null ? reporter.getPublicId().toString() : null)
                .reporterName(reporter != null ? reporter.getFullName() : null)
                .description(entity.getDescription())
                .latitude(entity.getLatitude())
                .longitude(entity.getLongitude())
                .address(entity.getAddress())
                .district(entity.getDistrict())
                .neighborhood(entity.getNeighborhood())
                .createdAt(entity.getCreatedAt())
                .reviewStatus(entity.getReviewStatus())
                .attachments(loadAttachments(entity.getId()))
                .build();
    }

    /**
     * Carga las evidencias fotograficas asociadas al reporte.
     *
     * @param reportId Identificador interno del reporte.
     * @return Lista de adjuntos, vacia si no hay repositorio o evidencias.
     */
    private List<AttachmentResponse> loadAttachments(Long reportId) {
        if (archivoAdjuntoRepository == null || reportId == null) {
            return Collections.emptyList();
        }
        List<ArchivoAdjunto> attachments = archivoAdjuntoRepository.findByCitizenReportIdOrderByUploadedAtAsc(reportId);
        return attachmentMapper.toDtoList(attachments);
    }

    /**
     * Convierte un listado de reportes en sus DTOs.
     *
     * @param entities Reportes de origen.
     * @return Lista de DTOs en el mismo orden.
     */
    public List<CitizenReportDTO> toDtoList(List<CitizenReport> entities) {
        if (entities == null || entities.isEmpty()) {
            return Collections.emptyList();
        }
        return entities.stream().map(this::toDto).toList();
    }
}
