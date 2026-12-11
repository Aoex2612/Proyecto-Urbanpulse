package org.bulbaseros.externaldata.document;

import java.time.Instant;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexType;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexed;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Parada de autobús de EMT Málaga almacenada en la colección {@code emt_stops}.
 *
 * <p>La ubicación se guarda como punto GeoJSON con índice {@code 2dsphere} para
 * resolver consultas de proximidad por radio.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "emt_stops")
public class EmtStop {

    /** Identificador interno generado por MongoDB. */
    @Id
    private String id;

    /** Código oficial de la parada de EMT. */
    @Indexed(name = "stop_code_unique", unique = true)
    private String stopCode;

    /** Nombre de la parada. */
    private String name;

    /** Coordenadas de la parada como punto GeoJSON. */
    @GeoSpatialIndexed(name = "location_2dsphere", type = GeoSpatialIndexType.GEO_2DSPHERE)
    private GeoJsonPoint location;

    /** Líneas de autobús que operan en la parada. */
    private List<String> lines;

    /** Marca temporal UTC de la última actualización del documento. */
    private Instant fetchedAt;
}
