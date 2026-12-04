package org.bulbaseros.mappers;

import org.bulbaseros.entity.Departamento;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.entity.RolUsuario;
import org.bulbaseros.entity.Tareas;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.dto.v2.IncidentResponseV2;
import org.bulbaseros.repository.TareasRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias del mapeo por lote de incidencias a DTO v2.
 * Verifican que los listados precargados no generan una consulta por incidencia (RF-18, RNF-5).
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@ExtendWith(MockitoExtension.class)
class IncidentMapperV2Test {

    @Mock
    private TareasRepository tareasRepository;

    private IncidentMapperV2 incidentMapperV2;

    @BeforeEach
    void setUp() {
        incidentMapperV2 = new IncidentMapperV2(tareasRepository, new AssignmentMapperV2());
    }

    private Incidencia buildIncident(Long id, String title) {
        Incidencia incident = new Incidencia(title, "Descripcion de prueba", "Alumbrado",
                36.7213, -4.4214, buildUser("ciudadano@urbanpulse.es", RolUsuario.CITIZEN));
        incident.setId(id);
        incident.setPublicId(UUID.randomUUID());
        incident.setStatus(EstadoIncidencia.REPORTED);
        incident.setPriority(PrioridadIncidencia.MEDIUM);
        incident.setCreatedAt(OffsetDateTime.now());
        return incident;
    }

    private Usuario buildUser(String email, RolUsuario role) {
        Usuario user = new Usuario(email, "hash", "Usuario de prueba", role);
        user.setPublicId(UUID.randomUUID());
        return user;
    }

    private Tareas buildAssignment(Incidencia incident) {
        Departamento department = new Departamento("Alumbrado", "Alumbrado publico");
        Tareas task = new Tareas();
        task.setPublicId(UUID.randomUUID());
        task.setIncident(incident);
        task.setDepartment(department);
        task.setTechnician(buildUser("tecnico@urbanpulse.es", RolUsuario.TECHNICIAN));
        task.setAssignedBy(buildUser("operador@urbanpulse.es", RolUsuario.OPERATOR));
        task.setIsActive(true);
        task.setAssignedAt(OffsetDateTime.now());
        return task;
    }

    @Test
    @DisplayName("toDtoList con asignaciones precargadas no consulta el repositorio por incidencia")
    void shouldMapPreloadedAssignmentsWithoutRepositoryQueries() {
        Incidencia first = buildIncident(1L, "Farola rota");
        Incidencia second = buildIncident(2L, "Bache en calzada");
        Tareas task = buildAssignment(first);

        List<IncidentResponseV2> result = incidentMapperV2.toDtoList(
                List.of(first, second),
                Map.of(1L, List.of(task))
        );

        assertEquals(2, result.size());
        assertEquals("Farola rota", result.get(0).getTitle());
        assertEquals(1, result.get(0).getActiveAssignments().size());
        assertEquals("Alumbrado", result.get(0).getActiveAssignments().get(0).getDepartmentName());
        assertEquals(first.getPublicId().toString(), result.get(0).getActiveAssignments().get(0).getIncidentId());
        assertTrue(result.get(1).getActiveAssignments().isEmpty());
        verifyNoInteractions(tareasRepository);
    }

    @Test
    @DisplayName("toDto sin asignaciones precargadas mantiene la resolucion bajo demanda del detalle")
    void shouldKeepOnDemandResolutionForSingleDetail() {
        Incidencia incident = buildIncident(3L, "Contenedor desbordado");
        when(tareasRepository.findByIncidentPublicIdAndIsActiveTrue(incident.getPublicId()))
                .thenReturn(List.of(buildAssignment(incident)));

        IncidentResponseV2 result = incidentMapperV2.toDto(incident);

        assertEquals(1, result.getActiveAssignments().size());
        verify(tareasRepository, times(1)).findByIncidentPublicIdAndIsActiveTrue(incident.getPublicId());
    }

    @Test
    @DisplayName("toDtoList con mapa nulo no consulta el repositorio por incidencia")
    void shouldAvoidRepositoryQueriesWhenPreloadedMapIsNull() {
        Incidencia incident = buildIncident(5L, "Farola parpadeante");

        List<IncidentResponseV2> result = incidentMapperV2.toDtoList(List.of(incident), null);

        assertEquals(1, result.size());
        assertTrue(result.get(0).getActiveAssignments().isEmpty());
        verifyNoInteractions(tareasRepository);
    }

    @Test
    @DisplayName("toPageResponse con asignaciones precargadas conserva los metadatos de paginacion")
    void shouldMapPageWithPreloadedAssignmentsKeepingMetadata() {
        Incidencia incident = buildIncident(4L, "Semforo apagado");
        Page<Incidencia> page = new PageImpl<>(List.of(incident), PageRequest.of(0, 10), 37);

        var result = incidentMapperV2.toPageResponse(page, Map.of(4L, List.of(buildAssignment(incident))));

        assertEquals(1, result.getContent().size());
        assertEquals(1, result.getContent().get(0).getActiveAssignments().size());
        assertEquals(37L, result.getTotalElements());
        assertEquals(4, result.getTotalPages());
        assertEquals(0, result.getPage());
        assertEquals(10, result.getSize());
        verifyNoInteractions(tareasRepository);
    }

    @Test
    @DisplayName("toDtoList con ciudadanos precargados no accede a los campos lazy de la relacion")
    void shouldMapPreloadedCitizensWithoutResolvingLazyFields() {
        Incidencia incident = buildIncident(6L, "Farola con ciudadano precargado");
        Usuario lazyCitizen = mock(Usuario.class);
        when(lazyCitizen.getId()).thenReturn(10L);
        incident.setCitizen(lazyCitizen);
        Usuario batchedCitizen = buildUser("lote@urbanpulse.es", RolUsuario.CITIZEN);
        batchedCitizen.setId(10L);

        List<IncidentResponseV2> result = incidentMapperV2.toDtoList(
                List.of(incident),
                Map.of(),
                Map.of(10L, batchedCitizen)
        );

        assertEquals(1, result.size());
        assertEquals("lote@urbanpulse.es", result.get(0).getCitizenEmail());
        verify(lazyCitizen, never()).getEmail();
        verify(lazyCitizen, never()).getFullName();
        verify(lazyCitizen, never()).getPublicId();
        verifyNoInteractions(tareasRepository);
    }
}
