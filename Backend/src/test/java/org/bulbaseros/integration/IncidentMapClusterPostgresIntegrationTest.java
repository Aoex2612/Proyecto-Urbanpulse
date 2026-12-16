package org.bulbaseros.integration;

import org.bulbaseros.dto.IncidentFilterCriteria;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.repository.IncidenciaRepository;
import org.bulbaseros.repository.MapClusterCellProjection;
import org.bulbaseros.repository.UserRepository;
import org.bulbaseros.specification.IncidentSpecifications;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Test de integracion contra PostgreSQL real para la consulta agregada por cuadricula
 * {@link IncidenciaRepository#findMapClusters(Specification, double, double)}.
 * <p>
 * Anotado con {@link EnabledIfPostgresAvailable}: se omite limpiamente cuando PostgreSQL
 * no esta levantado y valida en entorno real la compatibilidad de {@code FLOOR} en {@code GROUP BY}.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@SpringBootTest
@ActiveProfiles("postgres")
@TestPropertySource(locations = "classpath:application-postgres.properties")
@EnabledIfPostgresAvailable
@Transactional
class IncidentMapClusterPostgresIntegrationTest {

    @Autowired
    private IncidenciaRepository incidenciaRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    @DisplayName("Debe ejecutar FLOOR en GROUP BY sobre PostgreSQL real con coincidencia exacta de contadores")
    void shouldAggregateMapClustersInPostgres() {
        Usuario citizen = userRepository.findByEmail("citizen@urbanpulse.es")
                .orElseGet(() -> userRepository.save(
                        new Usuario("pg.cluster@urbanpulse.es", "$2a$10$hashedPass", "Postgres Cluster")));

        String uniqueCategory = "PG_CLUSTER_CAT";
        OffsetDateTime now = OffsetDateTime.now();

        Incidencia inc1 = new Incidencia("PG Cluster 1", "Desc 1", uniqueCategory, 36.712, -4.412, citizen);
        inc1.setStatus(EstadoIncidencia.REPORTED);
        inc1.setPriority(PrioridadIncidencia.HIGH);
        incidenciaRepository.save(inc1);

        Incidencia inc2 = new Incidencia("PG Cluster 2", "Desc 2", uniqueCategory, 36.718, -4.418, citizen);
        inc2.setStatus(EstadoIncidencia.VALIDATED);
        inc2.setPriority(PrioridadIncidencia.CRITICAL);
        incidenciaRepository.save(inc2);

        Incidencia inc3 = new Incidencia("PG Single", "Desc 3", uniqueCategory, 36.820, -4.320, citizen);
        inc3.setStatus(EstadoIncidencia.REPORTED);
        inc3.setPriority(PrioridadIncidencia.LOW);
        inc3 = incidenciaRepository.saveAndFlush(inc3);

        IncidentFilterCriteria criteria = new IncidentFilterCriteria(
                null, uniqueCategory, now.minusHours(1), now.plusHours(1),
                null, null, null, null, false, false
        );

        Specification<Incidencia> spec = ((Specification<Incidencia>) (root, query, cb) -> cb.and(
                cb.not(root.get("status").in(List.of(EstadoIncidencia.CLOSED, EstadoIncidencia.REJECTED))),
                cb.isNotNull(root.get("latitude")),
                cb.isNotNull(root.get("longitude")),
                cb.between(root.get("latitude"), 36.60, 36.90),
                cb.between(root.get("longitude"), -4.50, -4.20)
        )).and(IncidentSpecifications.build(criteria));

        List<MapClusterCellProjection> cells = incidenciaRepository.findMapClusters(spec, 0.05, 0.05);

        assertEquals(2, cells.size());
        long total = cells.stream().mapToLong(MapClusterCellProjection::count).sum();
        assertEquals(3L, total);
        assertEquals(incidenciaRepository.count(spec), total);

        MapClusterCellProjection multi = cells.stream().filter(c -> c.count() == 2L).findFirst().orElseThrow();
        assertEquals(4, multi.maxPriorityRank());
        assertNull(multi.singleIncidentId());

        MapClusterCellProjection single = cells.stream().filter(c -> c.count() == 1L).findFirst().orElseThrow();
        assertEquals(1, single.maxPriorityRank());
        assertEquals(inc3.getId(), single.singleIncidentId());
    }
}
