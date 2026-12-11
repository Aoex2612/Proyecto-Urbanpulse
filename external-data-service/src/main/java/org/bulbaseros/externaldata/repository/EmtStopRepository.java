package org.bulbaseros.externaldata.repository;

import java.util.List;
import java.util.Optional;
import org.bulbaseros.externaldata.document.EmtStop;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.Point;
import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * Repositorio de paradas de EMT.
 *
 * <p>Las consultas {@code findByLocationNear} usan el índice {@code 2dsphere} de
 * {@code location} y MongoDB las devuelve ordenadas de menor a mayor distancia.</p>
 */
public interface EmtStopRepository extends MongoRepository<EmtStop, String> {

    /**
     * Busca paradas dentro de un radio alrededor de un punto, ordenadas por distancia.
     *
     * @param point punto de referencia (longitud, latitud)
     * @param distance radio máximo de búsqueda
     * @return paradas encontradas ordenadas por proximidad
     */
    List<EmtStop> findByLocationNear(Point point, Distance distance);

    /**
     * Busca paradas dentro de un radio de forma paginada.
     *
     * @param point punto de referencia (longitud, latitud)
     * @param distance radio máximo de búsqueda
     * @param pageable paginación solicitada
     * @return página de paradas
     */
    Page<EmtStop> findByLocationNear(Point point, Distance distance, Pageable pageable);

    /**
     * Busca una parada por su código oficial.
     *
     * @param stopCode código de la parada
     * @return la parada si existe
     */
    Optional<EmtStop> findByStopCode(String stopCode);
}
