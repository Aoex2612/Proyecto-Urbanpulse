package org.bulbaseros.dto.external;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Bloque meteorológico de AEMET recibido desde el microservicio de datos externos.
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WeatherSnapshot {

    /** Temperatura en grados Celsius. */
    private Double temperature;

    /** Precipitación en milímetros. */
    private Double precipitation;

    /** Velocidad del viento en km/h. */
    private Double windSpeed;

    /** Estado del cielo descrito por AEMET. */
    private String skyState;

    /** Marca temporal UTC de la observación. */
    private Instant observedAt;
}
