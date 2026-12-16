package org.bulbaseros.mappers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.bulbaseros.dto.v2.IncidentMapClustersResponseV2;
import org.bulbaseros.dto.v2.MapClusterResponseV2;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.repository.MapClusterCellProjection;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas unitarias para {@link IncidentMapClusterMapperV2}.
 * <p>
 * Verifica el mapeo de prioridades maximas, el redondeo de coordenadas a cuatro decimales,
 * la delegacion en {@link IncidentMapMapperV2} para incidencias aisladas y la ausencia total
 * de datos personales (PII) o colecciones pesadas en la respuesta serializada.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
class IncidentMapClusterMapperV2Test {

    private final IncidentMapClusterMapperV2 mapper = new IncidentMapClusterMapperV2(new IncidentMapMapperV2());
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @Test
    @DisplayName("Debe retornar null cuando la proyeccion de celda es nula")
    void shouldReturnNullWhenCellIsNull() {
        assertNull(mapper.toClusterDto(null));
    }

    @ParameterizedTest(name = "Rango {0} debe mapearse a prioridad {1}")
    @CsvSource({
            "4, CRITICAL",
            "3, HIGH",
            "2, MEDIUM",
            "1, LOW",
            "0, MEDIUM",
            "5, MEDIUM",
            "-1, MEDIUM"
    })
    @DisplayName("Debe resolver la prioridad maxima y aplicar MEDIUM como fallback")
    void shouldResolveMaxPriorityWithFallback(int rank, String expectedPriority) {
        MapClusterCellProjection cell = new MapClusterCellProjection(
                7L, 36.7213, -4.4214, 36.7100, 36.7300, -4.4300, -4.4100, rank, 10L
        );

        MapClusterResponseV2 dto = mapper.toClusterDto(cell);

        assertNotNull(dto);
        assertEquals(expectedPriority, dto.getMaxPriority());
        assertEquals(7L, dto.getCount());
    }

    @Test
    @DisplayName("Debe redondear el centroide y la caja geografica a cuatro decimales")
    void shouldRoundCoordinatesToFourDecimals() {
        MapClusterCellProjection cell = new MapClusterCellProjection(
                12L,
                36.721349,
                -4.421456,
                36.710044,
                36.739951,
                -4.439951,
                -4.410044,
                3,
                1L
        );

        MapClusterResponseV2 dto = mapper.toClusterDto(cell);

        assertNotNull(dto);
        assertEquals(36.7213, dto.getLatitude());
        assertEquals(-4.4215, dto.getLongitude());
        assertEquals(36.71, dto.getMinLat());
        assertEquals(36.74, dto.getMaxLat());
        assertEquals(-4.44, dto.getMinLng());
        assertEquals(-4.41, dto.getMaxLng());
    }

    @Test
    @DisplayName("Debe construir la respuesta unificada combinando agrupaciones y marcadores aislados")
    void shouldBuildClustersResponseWithClustersAndSingleIncidents() {
        MapClusterCellProjection cell = new MapClusterCellProjection(
                5L, 36.7213, -4.4214, 36.7200, 36.7225, -4.4230, -4.4200, 4, 100L
        );
        Incidencia isolated = createFullIncidentWithPii();

        IncidentMapClustersResponseV2 response = mapper.toClustersResponse(
                "CLUSTERS",
                6L,
                Arrays.asList(cell, null),
                List.of(isolated),
                false
        );

        assertNotNull(response);
        assertEquals("CLUSTERS", response.getMode());
        assertEquals(6L, response.getTotalElements());
        assertFalse(response.isTruncated());
        assertEquals(1, response.getClusters().size());
        assertEquals("CRITICAL", response.getClusters().get(0).getMaxPriority());
        assertEquals(5L, response.getClusters().get(0).getCount());
        assertEquals(1, response.getIncidents().size());
        assertEquals(IncidentMapCompactCodec.encodeId(isolated.getPublicId()), response.getIncidents().get(0).getId());
    }

    @Test
    @DisplayName("Debe manejar listas nulas y marcar truncated cuando corresponda")
    void shouldHandleNullListsAndTruncatedFlag() {
        IncidentMapClustersResponseV2 response = mapper.toClustersResponse(
                "MARKERS",
                120L,
                null,
                null,
                true
        );

        assertNotNull(response);
        assertEquals("MARKERS", response.getMode());
        assertEquals(120L, response.getTotalElements());
        assertTrue(response.isTruncated());
        assertNotNull(response.getClusters());
        assertTrue(response.getClusters().isEmpty());
        assertNotNull(response.getIncidents());
        assertTrue(response.getIncidents().isEmpty());
    }

    @Test
    @DisplayName("No debe exponer citizenEmail, description ni colecciones pesadas en el JSON serializado")
    void shouldNotExposePiiOrHeavyCollectionsInSerializedJson() throws Exception {
        MapClusterCellProjection cell = new MapClusterCellProjection(
                3L, 36.7213, -4.4214, 36.7200, 36.7220, -4.4230, -4.4200, 3, 1L
        );
        Incidencia incidentWithPii = createFullIncidentWithPii();

        IncidentMapClustersResponseV2 response = mapper.toClustersResponse(
                "CLUSTERS",
                4L,
                List.of(cell),
                List.of(incidentWithPii),
                false
        );

        String json = objectMapper.writeValueAsString(response);
        JsonNode root = objectMapper.readTree(json);

        assertFalse(json.contains("citizen@urbanpulse.es"));
        assertFalse(json.contains("Descripcion privada con telefono 600123456"));
        assertFalse(json.contains("citizenEmail"));
        assertFalse(json.contains("description"));
        assertFalse(json.contains("urbanAssets"));
        assertFalse(json.contains("urbanContext"));
        assertFalse(json.contains("activeAssignments"));

        JsonNode clusterNode = root.get("clusters").get(0);
        assertFalse(clusterNode.has("incidents"));
        assertFalse(clusterNode.has("citizenEmail"));
        assertFalse(clusterNode.has("description"));

        JsonNode incidentNode = root.get("incidents").get(0);
        assertFalse(incidentNode.has("citizenEmail"));
        assertFalse(incidentNode.has("description"));
        assertFalse(incidentNode.has("urbanAssets"));
        assertFalse(incidentNode.has("urbanContext"));
        assertFalse(incidentNode.has("activeAssignments"));
    }

    private Incidencia createFullIncidentWithPii() {
        Usuario citizen = new Usuario();
        citizen.setEmail("citizen@urbanpulse.es");
        citizen.setFullName("Ciudadano Prueba");

        Incidencia entity = new Incidencia();
        entity.setId(42L);
        entity.setPublicId(UUID.randomUUID());
        entity.setTitle("Semaforo averiado en cruce principal");
        entity.setDescription("Descripcion privada con telefono 600123456");
        entity.setCitizen(citizen);
        entity.setCategory("TRAFICO Y SENALIZACION");
        entity.setLatitude(36.721349);
        entity.setLongitude(-4.421456);
        entity.setStatus(EstadoIncidencia.VALIDATED);
        entity.setPriority(PrioridadIncidencia.HIGH);
        entity.setCreatedAt(OffsetDateTime.parse("2026-12-16T10:15:30Z"));
        entity.setAddress("Alameda Principal, 12");
        entity.setDistrict("Centro");
        entity.setNeighborhood("Soho");
        return entity;
    }
}
