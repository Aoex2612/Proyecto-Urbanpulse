package org.bulbaseros.dto.external;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Tiempo de llegada de una línea a una parada de EMT.
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmtArrivalResponse {

    /** Línea de autobús. */
    private String line;

    /** Destino de la línea. */
    private String destination;

    /** Minutos estimados hasta la llegada. */
    private Integer minutes;

    /** Marca temporal UTC del momento de la observación. */
    private Instant observedAt;
}
