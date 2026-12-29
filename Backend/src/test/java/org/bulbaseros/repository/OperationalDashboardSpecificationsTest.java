package org.bulbaseros.repository;

import org.bulbaseros.entity.Departamento;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.entity.RolUsuario;
import org.bulbaseros.entity.Tareas;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.specification.IncidentSpecifications;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.annotation.DirtiesContext;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de integracion en H2 para las especificaciones JPA del Dashboard Operativo
 * en {@link IncidentSpecifications} y su composicion con {@link IncidenciaRepository#findMapClusters}.
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
@DataJpaTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class OperationalDashboardSpecificationsTest {

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private IncidenciaRepository incidenciaRepository;

    private Usuario citizen;
    private Usuario operator;
    private Usuario technicianA;
    private Usuario technicianB;
    private Departamento department;

    @BeforeEach
    void setUp() {
        citizen = new Usuario(
                "op.citizen." + UUID.randomUUID() + "@urbanpulse.es",
                "$2a$10$hashedPass",
                "Ciudadano Test"
        );
        citizen.setRole(RolUsuario.CITIZEN);
        citizen = entityManager.persistAndFlush(citizen);

        operator = new Usuario(
                "op.operator." + UUID.randomUUID() + "@urbanpulse.es",
                "$2a$10$hashedPass",
                "Operador Test"
        );
        operator.setRole(RolUsuario.OPERATOR);
        operator = entityManager.persistAndFlush(operator);

        technicianA = new Usuario(
                "op.tech.a." + UUID.randomUUID() + "@urbanpulse.es",
                "$2a$10$hashedPass",
                "Tecnico A"
        );
        technicianA.setRole(RolUsuario.TECHNICIAN);
        technicianA = entityManager.persistAndFlush(technicianA);

        technicianB = new Usuario(
                "op.tech.b." + UUID.randomUUID() + "@urbanpulse.es",
                "$2a$10$hashedPass",
                "Tecnico B"
        );
        technicianB.setRole(RolUsuario.TECHNICIAN);
        technicianB = entityManager.persistAndFlush(technicianB);

        department = entityManager.persistAndFlush(
                new Departamento("Alumbrado " + UUID.randomUUID(), "Departamento de prueba")
        );
    }

    @Test
    @DisplayName("hasAssignedTechnician devuelve null si technicianId es null y filtra solo asignaciones activas")
    void shouldFilterByActiveAssignedTechnicianOnly() {
        assertNull(IncidentSpecifications.hasAssignedTechnician(null));

        Incidencia assignedActiveA = createIncident("Activa A", 36.712, -4.412,
                EstadoIncidencia.ASSIGNED, PrioridadIncidencia.HIGH);
        Incidencia assignedInactiveA = createIncident("Inactiva A", 36.713, -4.413,
                EstadoIncidencia.IN_PROGRESS, PrioridadIncidencia.MEDIUM);
        Incidencia assignedActiveB = createIncident("Activa B", 36.714, -4.414,
                EstadoIncidencia.ASSIGNED, PrioridadIncidencia.LOW);
        createIncident("Sin asignar", 36.715, -4.415,
                EstadoIncidencia.REPORTED, PrioridadIncidencia.MEDIUM);

        createAssignment(assignedActiveA, technicianA, true);
        createAssignment(assignedInactiveA, technicianA, false);
        createAssignment(assignedActiveB, technicianB, true);
        entityManager.flush();
        entityManager.clear();

        List<Incidencia> results = incidenciaRepository.findAll(
                IncidentSpecifications.hasAssignedTechnician(technicianA.getId())
        );

        assertEquals(1, results.size());
        assertEquals(assignedActiveA.getId(), results.get(0).getId());
    }

    @Test
    @DisplayName("isActiveOperationalStatus excluye CLOSED y REJECTED conservando el resto de estados")
    void shouldExcludeClosedAndRejectedInActiveOperationalStatus() {
        Incidencia reported = createIncident("Reported", 36.710, -4.410,
                EstadoIncidencia.REPORTED, PrioridadIncidencia.MEDIUM);
        Incidencia inProgress = createIncident("InProgress", 36.711, -4.411,
                EstadoIncidencia.IN_PROGRESS, PrioridadIncidencia.HIGH);
        Incidencia resolved = createIncident("Resolved", 36.712, -4.412,
                EstadoIncidencia.RESOLVED, PrioridadIncidencia.LOW);
        Incidencia closed = createIncident("Closed", 36.713, -4.413,
                EstadoIncidencia.CLOSED, PrioridadIncidencia.CRITICAL);
        Incidencia rejected = createIncident("Rejected", 36.714, -4.414,
                EstadoIncidencia.REJECTED, PrioridadIncidencia.LOW);

        entityManager.flush();
        entityManager.clear();

        List<Incidencia> results = incidenciaRepository.findAll(
                IncidentSpecifications.isActiveOperationalStatus()
        );

        assertTrue(results.stream().anyMatch(i -> i.getId().equals(reported.getId())));
        assertTrue(results.stream().anyMatch(i -> i.getId().equals(inProgress.getId())));
        assertTrue(results.stream().anyMatch(i -> i.getId().equals(resolved.getId())));
        assertTrue(results.stream().noneMatch(i -> i.getId().equals(closed.getId())));
        assertTrue(results.stream().noneMatch(i -> i.getId().equals(rejected.getId())));
    }

    @Test
    @DisplayName("withinBoundingBox filtra coordenadas validas sin acoplar exclusion de CLOSED o REJECTED")
    void shouldFilterWithinBoundingBoxWithoutExcludingFinalStates() {
        assertNull(IncidentSpecifications.withinBoundingBox(null, 36.8, -4.5, -4.3));

        Incidencia insideActive = createIncident("Inside active", 36.715, -4.415,
                EstadoIncidencia.IN_PROGRESS, PrioridadIncidencia.HIGH);
        Incidencia insideClosed = createIncident("Inside closed", 36.716, -4.416,
                EstadoIncidencia.CLOSED, PrioridadIncidencia.MEDIUM);
        Incidencia insideRejected = createIncident("Inside rejected", 36.717, -4.417,
                EstadoIncidencia.REJECTED, PrioridadIncidencia.LOW);
        Incidencia outside = createIncident("Outside bbox", 37.100, -4.415,
                EstadoIncidencia.REPORTED, PrioridadIncidencia.HIGH);
        Incidencia nullCoords = createIncident("Null coords", 36.718, -4.418,
                EstadoIncidencia.REPORTED, PrioridadIncidencia.HIGH);

        entityManager.flush();

        // Permitimos NULL temporalmente en H2 para verificar el predicado isNotNull sobre coordenadas heredadas
        entityManager.getEntityManager()
                .createNativeQuery("ALTER TABLE incidents ALTER COLUMN latitude SET NULL")
                .executeUpdate();
        entityManager.getEntityManager()
                .createNativeQuery("ALTER TABLE incidents ALTER COLUMN longitude SET NULL")
                .executeUpdate();
        try {
            entityManager.getEntityManager()
                    .createNativeQuery("UPDATE incidents SET latitude = NULL, longitude = NULL WHERE id = :id")
                    .setParameter("id", nullCoords.getId())
                    .executeUpdate();
            entityManager.clear();

            Specification<Incidencia> bboxOnly = IncidentSpecifications.withinBoundingBox(
                    36.70, 36.75, -4.45, -4.40
            );
            List<Incidencia> results = incidenciaRepository.findAll(bboxOnly);

            assertEquals(3, results.size());
            assertTrue(results.stream().anyMatch(i -> i.getId().equals(insideActive.getId())));
            assertTrue(results.stream().anyMatch(i -> i.getId().equals(insideClosed.getId())));
            assertTrue(results.stream().anyMatch(i -> i.getId().equals(insideRejected.getId())));
        } finally {
            entityManager.getEntityManager()
                    .createNativeQuery("DELETE FROM incidents WHERE id IN (:ids)")
                    .setParameter("ids", List.of(
                            insideActive.getId(),
                            insideClosed.getId(),
                            insideRejected.getId(),
                            outside.getId(),
                            nullCoords.getId()
                    ))
                    .executeUpdate();
            entityManager.getEntityManager()
                    .createNativeQuery("ALTER TABLE incidents ALTER COLUMN latitude SET NOT NULL")
                    .executeUpdate();
            entityManager.getEntityManager()
                    .createNativeQuery("ALTER TABLE incidents ALTER COLUMN longitude SET NOT NULL")
                    .executeUpdate();
        }
    }

    @Test
    @DisplayName("Compone hasAssignedTechnician, withinBoundingBox e isActiveOperationalStatus o estado explicito con findMapClusters")
    void shouldComposeOperationalSpecificationsWithFindMapClusters() {
        Incidencia techActive1 = createIncident("Tech active 1", 36.712, -4.412,
                EstadoIncidencia.ASSIGNED, PrioridadIncidencia.HIGH);
        Incidencia techActive2 = createIncident("Tech active 2", 36.718, -4.418,
                EstadoIncidencia.IN_PROGRESS, PrioridadIncidencia.CRITICAL);
        Incidencia techClosed = createIncident("Tech closed", 36.714, -4.414,
                EstadoIncidencia.CLOSED, PrioridadIncidencia.MEDIUM);
        Incidencia techRejected = createIncident("Tech rejected", 36.820, -4.320,
                EstadoIncidencia.REJECTED, PrioridadIncidencia.LOW);
        Incidencia otherTechActive = createIncident("Other tech", 36.715, -4.415,
                EstadoIncidencia.ASSIGNED, PrioridadIncidencia.CRITICAL);

        createAssignment(techActive1, technicianA, true);
        createAssignment(techActive2, technicianA, true);
        createAssignment(techClosed, technicianA, true);
        createAssignment(techRejected, technicianA, true);
        createAssignment(otherTechActive, technicianB, true);
        entityManager.flush();
        entityManager.clear();

        Specification<Incidencia> activeScopeSpec = Specification
                .where(IncidentSpecifications.withinBoundingBox(36.60, 36.90, -4.50, -4.20))
                .and(IncidentSpecifications.hasAssignedTechnician(technicianA.getId()))
                .and(IncidentSpecifications.isActiveOperationalStatus());

        List<MapClusterCellProjection> activeCells = incidenciaRepository.findMapClusters(activeScopeSpec, 0.05, 0.05);
        assertEquals(1, activeCells.size());
        assertEquals(2L, activeCells.get(0).count());
        assertEquals(4, activeCells.get(0).maxPriorityRank());

        Specification<Incidencia> closedExplicitSpec = Specification
                .where(IncidentSpecifications.withinBoundingBox(36.60, 36.90, -4.50, -4.20))
                .and(IncidentSpecifications.hasAssignedTechnician(technicianA.getId()))
                .and(IncidentSpecifications.hasStatus(EstadoIncidencia.CLOSED));

        List<MapClusterCellProjection> closedCells = incidenciaRepository.findMapClusters(closedExplicitSpec, 0.05, 0.05);
        assertEquals(1, closedCells.size());
        assertEquals(1L, closedCells.get(0).count());
        assertEquals(techClosed.getId(), closedCells.get(0).singleIncidentId());

        Specification<Incidencia> rejectedExplicitSpec = Specification
                .where(IncidentSpecifications.withinBoundingBox(36.60, 36.90, -4.50, -4.20))
                .and(IncidentSpecifications.hasAssignedTechnician(technicianA.getId()))
                .and(IncidentSpecifications.hasStatus(EstadoIncidencia.REJECTED));

        List<MapClusterCellProjection> rejectedCells = incidenciaRepository.findMapClusters(rejectedExplicitSpec, 0.05, 0.05);
        assertEquals(1, rejectedCells.size());
        assertEquals(1L, rejectedCells.get(0).count());
        assertEquals(techRejected.getId(), rejectedCells.get(0).singleIncidentId());
    }

    private Incidencia createIncident(String title, Double lat, Double lng,
                                      EstadoIncidencia status, PrioridadIncidencia priority) {
        Incidencia inc = new Incidencia(title, "Descripcion operativa", "ALUMBRADO", lat, lng, citizen);
        inc.setStatus(status);
        inc.setPriority(priority);
        return entityManager.persist(inc);
    }

    private void createAssignment(Incidencia incident, Usuario technician, boolean isActive) {
        Tareas tarea = new Tareas(incident, department, technician, operator);
        tarea.setIsActive(isActive);
        entityManager.persist(tarea);
    }
}
