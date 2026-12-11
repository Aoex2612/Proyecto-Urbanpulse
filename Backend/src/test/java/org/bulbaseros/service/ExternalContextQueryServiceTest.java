package org.bulbaseros.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.bulbaseros.client.ExternalDataClient;
import org.bulbaseros.dto.ReverseGeocodeResponse;
import org.bulbaseros.dto.external.EmtArrivalResponse;
import org.bulbaseros.dto.external.EmtBlock;
import org.bulbaseros.dto.external.EmtStopResponse;
import org.bulbaseros.dto.external.ExternalContextResponse;
import org.bulbaseros.dto.external.IncidentExternalContextResponse;
import org.bulbaseros.dto.external.WeatherSnapshot;
import org.bulbaseros.dto.v2.IncidentResponseV2;
import org.bulbaseros.exception.IncidentNotFoundException;
import org.bulbaseros.mappers.ExternalContextMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias de {@link ExternalContextQueryService}.
 *
 * <p>Cubre la composicion del contexto externo con territorio, la degradacion
 * controlada a bloques vacios y la propagacion de incidencia inexistente.</p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ExternalContextQueryService - Composicion y degradacion del contexto externo")
class ExternalContextQueryServiceTest {

    @Mock
    private IncidentService incidentService;

    @Mock
    private ExternalDataClient externalDataClient;

    @Mock
    private MalagaOpenDataService malagaOpenDataService;

    private ExternalContextQueryService queryService;

    private UUID publicId;

    @BeforeEach
    void setUp() {
        queryService = new ExternalContextQueryService(
                incidentService,
                externalDataClient,
                malagaOpenDataService,
                new ExternalContextMapper()
        );
        publicId = UUID.randomUUID();
    }

    @Test
    @DisplayName("Debe componer meteorologia, EMT y territorio cuando todas las fuentes responden")
    void shouldComposeWeatherEmtAndTerritory() {
        when(incidentService.getIncidentByPublicId(publicId)).thenReturn(incident(36.7196, -4.4200));
        when(malagaOpenDataService.isWithinMalagaBounds(36.7196, -4.4200)).thenReturn(true);
        when(externalDataClient.fetchContext(36.7196, -4.4200, 1000)).thenReturn(Optional.of(externalContext()));
        when(malagaOpenDataService.resolveLocation(36.7196, -4.4200))
                .thenReturn(new ReverseGeocodeResponse("Alameda Principal", "Centro", "Soho"));

        IncidentExternalContextResponse result = queryService.getExternalContext(publicId);

        assertEquals(22.0, result.getWeather().getTemperature());
        assertEquals(1, result.getEmt().getStops().size());
        assertEquals("Centro", result.getDistrict());
        assertEquals("Soho", result.getNeighborhood());
    }

    @Test
    @DisplayName("Debe degradar a bloques vacios y territorio nulo cuando las fuentes externas fallan")
    void shouldDegradeToEmptyBlocksWhenExternalSourcesFail() {
        when(incidentService.getIncidentByPublicId(publicId)).thenReturn(incident(36.7196, -4.4200));
        when(malagaOpenDataService.isWithinMalagaBounds(36.7196, -4.4200)).thenReturn(true);
        when(externalDataClient.fetchContext(anyDouble(), anyDouble(), anyInt())).thenReturn(Optional.empty());
        when(malagaOpenDataService.resolveLocation(36.7196, -4.4200))
                .thenReturn(new ReverseGeocodeResponse(null, null, null));

        IncidentExternalContextResponse result = queryService.getExternalContext(publicId);

        assertNull(result.getWeather());
        assertNotNull(result.getEmt());
        assertTrue(result.getEmt().getStops().isEmpty());
        assertNull(result.getDistrict());
        assertNull(result.getNeighborhood());
    }

    @Test
    @DisplayName("Debe devolver contexto vacio sin consultar fuentes externas si faltan coordenadas")
    void shouldReturnEmptyContextWhenCoordinatesAreMissing() {
        when(incidentService.getIncidentByPublicId(publicId)).thenReturn(incident(null, null));

        IncidentExternalContextResponse result = queryService.getExternalContext(publicId);

        assertNull(result.getWeather());
        assertTrue(result.getEmt().getStops().isEmpty());
        verifyNoInteractions(externalDataClient, malagaOpenDataService);
    }

    @Test
    @DisplayName("Debe propagar errores de incidencia inexistente desde el servicio de incidencias")
    void shouldPropagateIncidentNotFound() {
        when(incidentService.getIncidentByPublicId(publicId))
                .thenThrow(new IncidentNotFoundException("Incidencia no encontrada"));

        assertThrows(IncidentNotFoundException.class, () -> queryService.getExternalContext(publicId));
        verifyNoInteractions(externalDataClient, malagaOpenDataService);
    }

    /**
     * Construye un detalle de incidencia con las coordenadas indicadas.
     *
     * @param latitude  latitud
     * @param longitude longitud
     * @return DTO del detalle de incidencia
     */
    private IncidentResponseV2 incident(Double latitude, Double longitude) {
        return IncidentResponseV2.builder()
                .id(publicId.toString())
                .latitude(latitude)
                .longitude(longitude)
                .build();
    }

    /**
     * Construye una respuesta externa completa con meteorologia y una parada de EMT.
     *
     * @return respuesta externa de prueba
     */
    private ExternalContextResponse externalContext() {
        return ExternalContextResponse.builder()
                .weather(WeatherSnapshot.builder()
                        .temperature(22.0)
                        .precipitation(0.0)
                        .windSpeed(10.0)
                        .skyState("Despejado")
                        .observedAt(Instant.parse("2026-12-05T10:00:00Z"))
                        .build())
                .emt(EmtBlock.builder()
                        .stops(List.of(EmtStopResponse.builder()
                                .stopCode("101")
                                .name("Alameda Principal")
                                .lines(List.of("1"))
                                .distanceMeters(120.0)
                                .arrivals(List.of(EmtArrivalResponse.builder()
                                        .line("1")
                                        .destination("Centro")
                                        .minutes(4)
                                        .observedAt(Instant.parse("2026-12-05T10:00:00Z"))
                                        .build()))
                                .build()))
                        .build())
                .build();
    }
}
