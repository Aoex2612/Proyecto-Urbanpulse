package org.bulbaseros.dto;

import lombok.Data;

import java.util.UUID;

/**
 * DTO de solicitud para desvincular un reporte ciudadano de su incidencia normalizada.
 * <p>
 * Si {@code targetIncidentId} informa de otra incidencia activa, el reporte se mueve a ella;
 * en caso contrario se crea una nueva incidencia normalizada independiente.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Data
public class UnlinkReportRequest {

    /** Identificador publico de la incidencia destino (opcional). */
    private UUID targetIncidentId;
}
