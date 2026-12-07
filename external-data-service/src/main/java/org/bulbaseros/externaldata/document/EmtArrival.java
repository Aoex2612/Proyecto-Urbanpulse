package org.bulbaseros.externaldata.document;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Tiempo de llegada de una línea a una parada de EMT, en la colección {@code emt_arrivals}.
 *
 * <p>Incluye un índice compuesto {@code (stopCode, observedAt)} para las consultas por
 * parada y un índice TTL sobre {@code observedAt} que elimina los datos de más de 1 hora.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "emt_arrivals")
@CompoundIndex(name = "stop_observed", def = "{'stopCode': 1, 'observedAt': 1}")
public class EmtArrival {

    /** Identificador interno generado por MongoDB. */
    @Id
    private String id;

    /** Código de la parada a la que llega el autobús. */
    private String stopCode;

    /** Línea de autobús. */
    private String line;

    /** Destino de la línea. */
    private String destination;

    /** Minutos estimados hasta la llegada. */
    private Integer minutes;

    /** Marca temporal UTC del momento de la observación. */
    @Indexed(name = "observed_at_ttl", expireAfter = "1h")
    private Instant observedAt;
}
