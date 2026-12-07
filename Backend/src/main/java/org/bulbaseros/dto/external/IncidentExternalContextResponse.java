package org.bulbaseros.dto.external;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Contexto externo enriquecido de una incidencia concreta.
 *
 * <p>Combina la meteorologia de AEMET y las paradas de EMT recibidas del
 * microservicio de datos externos con la resolucion territorial (distrito y
 * barrio) obtenida bajo demanda. Ante cualquier fallo los bloques afectados se
 * degradan a {@code null} o a listas vacias (RF-10).</p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IncidentExternalContextResponse {

    /** Meteorologia de AEMET; {@code null} si no esta disponible. */
    private WeatherSnapshot weather;

    /** Paradas de EMT cercanas; bloque vacio si no hay datos. */
    private EmtBlock emt;

    /** Distrito municipal resuelto bajo demanda; {@code null} si no se pudo resolver. */
    private String district;

    /** Barrio resuelto bajo demanda; {@code null} si no se pudo resolver. */
    private String neighborhood;
}
