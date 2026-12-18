package org.bulbaseros.repository;

import org.bulbaseros.dto.IncidentFilterCriteria;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.specification.IncidentSpecifications;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.data.jpa.domain.Specification;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de integracion en H2 para {@link IncidenciaRepository#findMapClusters(Specification, double, double)}.
 * <p>
 * Se ejecuta siempre dentro de {@code mvn test} para verificar la compatibilidad de la consulta
 * JPA Criteria con {@code FLOOR} en {@code GROUP BY}, calculo de centroides, limites geograficos,
 * ranking de prioridad (incluida prioridad nula -> MEDIUM) y reutilizacion de {@link IncidentSpecifications}.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@DataJpaTest
class IncidenciaMapClusterRepositoryTest {

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private IncidenciaRepository incidenciaRepository;

    private Usuario citizen;

    @BeforeEach
    void setUp() {
        citizen = new Usuario(
                "cluster.h2." + UUID.randomUUID() + "@urbanpulse.es",
                "$2a$10$hashedPass",
                "Ciudadano Cluster"
        );
        citizen = entityManager.persistAndFlush(citizen);
    }

    @Test
    @DisplayName("Debe agrupar por FLOOR en multiples celdas y coincidir exactamente la suma de contadores")
    void shouldGroupByFloorAcrossMultipleCellsAndMatchTotalCount() {
        Incidencia cellA1 = createIncident("A1", "ALUMBRADO", 36.712, -4.412,
                EstadoIncidencia.REPORTED, PrioridadIncidencia.HIGH);
        Incidencia cellA2 = createIncident("A2", "ALUMBRADO", 36.718, -4.418,
                EstadoIncidencia.VALIDATED, PrioridadIncidencia.CRITICAL);
        Incidencia cellB1 = createIncident("B1", "LIMPIEZA", 36.820, -4.320,
                EstadoIncidencia.IN_PROGRESS, PrioridadIncidencia.LOW);
        // Incidencia cerrada excluida por la especificacion de mapa activo
        createIncident("Closed", "ALUMBRADO", 36.715, -4.415,
                EstadoIncidencia.CLOSED, PrioridadIncidencia.CRITICAL);

        entityManager.flush();
        entityManager.clear();

        Specification<Incidencia> spec = activeBboxSpec(36.60, 36.90, -4.50, -4.20);
        List<MapClusterCellProjection> cells = incidenciaRepository.findMapClusters(spec, 0.05, 0.05);

        assertEquals(2, cells.size());

        long totalCounted = cells.stream().mapToLong(MapClusterCellProjection::count).sum();
        assertEquals(incidenciaRepository.count(spec), totalCounted);
        assertEquals(3L, totalCounted);

        MapClusterCellProjection clusterCell = cells.stream()
                .filter(c -> c.count() == 2L)
                .findFirst()
                .orElseThrow();
        assertEquals(36.715, clusterCell.avgLat(), 1e-6);
        assertEquals(-4.415, clusterCell.avgLng(), 1e-6);
        assertEquals(36.712, clusterCell.minLat(), 1e-6);
        assertEquals(36.718, clusterCell.maxLat(), 1e-6);
        assertEquals(-4.418, clusterCell.minLng(), 1e-6);
        assertEquals(-4.412, clusterCell.maxLng(), 1e-6);
        assertEquals(4, clusterCell.maxPriorityRank());
        assertNull(clusterCell.singleIncidentId());

        MapClusterCellProjection singleCell = cells.stream()
                .filter(c -> c.count() == 1L)
                .findFirst()
                .orElseThrow();
        assertEquals(36.820, singleCell.avgLat(), 1e-6);
        assertEquals(-4.320, singleCell.avgLng(), 1e-6);
        assertEquals(1, singleCell.maxPriorityRank());
        assertEquals(cellB1.getId(), singleCell.singleIncidentId());
        assertNotNull(cellA1.getId());
        assertNotNull(cellA2.getId());
    }

    @Test
    @DisplayName("Debe asignar prioridad MEDIUM por defecto cuando la prioridad almacenada es nula")
    void shouldDefaultNullPriorityToMediumRank() {
        Incidencia nullPriorityIncident = createIncident("Sin prioridad", "ALUMBRADO", 36.712, -4.412,
                EstadoIncidencia.REPORTED, PrioridadIncidencia.LOW);
        Incidencia lowPriorityIncident = createIncident("Prioridad baja", "ALUMBRADO", 36.714, -4.414,
                EstadoIncidencia.REPORTED, PrioridadIncidencia.LOW);
        entityManager.flush();

        // Permitimos NULL temporalmente en H2 para simular registros heredados sin prioridad
        entityManager.getEntityManager()
                .createNativeQuery("ALTER TABLE incidents ALTER COLUMN priority SET NULL")
                .executeUpdate();
        try {
            entityManager.getEntityManager()
                    .createNativeQuery("UPDATE incidents SET priority = NULL WHERE id = :id")
                    .setParameter("id", nullPriorityIncident.getId())
                    .executeUpdate();
            entityManager.clear();

            Specification<Incidencia> spec = activeBboxSpec(36.70, 36.75, -4.45, -4.40);
            List<MapClusterCellProjection> cells = incidenciaRepository.findMapClusters(spec, 0.05, 0.05);

            assertEquals(1, cells.size());
            MapClusterCellProjection cell = cells.get(0);
            assertEquals(2L, cell.count());
            assertEquals(2, cell.maxPriorityRank(), "NULL debe resolverse como MEDIUM (2), por encima de LOW (1)");
            assertNotNull(lowPriorityIncident.getId());
        } finally {
            entityManager.getEntityManager()
                    .createNativeQuery("DELETE FROM incidents WHERE id IN (:id1, :id2)")
                    .setParameter("id1", nullPriorityIncident.getId())
                    .setParameter("id2", lowPriorityIncident.getId())
                    .executeUpdate();
            entityManager.getEntityManager()
                    .createNativeQuery("ALTER TABLE incidents ALTER COLUMN priority SET NOT NULL")
                    .executeUpdate();
        }
    }

    @Test
    @DisplayName("Debe respetar filtros combinados de categoria y rango de fechas en la agregacion")
    void shouldApplyCategoryAndDateRangeFiltersInAggregation() {
        OffsetDateTime t1 = OffsetDateTime.of(2026, 11, 10, 10, 0, 0, 0, ZoneOffset.UTC);
        OffsetDateTime t2 = OffsetDateTime.of(2026, 12, 5, 10, 0, 0, 0, ZoneOffset.UTC);
        OffsetDateTime t3 = OffsetDateTime.of(2026, 12, 10, 10, 0, 0, 0, ZoneOffset.UTC);

        Incidencia oldAlumbrado = createIncident("Antigua", "ALUMBRADO", 36.712, -4.412,
                EstadoIncidencia.REPORTED, PrioridadIncidencia.CRITICAL);
        Incidencia inRangeAlumbrado = createIncident("En rango 1", "ALUMBRADO", 36.714, -4.414,
                EstadoIncidencia.REPORTED, PrioridadIncidencia.HIGH);
        Incidencia inRangeAlumbrado2 = createIncident("En rango 2", "ALUMBRADO", 36.814, -4.314,
                EstadoIncidencia.VALIDATED, PrioridadIncidencia.MEDIUM);
        Incidencia inRangeLimpieza = createIncident("Otra categoria", "LIMPIEZA", 36.713, -4.413,
                EstadoIncidencia.REPORTED, PrioridadIncidencia.CRITICAL);

        entityManager.flush();
        updateCreatedAt(oldAlumbrado.getId(), t1);
        updateCreatedAt(inRangeAlumbrado.getId(), t2);
        updateCreatedAt(inRangeAlumbrado2.getId(), t3);
        updateCreatedAt(inRangeLimpieza.getId(), t2);
        entityManager.clear();

        OffsetDateTime start = OffsetDateTime.of(2026, 12, 1, 0, 0, 0, 0, ZoneOffset.UTC);
        OffsetDateTime end = OffsetDateTime.of(2026, 12, 31, 23, 59, 59, 0, ZoneOffset.UTC);

        IncidentFilterCriteria criteria = new IncidentFilterCriteria(
                null, "alumbrado", start, end, null, null, null, null, false, false
        );
        Specification<Incidencia> spec = activeBboxSpec(36.60, 36.90, -4.50, -4.20)
                .and(IncidentSpecifications.build(criteria));

        List<MapClusterCellProjection> cells = incidenciaRepository.findMapClusters(spec, 0.05, 0.05);

        assertEquals(2, cells.size());
        long sum = cells.stream().mapToLong(MapClusterCellProjection::count).sum();
        assertEquals(2L, sum);
        assertEquals(incidenciaRepository.count(spec), sum);
        assertTrue(cells.stream().allMatch(c -> c.count() == 1L && c.singleIncidentId() != null));
    }

    @Test
    @DisplayName("Debe rechazar tamanos de celda no positivos o no finitos")
    void shouldRejectNonPositiveCellSizes() {
        Specification<Incidencia> spec = activeBboxSpec(36.60, 36.90, -4.50, -4.20);
        InvalidDataAccessApiUsageException zeroEx = assertThrows(
                InvalidDataAccessApiUsageException.class,
                () -> incidenciaRepository.findMapClusters(spec, 0.0, 0.05)
        );
        assertTrue(zeroEx.getCause() instanceof IllegalArgumentException);

        assertThrows(InvalidDataAccessApiUsageException.class,
                () -> incidenciaRepository.findMapClusters(spec, 0.05, -0.01));
        assertThrows(InvalidDataAccessApiUsageException.class,
                () -> incidenciaRepository.findMapClusters(spec, Double.NaN, 0.05));
    }

    private Incidencia createIncident(String title, String category, double lat, double lng,
                                      EstadoIncidencia status, PrioridadIncidencia priority) {
        Incidencia inc = new Incidencia(title, "Descripcion de prueba", category, lat, lng, citizen);
        inc.setStatus(status);
        inc.setPriority(priority);
        return entityManager.persist(inc);
    }

    private void updateCreatedAt(Long id, OffsetDateTime createdAt) {
        entityManager.getEntityManager()
                .createQuery("UPDATE Incidencia i SET i.createdAt = :ts WHERE i.id = :id")
                .setParameter("ts", createdAt)
                .setParameter("id", id)
                .executeUpdate();
    }

    private Specification<Incidencia> activeBboxSpec(double minLat, double maxLat, double minLng, double maxLng) {
        return (root, query, cb) -> cb.and(
                cb.not(root.get("status").in(List.of(EstadoIncidencia.CLOSED, EstadoIncidencia.REJECTED))),
                cb.isNotNull(root.get("latitude")),
                cb.isNotNull(root.get("longitude")),
                cb.between(root.get("latitude"), minLat, maxLat),
                cb.between(root.get("longitude"), minLng, maxLng)
        );
    }
}
