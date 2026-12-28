package org.bulbaseros.integration;

import org.bulbaseros.entity.Departamento;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.entity.RolUsuario;
import org.bulbaseros.entity.Tareas;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.repository.DepartamentoRepository;
import org.bulbaseros.repository.IncidenciaRepository;
import org.bulbaseros.repository.MapClusterCellProjection;
import org.bulbaseros.repository.TareasRepository;
import org.bulbaseros.repository.UserRepository;
import org.bulbaseros.service.cache.OperationalDashboardKpisCache;
import org.bulbaseros.specification.IncidentSpecifications;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Test de integracion contra PostgreSQL real para las especificaciones operativas
 * de {@link IncidentSpecifications}, la consulta de agrupacion {@code FLOOR} y el
 * listado paginado del Dashboard Operativo.
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
@SpringBootTest
@ActiveProfiles("postgres")
@TestPropertySource(locations = "classpath:application-postgres.properties")
@EnabledIfPostgresAvailable
@Transactional
class OperationalDashboardPostgresIntegrationTest {

    @Autowired
    private IncidenciaRepository incidenciaRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DepartamentoRepository departamentoRepository;

    @Autowired
    private TareasRepository tareasRepository;

    @Autowired(required = false)
    private OperationalDashboardKpisCache operationalDashboardKpisCache;

    @BeforeEach
    void clearDashboardKpisCache() {
        if (operationalDashboardKpisCache != null) {
            operationalDashboardKpisCache.evictNow();
        }
    }

    @Test
    @DisplayName("Debe ejecutar hasAssignedTechnician con findMapClusters FLOOR y listado paginado en PostgreSQL real")
    void shouldExecuteTechnicianScopeClustersAndPagedListInPostgres() {
        Usuario citizen = userRepository.findByEmail("citizen@urbanpulse.es")
                .orElseGet(() -> userRepository.save(
                        new Usuario("pg.op.cit." + UUID.randomUUID() + "@urbanpulse.es",
                                "$2a$10$hashedPass", "Citizen PG")));

        Usuario operator = new Usuario("pg.op.mgr." + UUID.randomUUID() + "@urbanpulse.es",
                "$2a$10$hashedPass", "Operator PG");
        operator.setRole(RolUsuario.OPERATOR);
        operator = userRepository.save(operator);

        Usuario technician = new Usuario("pg.op.tech." + UUID.randomUUID() + "@urbanpulse.es",
                "$2a$10$hashedPass", "Technician PG");
        technician.setRole(RolUsuario.TECHNICIAN);
        technician = userRepository.save(technician);

        Departamento department = departamentoRepository.save(
                new Departamento("PG_OP_DEPT_" + UUID.randomUUID(), "Departamento PG")
        );

        String category = "PG_OP_CAT";
        Incidencia inc1 = new Incidencia("PG Op 1", "Desc 1", category, 36.712, -4.412, citizen);
        inc1.setStatus(EstadoIncidencia.ASSIGNED);
        inc1.setPriority(PrioridadIncidencia.HIGH);
        inc1.setDistrict("Distrito Ciudad Jardin");
        inc1 = incidenciaRepository.save(inc1);

        Incidencia inc2 = new Incidencia("PG Op 2", "Desc 2", category, 36.718, -4.418, citizen);
        inc2.setStatus(EstadoIncidencia.IN_PROGRESS);
        inc2.setPriority(PrioridadIncidencia.CRITICAL);
        inc2.setDistrict("Distrito Centro");
        inc2 = incidenciaRepository.save(inc2);

        Incidencia inc3 = new Incidencia("PG Op Closed", "Desc 3", category, 36.820, -4.320, citizen);
        inc3.setStatus(EstadoIncidencia.CLOSED);
        inc3.setPriority(PrioridadIncidencia.LOW);
        inc3.setDistrict("Distrito Centro");
        inc3 = incidenciaRepository.save(inc3);

        Tareas t1 = new Tareas(inc1, department, technician, operator);
        t1.setIsActive(true);
        tareasRepository.save(t1);

        Tareas t2 = new Tareas(inc2, department, technician, operator);
        t2.setIsActive(true);
        tareasRepository.save(t2);

        Tareas t3 = new Tareas(inc3, department, technician, operator);
        t3.setIsActive(true);
        tareasRepository.saveAndFlush(t3);

        Specification<Incidencia> clusterSpec = Specification
                .where(IncidentSpecifications.withinBoundingBox(36.60, 36.90, -4.50, -4.20))
                .and(IncidentSpecifications.hasAssignedTechnician(technician.getId()))
                .and(IncidentSpecifications.isActiveOperationalStatus());

        List<MapClusterCellProjection> cells = incidenciaRepository.findMapClusters(clusterSpec, 0.05, 0.05);
        assertEquals(1, cells.size());
        assertEquals(2L, cells.get(0).count());
        assertEquals(4, cells.get(0).maxPriorityRank());
        assertNull(cells.get(0).singleIncidentId());

        Specification<Incidencia> pageSpec = Specification
                .where(IncidentSpecifications.hasAssignedTechnician(technician.getId()))
                .and(IncidentSpecifications.isActiveOperationalStatus());

        Page<Incidencia> page = incidenciaRepository.findAll(
                pageSpec,
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt", "id"))
        );

        assertEquals(2L, page.getTotalElements());
        assertEquals(2, page.getContent().size());

        // Verificar que hasDistrict normaliza prefijo "Distrito " y tildes en PostgreSQL real
        Specification<Incidencia> districtSpec = Specification
                .where(IncidentSpecifications.hasAssignedTechnician(technician.getId()))
                .and(IncidentSpecifications.hasDistrict("Ciudad Jardín"))
                .and(IncidentSpecifications.isActiveOperationalStatus());

        Page<Incidencia> districtPage = incidenciaRepository.findAll(
                districtSpec,
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt", "id"))
        );
        assertEquals(1L, districtPage.getTotalElements());
        assertEquals(inc1.getId(), districtPage.getContent().get(0).getId());
    }
}
