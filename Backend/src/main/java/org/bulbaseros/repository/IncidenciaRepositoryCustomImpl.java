package org.bulbaseros.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Implementacion personalizada del repositorio de incidencias basada en JPA Criteria API
 * para calcular agrupaciones geograficas por cuadricula en servidor.
 * <p>
 * Utiliza la funcion estandar {@code FLOOR} sobre las coordenadas {@code Double} de
 * {@link Incidencia} para mantener compatibilidad completa entre PostgreSQL 16 y H2,
 * reutilizando cualquier {@link Specification} de filtrado y control de acceso sin duplicar logica.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Repository
public class IncidenciaRepositoryCustomImpl implements IncidenciaRepositoryCustom {

    private static final int PRIORITY_RANK_CRITICAL = 4;
    private static final int PRIORITY_RANK_HIGH = 3;
    private static final int PRIORITY_RANK_MEDIUM = 2;
    private static final int PRIORITY_RANK_LOW = 1;

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * {@inheritDoc}
     */
    @Override
    public List<MapClusterCellProjection> findMapClusters(
            Specification<Incidencia> spec,
            double cellLatSize,
            double cellLngSize) {
        if (!Double.isFinite(cellLatSize) || cellLatSize <= 0.0
                || !Double.isFinite(cellLngSize) || cellLngSize <= 0.0) {
            throw new IllegalArgumentException(
                    "Los tamanos de celda cellLatSize y cellLngSize deben ser finitos y mayores que cero");
        }

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<Incidencia> root = query.from(Incidencia.class);

        if (spec != null) {
            Predicate predicate = spec.toPredicate(root, query, cb);
            if (predicate != null) {
                query.where(predicate);
            }
        }

        Expression<Double> latBucket = cb.function(
                "floor",
                Double.class,
                cb.quot(root.get("latitude"), cellLatSize)
        );
        Expression<Double> lngBucket = cb.function(
                "floor",
                Double.class,
                cb.quot(root.get("longitude"), cellLngSize)
        );

        Expression<Integer> priorityRank = cb.<PrioridadIncidencia, Integer>selectCase(root.get("priority"))
                .when(PrioridadIncidencia.CRITICAL, PRIORITY_RANK_CRITICAL)
                .when(PrioridadIncidencia.HIGH, PRIORITY_RANK_HIGH)
                .when(PrioridadIncidencia.MEDIUM, PRIORITY_RANK_MEDIUM)
                .when(PrioridadIncidencia.LOW, PRIORITY_RANK_LOW)
                .otherwise(PRIORITY_RANK_MEDIUM);

        query.multiselect(
                cb.count(root).alias("count"),
                cb.avg(root.get("latitude")).alias("avgLat"),
                cb.avg(root.get("longitude")).alias("avgLng"),
                cb.min(root.get("latitude")).alias("minLat"),
                cb.max(root.get("latitude")).alias("maxLat"),
                cb.min(root.get("longitude")).alias("minLng"),
                cb.max(root.get("longitude")).alias("maxLng"),
                cb.max(priorityRank).alias("maxPriorityRank"),
                cb.min(root.get("id")).alias("singleIncidentId")
        );

        query.groupBy(latBucket, lngBucket);

        List<Tuple> tuples = entityManager.createQuery(query).getResultList();
        return tuples.stream()
                .map(this::toProjection)
                .toList();
    }

    /**
     * Convierte una tupla agregada de JPA Criteria en {@link MapClusterCellProjection},
     * normalizando todos los tipos numericos mediante {@link Number}.
     *
     * @param tuple Tupla resultante de la consulta agrupada.
     * @return Proyeccion de celda normalizada.
     */
    private MapClusterCellProjection toProjection(Tuple tuple) {
        long count = tuple.get("count", Number.class).longValue();
        double avgLat = tuple.get("avgLat", Number.class).doubleValue();
        double avgLng = tuple.get("avgLng", Number.class).doubleValue();
        double minLat = tuple.get("minLat", Number.class).doubleValue();
        double maxLat = tuple.get("maxLat", Number.class).doubleValue();
        double minLng = tuple.get("minLng", Number.class).doubleValue();
        double maxLng = tuple.get("maxLng", Number.class).doubleValue();

        Number maxPriorityNumber = tuple.get("maxPriorityRank", Number.class);
        int maxPriorityRank = maxPriorityNumber != null
                ? maxPriorityNumber.intValue()
                : PRIORITY_RANK_MEDIUM;

        Number minIdNumber = tuple.get("singleIncidentId", Number.class);
        Long singleIncidentId = (count == 1L && minIdNumber != null)
                ? minIdNumber.longValue()
                : null;

        return new MapClusterCellProjection(
                count,
                avgLat,
                avgLng,
                minLat,
                maxLat,
                minLng,
                maxLng,
                maxPriorityRank,
                singleIncidentId
        );
    }
}
