package org.bulbaseros.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.bulbaseros.entity.CitizenReportReviewStatus;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * DTO con la vista completa de un reporte ciudadano para operadores.
 * <p>
 * Incluye autor, descripcion, coordenadas, fecha, estado de revision y evidencias.
 * No debe usarse en las vistas ciudadanas para no exponer datos de terceros.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CitizenReportDTO {

    /** Identificador publico (UUID) del reporte. */
    private String id;

    /** Identificador publico (UUID) de la incidencia normalizada asociada. */
    private String incidentId;

    /** Identificador publico (UUID) del ciudadano autor. */
    private String reporterId;

    /** Nombre completo del ciudadano autor. */
    private String reporterName;

    /** Descripcion aportada en el reporte. */
    private String description;

    /** Latitud capturada en el reporte. */
    private Double latitude;

    /** Longitud capturada en el reporte. */
    private Double longitude;

    /** Direccion postal del reporte. */
    private String address;

    /** Distrito municipal del reporte. */
    private String district;

    /** Barrio del reporte. */
    private String neighborhood;

    /** Fecha de registro del reporte. */
    private OffsetDateTime createdAt;

    /** Estado de revision de la unificacion. */
    private CitizenReportReviewStatus reviewStatus;

    /** Evidencias fotograficas propias del reporte. */
    private List<AttachmentResponse> attachments;
}
