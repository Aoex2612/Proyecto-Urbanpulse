package org.bulbaseros.externaldata.dto;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Bloque meteorológico de AEMET expuesto por el microservicio.
 *
 * <p>Refleja la última predicción almacenada del municipio, sin aplicar umbral de
 * frescura (RF-9).</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WeatherResponse {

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
