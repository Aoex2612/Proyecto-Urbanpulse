package org.bulbaseros.service;

import org.bulbaseros.client.ExternalDataClient;
import org.bulbaseros.dto.ExternalObservationResponse;
import org.bulbaseros.dto.external.EmtBlock;
import org.bulbaseros.dto.external.ExternalContextResponse;
import org.bulbaseros.dto.external.WeatherSnapshot;
import org.bulbaseros.entity.ContextoIncidencia;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.ObservacionesExternas;
import org.bulbaseros.mappers.ExternalContextMapper;
import org.bulbaseros.mappers.UrbanContextMapper;
import org.bulbaseros.repository.ContextoIncidenciaRepository;
import org.bulbaseros.repository.ObservacionesExternasRepository;
import org.bulbaseros.service.resilience.CircuitBreaker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias de {@link ExternalContextService}.
 *
 * <p>Verifica la ingesta de meteorologia AEMET a traves de {@link ExternalDataClient}, la
 * persistencia de observaciones, la ingesta de trafico, el fallback silencioso y la
 * degradacion inmediata con el circuito abierto.</p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ExternalContextService - Pruebas Unitarias de Ingesta, Circuit Breaker y Fallback")
class ExternalContextServiceTest {

    @Mock
    private RestTemplate restTemplate;

    @Mock
    private CircuitBreaker circuitBreaker;

    @Mock
    private ObservacionesExternasRepository observacionesRepository;

    @Mock
    private ContextoIncidenciaRepository contextoIncidenciaRepository;

    @Mock
    private ExternalDataClient externalDataClient;

    private ExternalContextService externalContextService;

    private Incidencia testIncident;

    @BeforeEach
    void setUp() {
        externalContextService = new ExternalContextService(
                restTemplate,
                circuitBreaker,
                observacionesRepository,
                contextoIncidenciaRepository,
                new UrbanContextMapper(),
                externalDataClient,
                new ExternalContextMapper()
        );

        testIncident = new Incidencia();
        testIncident.setId(100L);
        testIncident.setTitle("Farola rota en Alameda Principal");
        testIncident.setLatitude(36.7196);
        testIncident.setLongitude(-4.4200);
    }

    @Test
    @DisplayName("Debe capturar la meteorologia de AEMET, persistir observaciones y retornar DTOs")
    void shouldCaptureAndSaveAemetWeatherContextSuccessfully() {
        when(circuitBreaker.allowExecution()).thenReturn(true);
        when(externalDataClient.fetchContext(36.7196, -4.4200, 1000))
                .thenReturn(Optional.of(aemetContext()));

        // Trafico no disponible: se omite sin afectar a la meteorologia
        when(restTemplate.getForEntity(contains("trafico"), eq(String.class)))
                .thenThrow(new ResourceAccessException("Traffic API unavailable"));

        when(observacionesRepository.save(any(ObservacionesExternas.class))).thenAnswer(invocation -> {
            ObservacionesExternas obs = invocation.getArgument(0);
            obs.setId(1L);
            return obs;
        });

        List<ExternalObservationResponse> result = externalContextService.captureAndSaveContext(testIncident);

        assertNotNull(result);
        assertEquals(3, result.size());
        verify(observacionesRepository, times(3)).save(any(ObservacionesExternas.class));
        verify(contextoIncidenciaRepository, times(3)).save(any(ContextoIncidencia.class));

        ExternalObservationResponse tempDto = result.stream()
                .filter(r -> "TEMPERATURE".equals(r.getMetricType()))
                .findFirst()
                .orElse(null);
        assertNotNull(tempDto);
        assertEquals(21.5, tempDto.getValueNum());
        assertEquals("AEMET", tempDto.getSource());
        assertTrue(result.stream().allMatch(r -> "AEMET".equals(r.getSource())));
    }

    @Test
    @DisplayName("Debe activar fallback silencioso y retornar lista vacia si el microservicio no responde")
    void shouldFallbackSilentlyWhenExternalServiceIsUnavailable() {
        when(circuitBreaker.allowExecution()).thenReturn(true);
        when(externalDataClient.fetchContext(anyDouble(), anyDouble(), anyInt())).thenReturn(Optional.empty());
        when(restTemplate.getForEntity(contains("trafico"), eq(String.class)))
                .thenThrow(new ResourceAccessException("Traffic API timeout"));

        List<ExternalObservationResponse> result = externalContextService.captureAndSaveContext(testIncident);

        assertNotNull(result);
        assertTrue(result.isEmpty());
        verify(observacionesRepository, never()).save(any());
        verify(contextoIncidenciaRepository, never()).save(any());
    }

    @Test
    @DisplayName("Debe conservar la ingesta de trafico aunque la meteorologia no este disponible")
    void shouldKeepTrafficObservationsWhenWeatherIsUnavailable() {
        when(circuitBreaker.allowExecution()).thenReturn(true);
        when(externalDataClient.fetchContext(anyDouble(), anyDouble(), anyInt())).thenReturn(Optional.empty());
        when(restTemplate.getForEntity(contains("trafico"), eq(String.class)))
                .thenReturn(new ResponseEntity<>("{\"features\":[]}", HttpStatus.OK));
        when(observacionesRepository.save(any(ObservacionesExternas.class))).thenAnswer(invocation -> {
            ObservacionesExternas obs = invocation.getArgument(0);
            obs.setId(2L);
            return obs;
        });

        List<ExternalObservationResponse> result = externalContextService.captureAndSaveContext(testIncident);

        assertEquals(1, result.size());
        assertEquals("TRAFFIC_LEVEL", result.get(0).getMetricType());
        verify(observacionesRepository, times(1)).save(any(ObservacionesExternas.class));
    }

    @Test
    @DisplayName("Debe omitir la llamada de trafico si el Circuit Breaker de malaga-open-data esta OPEN sin bloquear externalDataClient")
    void shouldDegradeImmediatelyWithoutNetworkCallWhenCircuitBreakerIsOpen() {
        when(circuitBreaker.allowExecution()).thenReturn(false);

        List<ExternalObservationResponse> result = externalContextService.captureAndSaveContext(testIncident);

        assertNotNull(result);
        assertTrue(result.isEmpty());
        verify(externalDataClient).fetchContext(testIncident.getLatitude(), testIncident.getLongitude(), 1000);
        verify(restTemplate, never()).getForEntity(anyString(), eq(String.class));
        verify(observacionesRepository, never()).save(any());
    }

    @Test
    @DisplayName("Debe retornar lista vacia si la incidencia es nula o carece de ID o coordenadas")
    void shouldReturnEmptyListWhenIncidentOrCoordinatesAreMissing() {
        assertTrue(externalContextService.captureAndSaveContext(null).isEmpty());

        Incidencia noId = new Incidencia();
        noId.setLatitude(36.7);
        noId.setLongitude(-4.4);
        assertTrue(externalContextService.captureAndSaveContext(noId).isEmpty());

        Incidencia noCoords = new Incidencia();
        noCoords.setId(1L);
        assertTrue(externalContextService.captureAndSaveContext(noCoords).isEmpty());
    }

    @Test
    @DisplayName("Debe recuperar observaciones por incidentId")
    void shouldRetrieveObservationsByIncidentId() {
        ObservacionesExternas obs = new ObservacionesExternas();
        obs.setId(10L);
        obs.setSource("AEMET");
        obs.setMetricType("TEMPERATURE");
        obs.setValueNum(21.0);
        obs.setObservedAt(OffsetDateTime.now());

        ContextoIncidencia ci = new ContextoIncidencia();
        ci.setObservation(obs);

        when(contextoIncidenciaRepository.findByIncidentId(100L)).thenReturn(List.of(ci));

        List<ExternalObservationResponse> dtos = externalContextService.getContextByIncidentId(100L);

        assertNotNull(dtos);
        assertEquals(1, dtos.size());
        assertEquals("TEMPERATURE", dtos.get(0).getMetricType());
        assertEquals(21.0, dtos.get(0).getValueNum());
    }

    @Test
    @DisplayName("Debe retornar lista vacia cuando no hay contexto para la incidencia o ID es nulo")
    void shouldReturnEmptyListWhenNoContextOrNullIncidentId() {
        assertTrue(externalContextService.getContextByIncidentId(null).isEmpty());

        when(contextoIncidenciaRepository.findByIncidentId(999L)).thenReturn(Collections.emptyList());
        assertTrue(externalContextService.getContextByIncidentId(999L).isEmpty());
    }

    @Test
    @DisplayName("Debe aislar los circuitos: fallos reales en external-data-service no impiden consultar trafico en malaga-open-data")
    void shouldIsolateWeatherAndTrafficCircuitBreakers() {
        RestTemplateBuilder builder = mock(RestTemplateBuilder.class);
        when(builder.requestFactory(any(java.util.function.Supplier.class))).thenReturn(builder);
        when(builder.connectTimeout(any(Duration.class))).thenReturn(builder);
        when(builder.readTimeout(any(Duration.class))).thenReturn(builder);
        when(builder.build()).thenReturn(restTemplate);

        CircuitBreaker externalDataCb = new CircuitBreaker("external-data-service", 1, 0.5, 60_000L, null);
        RestTemplate failingExternalTemplate = mock(RestTemplate.class);
        when(failingExternalTemplate.exchange(any(), eq(org.springframework.http.HttpMethod.GET), any(), eq(org.bulbaseros.dto.external.ExternalContextResponse.class)))
                .thenThrow(new org.springframework.web.client.ResourceAccessException("timeout"));
        ExternalDataClient realExternalDataClient = new ExternalDataClient(failingExternalTemplate, externalDataCb);

        CircuitBreaker malagaCb = new CircuitBreaker("malaga-open-data", 2, 0.5, 60_000L, null);

        ExternalContextService isolatedService = new ExternalContextService(
                builder,
                malagaCb,
                2000,
                3000,
                observacionesRepository,
                contextoIncidenciaRepository,
                new UrbanContextMapper(),
                realExternalDataClient,
                new ExternalContextMapper()
        );

        when(restTemplate.getForEntity(contains("trafico"), eq(String.class)))
                .thenReturn(new ResponseEntity<>("{\"features\":[]}", HttpStatus.OK));
        when(observacionesRepository.save(any(ObservacionesExternas.class))).thenAnswer(invocation -> {
            ObservacionesExternas obs = invocation.getArgument(0);
            obs.setId(99L);
            return obs;
        });

        List<ExternalObservationResponse> result = isolatedService.captureAndSaveContext(testIncident);

        assertTrue(externalDataCb.isOpen());
        assertFalse(malagaCb.isOpen());
        assertEquals(1, result.size());
        assertEquals("TRAFFIC_LEVEL", result.get(0).getMetricType());
        verifyNoInteractions(externalDataClient);
    }

    /**
     * Construye una respuesta externa con meteorologia completa y bloque EMT vacio.
     *
     * @return respuesta externa de prueba
     */
    private ExternalContextResponse aemetContext() {
        return ExternalContextResponse.builder()
                .weather(WeatherSnapshot.builder()
                        .temperature(21.5)
                        .precipitation(0.0)
                        .windSpeed(12.0)
                        .skyState("Despejado")
                        .observedAt(Instant.parse("2026-12-05T10:00:00Z"))
                        .build())
                .emt(EmtBlock.builder().stops(List.of()).build())
                .build();
    }
}
