package org.bulbaseros.externaldata.repository;

import java.time.Instant;
import java.util.List;
import org.bulbaseros.externaldata.document.EmtArrival;
import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * Repositorio de tiempos de llegada de EMT.
 */
public interface EmtArrivalRepository extends MongoRepository<EmtArrival, String> {

    /**
     * Devuelve las llegadas de una parada, de la más reciente a la más antigua.
     *
     * @param stopCode código de la parada
     * @return llegadas ordenadas por {@code observedAt} descendente
     */
    List<EmtArrival> findByStopCodeOrderByObservedAtDesc(String stopCode);

    /**
     * Elimina las llegadas de una parada antes de reemplazarlas por una nueva
     * descarga correcta.
     *
     * @param stopCode código de la parada
     * @return número de documentos borrados
     */
    long deleteByStopCode(String stopCode);

    /**
     * Elimina las llegadas observadas antes del instante indicado.
     *
     * @param threshold instante de corte
     * @return número de documentos borrados
     */
    long deleteByObservedAtBefore(Instant threshold);
}
