package org.bulbaseros.mappers;

import org.bulbaseros.dto.v2.IncidentMapResponseV2;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas unitarias para {@link IncidentMapMapperV2}.
 * <p>
 * Verifica el mapeo de los campos del DTO ligero de mapa, la omision de incidencias con
 * coordenadas nulas o fuera de rango y el truncado del titulo corto.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
class IncidentMapMapperV2Test {

    private final IncidentMapMapperV2 mapper = new IncidentMapMapperV2();

    @Test
    @DisplayName("Debe retornar null cuando la entidad Incidencia es nula")
    void shouldReturnNullWhenEntityIsNull() {
        assertNull(mapper.toDto(null));
    }

    @Test
    @DisplayName("Debe mapear todos los campos del DTO ligero de mapa")
    void shouldMapAllFields() {
        UUID publicId = UUID.randomUUID();
        OffsetDateTime createdAt = OffsetDateTime.parse("2026-11-26T10:15:30+01:00");

        Incidencia entity = new Incidencia();
        entity.setId(1L);
        entity.setPublicId(publicId);
        entity.setTitle("Farola apagada en la plaza");
        entity.setDescription("Descripcion que no debe viajar al mapa");
        entity.setCategory("ALUMBRADO");
        entity.setLatitude(36.7213);
        entity.setLongitude(-4.4214);
        entity.setStatus(EstadoIncidencia.REPORTED);
        entity.setPriority(PrioridadIncidencia.HIGH);
        entity.setCreatedAt(createdAt);
        entity.setAddress("Calle Larios, 1");
        entity.setDistrict("Centro");
        entity.setNeighborhood("Centro Historico");

        IncidentMapResponseV2 dto = mapper.toDto(entity);

        assertNotNull(dto);
        assertEquals(IncidentMapCompactCodec.encodeId(publicId), dto.getId());
        assertEquals(22, dto.getId().length());
        assertEquals(36.7213, dto.getLatitude());
        assertEquals(-4.4214, dto.getLongitude());
        assertEquals("R", dto.getStatus());
        assertEquals("H", dto.getPriority());
        assertEquals("AL", dto.getCategory());
        assertEquals("2026-11-26", dto.getCreatedAt());
        assertEquals("Farola apagada en la plaza", dto.getTitle());
    }

    @Test
    @DisplayName("Debe devolver id nulo cuando la entidad no tiene identificador publico")
    void shouldReturnNullIdWhenPublicIdIsNull() {
        Incidencia entity = new Incidencia();
        entity.setTitle("Sin identificador");
        entity.setLatitude(36.7213);
        entity.setLongitude(-4.4214);

        IncidentMapResponseV2 dto = mapper.toDto(entity);

        assertNotNull(dto);
        assertNull(dto.getId());
    }

    @Test
    @DisplayName("Debe omitir incidencias con coordenadas nulas")
    void shouldOmitIncidentsWithNullCoordinates() {
        Incidencia nullLatitude = new Incidencia();
        nullLatitude.setTitle("Sin latitud");
        nullLatitude.setLatitude(null);
        nullLatitude.setLongitude(-4.4214);

        Incidencia nullLongitude = new Incidencia();
        nullLongitude.setTitle("Sin longitud");
        nullLongitude.setLatitude(36.7213);
        nullLongitude.setLongitude(null);

        Incidencia bothNull = new Incidencia();
        bothNull.setTitle("Sin coordenadas");

        assertNull(mapper.toDto(nullLatitude));
        assertNull(mapper.toDto(nullLongitude));
        assertNull(mapper.toDto(bothNull));
    }

    @Test
    @DisplayName("Debe omitir incidencias con coordenadas fuera de rango")
    void shouldOmitIncidentsWithOutOfRangeCoordinates() {
        Incidencia latitudeTooHigh = incidentWithCoordinates(91.0, -4.4214);
        Incidencia latitudeTooLow = incidentWithCoordinates(-91.0, -4.4214);
        Incidencia longitudeTooHigh = incidentWithCoordinates(36.7213, 181.0);
        Incidencia longitudeTooLow = incidentWithCoordinates(36.7213, -181.0);

        assertNull(mapper.toDto(latitudeTooHigh));
        assertNull(mapper.toDto(latitudeTooLow));
        assertNull(mapper.toDto(longitudeTooHigh));
        assertNull(mapper.toDto(longitudeTooLow));
    }

    @Test
    @DisplayName("Debe aceptar las coordenadas en los limites del rango valido")
    void shouldAcceptCoordinatesAtRangeLimits() {
        assertNotNull(mapper.toDto(incidentWithCoordinates(90.0, 180.0)));
        assertNotNull(mapper.toDto(incidentWithCoordinates(-90.0, -180.0)));
    }

    @Test
    @DisplayName("Debe devolver lista vacia cuando la lista de entidades es nula")
    void shouldReturnEmptyListWhenEntitiesIsNull() {
        assertTrue(mapper.toDtoList(null).isEmpty());
    }

    @Test
    @DisplayName("Debe devolver lista vacia cuando la lista de entidades esta vacia")
    void shouldReturnEmptyListWhenEntitiesIsEmpty() {
        assertTrue(mapper.toDtoList(Collections.emptyList()).isEmpty());
    }

    @Test
    @DisplayName("Debe filtrar las incidencias invalidas y respetar el orden de la lista")
    void shouldFilterInvalidIncidentsAndKeepOrder() {
        Incidencia first = incidentWithCoordinates(36.7213, -4.4214);
        first.setTitle("Primera");
        Incidencia invalid = incidentWithCoordinates(91.0, -4.4214);
        invalid.setTitle("Invalida");
        Incidencia third = incidentWithCoordinates(36.7300, -4.4300);
        third.setTitle("Tercera");

        List<IncidentMapResponseV2> result = mapper.toDtoList(Arrays.asList(first, null, invalid, third));

        assertEquals(2, result.size());
        assertEquals("Primera", result.get(0).getTitle());
        assertEquals("Tercera", result.get(1).getTitle());
    }

    @Test
    @DisplayName("Debe mantener intacto un titulo de 80 caracteres")
    void shouldKeepTitleWithExactlyMaxLength() {
        String title = repeat('a', 80);
        Incidencia entity = incidentWithCoordinates(36.7213, -4.4214);
        entity.setTitle(title);

        IncidentMapResponseV2 dto = mapper.toDto(entity);

        assertNotNull(dto);
        assertEquals(80, dto.getTitle().length());
        assertEquals(title, dto.getTitle());
    }

    @Test
    @DisplayName("Debe truncar a 80 caracteres con elipsis un titulo de 81 caracteres")
    void shouldTruncateTitleLongerThanMaxLength() {
        String title = repeat('b', 81);
        Incidencia entity = incidentWithCoordinates(36.7213, -4.4214);
        entity.setTitle(title);

        IncidentMapResponseV2 dto = mapper.toDto(entity);

        assertNotNull(dto);
        assertEquals(80, dto.getTitle().length());
        assertEquals(title.substring(0, 79) + "\u2026", dto.getTitle());
        assertTrue(dto.getTitle().endsWith("\u2026"));
    }

    @Test
    @DisplayName("Debe truncar titulos muy largos a 80 caracteres con elipsis")
    void shouldTruncateVeryLongTitle() {
        String title = repeat('c', 200);
        Incidencia entity = incidentWithCoordinates(36.7213, -4.4214);
        entity.setTitle(title);

        IncidentMapResponseV2 dto = mapper.toDto(entity);

        assertNotNull(dto);
        assertEquals(80, dto.getTitle().length());
        assertEquals(title.substring(0, 79) + "\u2026", dto.getTitle());
    }

    @Test
    @DisplayName("Debe mantener nulo el titulo cuando la entidad no tiene titulo")
    void shouldKeepNullTitle() {
        Incidencia entity = incidentWithCoordinates(36.7213, -4.4214);
        entity.setTitle(null);

        IncidentMapResponseV2 dto = mapper.toDto(entity);

        assertNotNull(dto);
        assertNull(dto.getTitle());
    }

    @Test
    @DisplayName("Debe redondear coordenadas a cuatro decimales y convertir la fecha a dia UTC")
    void shouldRoundCoordinatesAndUseUtcDate() {
        Incidencia entity = incidentWithCoordinates(36.721264, -4.421456);
        entity.setCreatedAt(OffsetDateTime.parse("2026-11-26T00:30:00+01:00"));

        IncidentMapResponseV2 dto = mapper.toDto(entity);

        assertNotNull(dto);
        assertEquals(36.7213, dto.getLatitude());
        assertEquals(-4.4215, dto.getLongitude());
        assertEquals("2026-11-25", dto.getCreatedAt());
    }

    @Test
    @DisplayName("Debe conservar sin codificar las categorias ausentes del diccionario")
    void shouldKeepUnknownCategoryUnchanged() {
        Incidencia entity = incidentWithCoordinates(36.7213, -4.4214);
        entity.setCategory("Vias Publicas");

        assertEquals("Vias Publicas", mapper.toDto(entity).getCategory());
    }

    @Test
    @DisplayName("Debe codificar los estados finales y la prioridad critica")
    void shouldEncodeFinalStatusAndCriticalPriority() {
        Incidencia entity = incidentWithCoordinates(36.7213, -4.4214);
        entity.setStatus(EstadoIncidencia.CLOSED);
        entity.setPriority(PrioridadIncidencia.CRITICAL);

        IncidentMapResponseV2 dto = mapper.toDto(entity);

        assertNotNull(dto);
        assertEquals("C", dto.getStatus());
        assertEquals("C", dto.getPriority());
    }

    /**
     * Crea una incidencia con las coordenadas indicadas y datos minimos para el mapeo.
     *
     * @param latitude  Latitud de la incidencia.
     * @param longitude Longitud de la incidencia.
     * @return Entidad de incidencia preparada para el mapeo.
     */
    private Incidencia incidentWithCoordinates(Double latitude, Double longitude) {
        Incidencia entity = new Incidencia();
        entity.setPublicId(UUID.randomUUID());
        entity.setTitle("Incidencia de prueba");
        entity.setCategory("ALUMBRADO");
        entity.setLatitude(latitude);
        entity.setLongitude(longitude);
        entity.setStatus(EstadoIncidencia.REPORTED);
        entity.setPriority(PrioridadIncidencia.MEDIUM);
        entity.setCreatedAt(OffsetDateTime.parse("2026-11-26T10:15:30+01:00"));
        return entity;
    }

    /**
     * Genera una cadena repitiendo un caracter el numero de veces indicado.
     *
     * @param character Caracter a repetir.
     * @param times     Numero de repeticiones.
     * @return Cadena resultante.
     */
    private String repeat(char character, int times) {
        return String.valueOf(character).repeat(times);
    }
}
