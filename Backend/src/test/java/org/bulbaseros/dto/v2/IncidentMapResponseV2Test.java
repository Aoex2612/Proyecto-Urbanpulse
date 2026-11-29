package org.bulbaseros.dto.v2;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de contrato de serializacion para el DTO {@link IncidentMapResponseV2}.
 * <p>
 * Verifica que la respuesta del mapa expone solo los campos permitidos con sus formas
 * compactas (ADR-13), que no incluye datos personales ni colecciones derivadas y que
 * 4.500 marcadores representados como en el dataset real caben en menos de 1 MB (NFR-1).
 * </p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
class IncidentMapResponseV2Test {

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    /**
     * Construye un marcador con los valores compactos esperados por el contrato del mapa.
     *
     * @return DTO de mapa listo para serializar.
     */
    private IncidentMapResponseV2 compactIncident() {
        return IncidentMapResponseV2.builder()
                .id("L1sO4F7a9b2e4c3d8e5f6a7b")
                .latitude(36.7213)
                .longitude(-4.4214)
                .status("R")
                .priority("H")
                .category("AL")
                .createdAt("2026-11-26")
                .title("Farola apagada en la plaza")
                .build();
    }

    @Test
    @DisplayName("Debe serializar unicamente los campos permitidos del DTO ligero de mapa")
    void shouldSerializeOnlyAllowedFields() throws Exception {
        String json = objectMapper.writeValueAsString(compactIncident());

        assertTrue(json.contains("\"id\""));
        assertTrue(json.contains("\"latitude\""));
        assertTrue(json.contains("\"longitude\""));
        assertTrue(json.contains("\"status\""));
        assertTrue(json.contains("\"priority\""));
        assertTrue(json.contains("\"category\""));
        assertTrue(json.contains("\"createdAt\""));
        assertTrue(json.contains("\"title\""));

        assertTrue(json.contains("\"id\":\"L1sO4F7a9b2e4c3d8e5f6a7b\""));
        assertTrue(json.contains("36.7213"));
        assertTrue(json.contains("-4.4214"));
        assertTrue(json.contains("\"status\":\"R\""));
        assertTrue(json.contains("\"priority\":\"H\""));
        assertTrue(json.contains("\"category\":\"AL\""));
        assertTrue(json.contains("\"createdAt\":\"2026-11-26\""));
        assertTrue(json.contains("Farola apagada en la plaza"));
    }

    @Test
    @DisplayName("No debe serializar datos personales ni campos excluidos del mapa")
    void shouldNotSerializeExcludedFields() throws Exception {
        String json = objectMapper.writeValueAsString(compactIncident());

        assertFalse(json.contains("citizenEmail"));
        assertFalse(json.contains("citizenName"));
        assertFalse(json.contains("citizenId"));
        assertFalse(json.contains("description"));
        assertFalse(json.contains("urbanAssets"));
        assertFalse(json.contains("urbanContext"));
        assertFalse(json.contains("activeAssignments"));
        assertFalse(json.contains("address"));
        assertFalse(json.contains("district"));
        assertFalse(json.contains("neighborhood"));
    }

    @Test
    @DisplayName("Debe permitir construir el DTO con setters y leer sus valores")
    void shouldSupportSettersAndGetters() {
        IncidentMapResponseV2 dto = new IncidentMapResponseV2();

        dto.setId("abc");
        dto.setLatitude(36.7213);
        dto.setLongitude(-4.4214);
        dto.setStatus("A");
        dto.setPriority("C");
        dto.setCategory("VIAS_PUBLICAS");
        dto.setCreatedAt("2026-11-28");
        dto.setTitle("Bache");

        assertEquals("abc", dto.getId());
        assertEquals(36.7213, dto.getLatitude());
        assertEquals(-4.4214, dto.getLongitude());
        assertEquals("A", dto.getStatus());
        assertEquals("C", dto.getPriority());
        assertEquals("VIAS_PUBLICAS", dto.getCategory());
        assertEquals("2026-11-28", dto.getCreatedAt());
        assertEquals("Bache", dto.getTitle());
    }

    @Test
    @DisplayName("Debe mantenerse por debajo de 1 MB con 4.500 marcadores compactos")
    void shouldStayBelowOneMegabyteFor4500Markers() throws Exception {
        List<IncidentMapResponseV2> markers = new ArrayList<>();
        String title = "A".repeat(60);
        for (int i = 0; i < 4500; i++) {
            IncidentMapResponseV2 marker = compactIncident();
            marker.setTitle(title);
            markers.add(marker);
        }

        byte[] payload = objectMapper.writeValueAsString(markers).getBytes(StandardCharsets.UTF_8);

        assertTrue(payload.length < 1_000_000,
                () -> "Payload de " + payload.length + " bytes supera el limite de 1 MB (NFR-1)");
    }
}
