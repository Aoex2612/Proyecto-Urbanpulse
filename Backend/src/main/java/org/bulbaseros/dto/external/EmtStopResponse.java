package org.bulbaseros.dto.external;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Parada de EMT cercana con su distancia y sus llegadas frescas.
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmtStopResponse {

    /** Código oficial de la parada. */
    private String stopCode;

    /** Nombre de la parada. */
    private String name;

    /** Líneas de autobús que operan en la parada. */
    private List<String> lines;

    /** Distancia en metros desde las coordenadas consultadas. */
    private double distanceMeters;

    /** Llegadas vigentes de la parada. */
    private List<EmtArrivalResponse> arrivals;
}
