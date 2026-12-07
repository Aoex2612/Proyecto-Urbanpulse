package org.bulbaseros.dto.external;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Bloque de paradas de EMT cercanas recibido desde el microservicio.
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmtBlock {

    /** Paradas cercanas ordenadas por distancia ascendente. */
    private List<EmtStopResponse> stops;
}
