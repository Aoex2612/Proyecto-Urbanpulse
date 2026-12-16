package org.bulbaseros.service;

import org.bulbaseros.dto.v2.IncidentMapClustersResponseV2;
import org.bulbaseros.entity.Departamento;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.entity.RolUsuario;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.mappers.IncidentMapClusterMapperV2;
import org.bulbaseros.mappers.IncidentMapMapperV2;
import org.bulbaseros.mappers.IncidentMapper;
import org.bulbaseros.mappers.IncidentMapperV2;
import org.bulbaseros.mappers.StatusChangeMapper;
import org.bulbaseros.mappers.StatusChangeMapperV2;
import org.bulbaseros.repository.CambiosEstadoRepository;
import org.bulbaseros.repository.DepartamentoRepository;
import org.bulbaseros.repository.IncidenciaRepository;
import org.bulbaseros.repository.MapClusterCellProjection;
import org.bulbaseros.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IncidentMapClustersServiceTest {

    @Mock
    private IncidenciaRepository incidenciaRepository;

    @Mock
    private CambiosEstadoRepository cambiosEstadoRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private IncidentMapper incidentMapper;

    @Mock
    private StatusChangeMapper statusChangeMapper;

    @Mock
    private MalagaOpenDataService malagaOpenDataService;

    @Mock
    private DepartamentoRepository departamentoRepository;

    private IncidentService incidentService;

    @BeforeEach
    void setUp() {
        IncidentMapMapperV2 mapMapperV2 = new IncidentMapMapperV2();
        IncidentMapClusterMapperV2 clusterMapperV2 = new IncidentMapClusterMapperV2(mapMapperV2);
        incidentService = new IncidentService(
                incidenciaRepository,
                cambiosEstadoRepository,
                userRepository,
                incidentMapper,
                statusChangeMapper,
                malagaOpenDataService,
                null,
                null,
                null,
                null,
                null,
                new IncidentMapperV2(),
                new StatusChangeMapperV2(),
                departamentoRepository,
                mapMapperV2,
                null,
                null,
                clusterMapperV2
        );
    }

    @Test
    @DisplayName("getMapClustersV2 debe lanzar HTTP 400 si falta alguna coordenada o es invalida")
    void getMapClustersV2_invalidBbox_shouldThrow400() {
        assertThatThrownBy(() -> incidentService.getMapClustersV2(
                null, 36.8, -4.5, -4.4, 13,
                null, null, null, null, null, null, null, null, false, null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        assertThatThrownBy(() -> incidentService.getMapClustersV2(
                36.9, 36.7, -4.5, -4.4, 13,
                null, null, null, null, null, null, null, null, false, null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        assertThatThrownBy(() -> incidentService.getMapClustersV2(
                -95.0, 36.7, -4.5, -4.4, 13,
                null, null, null, null, null, null, null, null, false, null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        assertThatThrownBy(() -> incidentService.getMapClustersV2(
                36.6, 36.8, -4.3, -4.5, 13,
                null, null, null, null, null, null, null, null, false, null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(incidenciaRepository);
    }

    @Test
    @DisplayName("getMapClustersV2 debe lanzar HTTP 400 si zoom esta fuera de [0, 22]")
    void getMapClustersV2_invalidZoom_shouldThrow400() {
        assertThatThrownBy(() -> incidentService.getMapClustersV2(
                36.6, 36.8, -4.5, -4.3, -1,
                null, null, null, null, null, null, null, null, false, null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        assertThatThrownBy(() -> incidentService.getMapClustersV2(
                36.6, 36.8, -4.5, -4.3, 23,
                null, null, null, null, null, null, null, null, false, null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(incidenciaRepository);
    }

    @Test
    @DisplayName("getMapClustersV2 con rango de fechas invertido debe devolver respuesta vacia sin error")
    void getMapClustersV2_invertedDateRange_shouldReturnEmpty() {
        OffsetDateTime start = OffsetDateTime.of(2026, 12, 20, 0, 0, 0, 0, ZoneOffset.UTC);
        OffsetDateTime end = OffsetDateTime.of(2026, 12, 10, 0, 0, 0, 0, ZoneOffset.UTC);

        IncidentMapClustersResponseV2 result = incidentService.getMapClustersV2(
                36.6, 36.8, -4.5, -4.3, 13,
                null, null, start, end, null, null, null, null, false, null);

        assertThat(result.getMode()).isEqualTo("MARKERS");
        assertThat(result.getTotalElements()).isZero();
        assertThat(result.getClusters()).isEmpty();
        assertThat(result.getIncidents()).isEmpty();
        assertThat(result.isTruncated()).isFalse();
        verifyNoInteractions(incidenciaRepository);
    }

    @Test
    @DisplayName("getMapClustersV2 con totalElements == 0 debe devolver respuesta vacia")
    void getMapClustersV2_zeroIncidents_shouldReturnEmpty() {
        when(incidenciaRepository.count(any(Specification.class))).thenReturn(0L);

        IncidentMapClustersResponseV2 result = incidentService.getMapClustersV2(
                36.6, 36.8, -4.5, -4.3, null,
                null, null, null, null, null, null, null, null, false, null);

        assertThat(result.getMode()).isEqualTo("MARKERS");
        assertThat(result.getTotalElements()).isZero();
        assertThat(result.getClusters()).isEmpty();
        assertThat(result.getIncidents()).isEmpty();
        assertThat(result.isTruncated()).isFalse();
        verify(incidenciaRepository, never()).findAll(any(Specification.class), any(Pageable.class));
        verify(incidenciaRepository, never()).findMapClusters(any(), anyDouble(), anyDouble());
    }

    @Test
    @DisplayName("getMapClustersV2 con <= 50 incidencias debe devolver MARKERS sin agrupar a cualquier zoom")
    void getMapClustersV2_underOrEqual50_shouldReturnDirectMarkers() {
        List<Incidencia> incidents = IntStream.range(0, 12)
                .mapToObj(i -> buildIncident((long) (i + 1), PrioridadIncidencia.HIGH))
                .toList();
        when(incidenciaRepository.count(any(Specification.class))).thenReturn(12L);
        when(incidenciaRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(incidents));

        IncidentMapClustersResponseV2 result = incidentService.getMapClustersV2(
                36.6, 36.8, -4.5, -4.3, 8,
                null, null, null, null, null, null, null, null, false, null);

        assertThat(result.getMode()).isEqualTo("MARKERS");
        assertThat(result.getTotalElements()).isEqualTo(12L);
        assertThat(result.getClusters()).isEmpty();
        assertThat(result.getIncidents()).hasSize(12);
        assertThat(result.isTruncated()).isFalse();
        verify(incidenciaRepository, never()).findMapClusters(any(), anyDouble(), anyDouble());
    }

    @Test
    @DisplayName("getMapClustersV2 con > 50 incidencias y zoom < 19 debe agrupar sin clusters de 1 y cargar aisladas en lote")
    void getMapClustersV2_over50AndZoomBelow19_shouldClusterAndBatchLoadSingles() {
        when(incidenciaRepository.count(any(Specification.class))).thenReturn(65L);

        MapClusterCellProjection clusterCellA = new MapClusterCellProjection(
                40L, 36.7201, -4.4201, 36.715, 36.725, -4.425, -4.415, 4, 1L);
        MapClusterCellProjection clusterCellB = new MapClusterCellProjection(
                23L, 36.7301, -4.4301, 36.728, 36.733, -4.433, -4.428, 2, 2L);
        MapClusterCellProjection singleCellA = new MapClusterCellProjection(
                1L, 36.7401, -4.4401, 36.7401, 36.7401, -4.4401, -4.4401, 3, 101L);
        MapClusterCellProjection singleCellB = new MapClusterCellProjection(
                1L, 36.7501, -4.4501, 36.7501, 36.7501, -4.4501, -4.4501, 1, 102L);

        when(incidenciaRepository.findMapClusters(any(Specification.class), anyDouble(), anyDouble()))
                .thenReturn(List.of(clusterCellA, clusterCellB, singleCellA, singleCellB));

        List<Incidencia> singles = List.of(
                buildIncident(101L, PrioridadIncidencia.HIGH),
                buildIncident(102L, PrioridadIncidencia.LOW)
        );
        when(incidenciaRepository.findAllById(List.of(101L, 102L))).thenReturn(singles);

        IncidentMapClustersResponseV2 result = incidentService.getMapClustersV2(
                36.6, 36.8, -4.5, -4.3, 14,
                null, null, null, null, null, null, null, null, false, null);

        assertThat(result.getMode()).isEqualTo("CLUSTERS");
        assertThat(result.getTotalElements()).isEqualTo(65L);
        assertThat(result.isTruncated()).isFalse();
        assertThat(result.getClusters()).hasSize(2);
        assertThat(result.getClusters()).allSatisfy(cluster -> assertThat(cluster.getCount()).isGreaterThanOrEqualTo(2L));
        assertThat(result.getClusters().get(0).getMaxPriority()).isEqualTo("CRITICAL");
        assertThat(result.getIncidents()).hasSize(2);

        long totalRepresented = result.getClusters().stream().mapToLong(c -> c.getCount()).sum()
                + result.getIncidents().size();
        assertThat(totalRepresented).isEqualTo(65L);

        verify(incidenciaRepository, times(1)).findAllById(List.of(101L, 102L));
        verify(incidenciaRepository, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    @DisplayName("getMapClustersV2 con > 50 incidencias y zoom >= 19 debe devolver MARKERS acotados a 100 con truncated")
    void getMapClustersV2_zoomAtLeast19_shouldReturnCappedMarkersWithTruncated() {
        List<Incidencia> capped = IntStream.range(0, 100)
                .mapToObj(i -> buildIncident((long) (i + 1), PrioridadIncidencia.MEDIUM))
                .toList();
        when(incidenciaRepository.count(any(Specification.class))).thenReturn(140L);
        when(incidenciaRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(capped));

        IncidentMapClustersResponseV2 result = incidentService.getMapClustersV2(
                36.71, 36.73, -4.43, -4.41, 19,
                null, null, null, null, null, null, null, null, false, null);

        assertThat(result.getMode()).isEqualTo("MARKERS");
        assertThat(result.getTotalElements()).isEqualTo(140L);
        assertThat(result.getClusters()).isEmpty();
        assertThat(result.getIncidents()).hasSize(100);
        assertThat(result.isTruncated()).isTrue();

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(incidenciaRepository).findAll(any(Specification.class), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(100);
        assertThat(pageableCaptor.getValue().getSort())
                .isEqualTo(Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        verify(incidenciaRepository, never()).findMapClusters(any(), anyDouble(), anyDouble());
    }

    @Test
    @DisplayName("getMapClustersV2 debe aplicar RBAC ignorando filtros internos para CITIZEN y resolviendolos para OPERATOR")
    void getMapClustersV2_rbac_shouldProtectInternalFilters() {
        UUID departmentPublicId = UUID.randomUUID();

        Usuario citizen = new Usuario();
        citizen.setEmail("ciudadano@malaga.es");
        citizen.setRole(RolUsuario.CITIZEN);
        when(userRepository.findByEmail("ciudadano@malaga.es")).thenReturn(Optional.of(citizen));
        when(incidenciaRepository.count(any(Specification.class))).thenReturn(0L);

        incidentService.getMapClustersV2(
                36.6, 36.8, -4.5, -4.3, 13,
                null, null, null, null,
                EstadoIncidencia.ASSIGNED, null, PrioridadIncidencia.CRITICAL,
                departmentPublicId, true, "ciudadano@malaga.es");

        verify(departamentoRepository, never()).findByPublicId(any());

        Usuario operator = new Usuario();
        operator.setEmail("operador@malaga.es");
        operator.setRole(RolUsuario.OPERATOR);
        Departamento departamento = new Departamento();
        departamento.setId(7L);
        departamento.setPublicId(departmentPublicId);
        departamento.setName("Alumbrado");
        when(userRepository.findByEmail("operador@malaga.es")).thenReturn(Optional.of(operator));
        when(departamentoRepository.findByPublicId(departmentPublicId)).thenReturn(Optional.of(departamento));

        incidentService.getMapClustersV2(
                36.6, 36.8, -4.5, -4.3, 13,
                null, null, null, null,
                EstadoIncidencia.ASSIGNED, null, PrioridadIncidencia.CRITICAL,
                departmentPublicId, false, "operador@malaga.es");

        verify(departamentoRepository, times(1)).findByPublicId(departmentPublicId);
    }

    @Test
    @DisplayName("getMapClustersV2 debe aplicar la cota defensiva de 12x12 celdas ante Bounding Box gigante")
    void getMapClustersV2_giantBboxHighZoom_shouldClampToMax144Cells() {
        double minLat = -60.0;
        double maxLat = 60.0;
        double minLng = -120.0;
        double maxLng = 120.0;

        when(incidenciaRepository.count(any(Specification.class))).thenReturn(500L);
        when(incidenciaRepository.findMapClusters(any(Specification.class), anyDouble(), anyDouble()))
                .thenReturn(List.of());

        incidentService.getMapClustersV2(
                minLat, maxLat, minLng, maxLng, 18,
                null, null, null, null, null, null, null, null, false, null);

        ArgumentCaptor<Double> latSizeCaptor = ArgumentCaptor.forClass(Double.class);
        ArgumentCaptor<Double> lngSizeCaptor = ArgumentCaptor.forClass(Double.class);
        verify(incidenciaRepository).findMapClusters(any(Specification.class), latSizeCaptor.capture(), lngSizeCaptor.capture());

        double expectedLatStep = (maxLat - minLat) / 12.0;
        double expectedLngStep = (maxLng - minLng) / 12.0;
        assertThat(latSizeCaptor.getValue()).isCloseTo(expectedLatStep, within(1e-6));
        assertThat(lngSizeCaptor.getValue()).isCloseTo(expectedLngStep, within(1e-6));
        assertThat((maxLat - minLat) / latSizeCaptor.getValue()).isLessThanOrEqualTo(12.0001);
        assertThat((maxLng - minLng) / lngSizeCaptor.getValue()).isLessThanOrEqualTo(12.0001);
        verify(incidenciaRepository, never()).findAllById(anyIterable());
    }

    private Incidencia buildIncident(Long id, PrioridadIncidencia priority) {
        Incidencia incident = new Incidencia();
        incident.setId(id);
        incident.setPublicId(UUID.randomUUID());
        incident.setTitle("Incidencia " + id);
        incident.setCategory("ALUMBRADO");
        incident.setLatitude(36.7213);
        incident.setLongitude(-4.4214);
        incident.setStatus(EstadoIncidencia.REPORTED);
        incident.setPriority(priority);
        incident.setCreatedAt(OffsetDateTime.now(ZoneOffset.UTC));
        return incident;
    }
}
