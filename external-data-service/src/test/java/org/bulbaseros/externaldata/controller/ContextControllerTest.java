package org.bulbaseros.externaldata.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import org.bulbaseros.externaldata.dto.ContextResponse;
import org.bulbaseros.externaldata.dto.EmtArrivalResponse;
import org.bulbaseros.externaldata.dto.EmtBlockResponse;
import org.bulbaseros.externaldata.dto.EmtStopResponse;
import org.bulbaseros.externaldata.dto.PageResponse;
import org.bulbaseros.externaldata.dto.WeatherResponse;
import org.bulbaseros.externaldata.security.InternalApiKeyFilter;
import org.bulbaseros.externaldata.service.ContextService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Pruebas MockMvc de {@link ContextController} con el servicio y la seguridad
 * interna activos, sin depender de MongoDB.
 */
@WebMvcTest(ContextController.class)
@TestPropertySource(properties = "external-data.internal-api-key=clave-prueba")
class ContextControllerTest {

    private static final String API_KEY = "clave-prueba";
    private static final String LAT = "36.7213";
    private static final String LON = "-4.4212";
    private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ContextService contextService;

    @Test
    void devuelveElContextoCompleto() throws Exception {
        ContextResponse response = ContextResponse.builder()
                .weather(WeatherResponse.builder()
                        .temperature(18.5)
                        .precipitation(0.0)
                        .windSpeed(12.0)
                        .skyState("Despejado")
                        .observedAt(NOW)
                        .build())
                .emt(EmtBlockResponse.builder()
                        .stops(List.of(stop("101", 120.0)))
                        .build())
                .build();
        when(contextService.getContext(any(), any(), any())).thenReturn(response);

        mockMvc.perform(get("/api/v1/context")
                        .param("latitude", LAT)
                        .param("longitude", LON)
                        .param("radiusMeters", "1000")
                        .header(InternalApiKeyFilter.HEADER, API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weather.temperature").value(18.5))
                .andExpect(jsonPath("$.weather.skyState").value("Despejado"))
                .andExpect(jsonPath("$.emt.stops[0].stopCode").value("101"))
                .andExpect(jsonPath("$.emt.stops[0].arrivals[0].line").value("1"));
    }

    @Test
    void devuelveElBloqueEmtVacioCuandoNoHayDatosFrescos() throws Exception {
        ContextResponse response = ContextResponse.builder()
                .weather(WeatherResponse.builder().temperature(18.5).observedAt(NOW).build())
                .emt(EmtBlockResponse.builder().stops(List.of()).build())
                .build();
        when(contextService.getContext(any(), any(), any())).thenReturn(response);

        mockMvc.perform(get("/api/v1/context")
                        .param("latitude", LAT)
                        .param("longitude", LON)
                        .header(InternalApiKeyFilter.HEADER, API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emt.stops").isEmpty());
    }

    @Test
    void coordenadasFueraDeMalagaDevuelven200ConBloquesVacios() throws Exception {
        ContextResponse response = ContextResponse.builder()
                .emt(EmtBlockResponse.builder().stops(List.of()).build())
                .build();
        when(contextService.getContext(any(), any(), any())).thenReturn(response);

        mockMvc.perform(get("/api/v1/context")
                        .param("latitude", "40.4168")
                        .param("longitude", "-3.7038")
                        .header(InternalApiKeyFilter.HEADER, API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weather").doesNotExist())
                .andExpect(jsonPath("$.emt.stops").isEmpty());
    }

    @Test
    void devuelve400AnteParametrosSintacticamenteInvalidos() throws Exception {
        mockMvc.perform(get("/api/v1/context")
                        .param("latitude", "no-es-un-numero")
                        .param("longitude", LON)
                        .header(InternalApiKeyFilter.HEADER, API_KEY))
                .andExpect(status().isBadRequest());
    }

    @Test
    void devuelveElListadoPaginadoDeParadas() throws Exception {
        PageResponse<EmtStopResponse> page = PageResponse.<EmtStopResponse>builder()
                .content(List.of(stop("101", 120.0), stop("102", 340.0)))
                .page(1)
                .size(2)
                .totalElements(5)
                .totalPages(3)
                .build();
        when(contextService.getStops(any(), any(), any(), eq(1), eq(2))).thenReturn(page);

        mockMvc.perform(get("/api/v1/emt/stops")
                        .param("latitude", LAT)
                        .param("longitude", LON)
                        .param("page", "1")
                        .param("size", "2")
                        .header(InternalApiKeyFilter.HEADER, API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].stopCode").value("101"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3));
    }

    @Test
    void devuelveLasLlegadasDeUnaParada() throws Exception {
        when(contextService.getArrivals("101")).thenReturn(List.of(
                EmtArrivalResponse.builder()
                        .line("1")
                        .destination("Centro")
                        .minutes(3)
                        .observedAt(NOW)
                        .build()));

        mockMvc.perform(get("/api/v1/emt/stops/101/arrivals")
                        .header(InternalApiKeyFilter.HEADER, API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].line").value("1"))
                .andExpect(jsonPath("$[0].destination").value("Centro"))
                .andExpect(jsonPath("$[0].minutes").value(3));
    }

    @Test
    void rechazaLasPeticionesSinCabeceraInterna() throws Exception {
        mockMvc.perform(get("/api/v1/context")
                        .param("latitude", LAT)
                        .param("longitude", LON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aceptaLasPeticionesConCabeceraInterna() throws Exception {
        when(contextService.getContext(any(), any(), any()))
                .thenReturn(ContextResponse.builder()
                        .emt(EmtBlockResponse.builder().stops(List.of()).build())
                        .build());

        mockMvc.perform(get("/api/v1/context")
                        .param("latitude", LAT)
                        .param("longitude", LON)
                        .header(InternalApiKeyFilter.HEADER, API_KEY))
                .andExpect(status().isOk());
    }

    private static EmtStopResponse stop(String stopCode, double distanceMeters) {
        return EmtStopResponse.builder()
                .stopCode(stopCode)
                .name("Parada " + stopCode)
                .lines(List.of("1"))
                .distanceMeters(distanceMeters)
                .arrivals(List.of(EmtArrivalResponse.builder()
                        .line("1")
                        .destination("Centro")
                        .minutes(3)
                        .observedAt(NOW)
                        .build()))
                .build();
    }
}
