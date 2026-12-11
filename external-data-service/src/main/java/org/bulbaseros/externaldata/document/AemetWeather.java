package org.bulbaseros.externaldata.document;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Predicción meteorológica de AEMET de un municipio, en la colección {@code aemet_weather}.
 *
 * <p>Se mantiene un único documento por municipio: la ingesta hace upsert por
 * {@code municipalityCode} y conserva siempre la última predicción válida.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "aemet_weather")
public class AemetWeather {

    /** Identificador interno generado por MongoDB. */
    @Id
    private String id;

    /** Código INE del municipio (Málaga: 29067). */
    @Indexed(name = "municipality_code_unique", unique = true)
    private String municipalityCode;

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
