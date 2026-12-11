package org.bulbaseros.externaldata.dto;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Bloque de paradas de EMT cercanas.
 *
 * <p>Queda vacío cuando no hay llegadas frescas que servir (RF-8).</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmtBlockResponse {

    /** Paradas cercanas ordenadas por distancia ascendente. */
    private List<EmtStopResponse> stops;
}
