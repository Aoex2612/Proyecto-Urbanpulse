package org.bulbaseros.dto.v2;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de contrato de serializacion para el DTO {@link IncidentMapResponseV2}.
 * <p>
 * Verifica que la respuesta del mapa expone solo los campos permitidos y que no
 * incluye datos personales ni colecciones derivadas de la incidencia.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
class IncidentMapResponseV2Test {

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @Test
    @DisplayName("Debe serializar unicamente los campos permitidos del DTO ligero de mapa")
    void shouldSerializeOnlyAllowedFields() throws Exception {
        IncidentMapResponseV2 dto = IncidentMapResponseV2.builder()
                .id("2f1c4f7a-9b2e-4c3d-8e5f-6a7b8c9d0e1f")
                .latitude(36.7213)
                .longitude(-4.4214)
                .status(EstadoIncidencia.REPORTED)
                .priority(PrioridadIncidencia.HIGH)
                .category("ALUMBRADO")
                .createdAt(OffsetDateTime.parse("2026-11-26T10:15:30+01:00"))
                .title("Farola apagada en la plaza")
                .build();

        String json = objectMapper.writeValueAsString(dto);

        assertTrue(json.contains("\"id\""));
        assertTrue(json.contains("\"latitude\""));
        assertTrue(json.contains("\"longitude\""));
        assertTrue(json.contains("\"status\""));
        assertTrue(json.contains("\"priority\""));
        assertTrue(json.contains("\"category\""));
        assertTrue(json.contains("\"createdAt\""));
        assertTrue(json.contains("\"title\""));

        assertTrue(json.contains("2f1c4f7a-9b2e-4c3d-8e5f-6a7b8c9d0e1f"));
        assertTrue(json.contains("36.7213"));
        assertTrue(json.contains("-4.4214"));
        assertTrue(json.contains("REPORTED"));
        assertTrue(json.contains("HIGH"));
        assertTrue(json.contains("ALUMBRADO"));
        assertTrue(json.contains("Farola apagada en la plaza"));
    }

    @Test
    @DisplayName("No debe serializar datos personales ni campos excluidos del mapa")
    void shouldNotSerializeExcludedFields() throws Exception {
        IncidentMapResponseV2 dto = IncidentMapResponseV2.builder()
                .id("2f1c4f7a-9b2e-4c3d-8e5f-6a7b8c9d0e1f")
                .latitude(36.7213)
                .longitude(-4.4214)
                .status(EstadoIncidencia.REPORTED)
                .priority(PrioridadIncidencia.HIGH)
                .category("ALUMBRADO")
                .createdAt(OffsetDateTime.parse("2026-11-26T10:15:30+01:00"))
                .title("Farola apagada en la plaza")
                .build();

        String json = objectMapper.writeValueAsString(dto);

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
        OffsetDateTime createdAt = OffsetDateTime.parse("2026-11-26T10:15:30+01:00");

        dto.setId("abc");
        dto.setLatitude(36.7213);
        dto.setLongitude(-4.4214);
        dto.setStatus(EstadoIncidencia.ASSIGNED);
        dto.setPriority(PrioridadIncidencia.CRITICAL);
        dto.setCategory("VIAS_PUBLICAS");
        dto.setCreatedAt(createdAt);
        dto.setTitle("Bache");

        assertEquals("abc", dto.getId());
        assertEquals(36.7213, dto.getLatitude());
        assertEquals(-4.4214, dto.getLongitude());
        assertEquals(EstadoIncidencia.ASSIGNED, dto.getStatus());
        assertEquals(PrioridadIncidencia.CRITICAL, dto.getPriority());
        assertEquals("VIAS_PUBLICAS", dto.getCategory());
        assertEquals(createdAt, dto.getCreatedAt());
        assertEquals("Bache", dto.getTitle());
    }
}
