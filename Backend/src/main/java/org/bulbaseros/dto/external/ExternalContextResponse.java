package org.bulbaseros.dto.external;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Respuesta de contexto externo devuelta por el microservicio de datos externos.
 *
 * <p>Replica el contrato JSON de {@code GET /api/v1/context}: meteorología de
 * AEMET y paradas de EMT cercanas.</p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExternalContextResponse {

    /** Última predicción meteorológica almacenada; puede ser {@code null}. */
    private WeatherSnapshot weather;

    /** Bloque de paradas de EMT cercanas; vacío si no hay datos frescos. */
    private EmtBlock emt;
}
