package org.bulbaseros.client;

import java.net.SocketTimeoutException;
import java.time.Instant;
import java.util.Optional;
import org.bulbaseros.dto.external.ExternalContextResponse;
import org.bulbaseros.service.resilience.CircuitBreaker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Pruebas unitarias de {@link ExternalDataClient}.
 *
 * <p>Verifica la deserialización del contrato del microservicio, el envío de la
 * cabecera interna y la degradación controlada a {@link Optional#empty()} ante
 * timeouts, errores HTTP y circuito abierto (RF-10).</p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
class ExternalDataClientTest {

    private static final String SERVICE_URL = "http://localhost:8081";
    private static final String CONTEXT_URL = SERVICE_URL + "/api/v1/context";

    private RestTemplate restTemplate;
    private MockRestServiceServer mockServer;
    private CircuitBreaker circuitBreaker;
    private ExternalDataClient client;

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
        mockServer = MockRestServiceServer.createServer(restTemplate);
        circuitBreaker = new CircuitBreaker();
        client = new ExternalDataClient(restTemplate, circuitBreaker);
    }

    @Test
    @DisplayName("Debe deserializar el contexto completo y enviar la clave interna en un 200 válido")
    void fetchContext_whenValidResponse_returnsDeserializedContext() {
        String json = """
                {
                    "weather": {
                        "temperature": 21.5,
                        "precipitation": 0.0,
                        "windSpeed": 12.0,
                        "skyState": "Despejado",
                        "observedAt": "2026-12-05T10:00:00Z"
                    },
                    "emt": {
                        "stops": [
                            {
                                "stopCode": "101",
                                "name": "Alameda Principal",
                                "lines": ["1", "C2"],
                                "distanceMeters": 120.5,
                                "arrivals": [
                                    {
                                        "line": "1",
                                        "destination": "Puerto",
                                        "minutes": 7,
                                        "observedAt": "2026-12-05T10:00:00Z"
                                    }
                                ]
                            }
                        ]
                    }
                }
                """;

        client.setInternalApiKey("clave-interna-test");
        mockServer.expect(requestTo(CONTEXT_URL
                        + "?latitude=36.7213&longitude=-4.4214&radiusMeters=1000"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Internal-Api-Key", "clave-interna-test"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        Optional<ExternalContextResponse> result = client.fetchContext(36.7213, -4.4214, 1000);

        mockServer.verify();
        assertThat(result).isPresent();
        ExternalContextResponse context = result.get();
        assertThat(context.getWeather().getTemperature()).isEqualTo(21.5);
        assertThat(context.getWeather().getSkyState()).isEqualTo("Despejado");
        assertThat(context.getWeather().getObservedAt()).isEqualTo(Instant.parse("2026-12-05T10:00:00Z"));
        assertThat(context.getEmt().getStops()).hasSize(1);
        assertThat(context.getEmt().getStops().get(0).getStopCode()).isEqualTo("101");
        assertThat(context.getEmt().getStops().get(0).getDistanceMeters()).isEqualTo(120.5);
        assertThat(context.getEmt().getStops().get(0).getArrivals().get(0).getMinutes()).isEqualTo(7);
    }

    @Test
    @DisplayName("Debe degradar a vacío cuando el servicio devuelve un error 500")
    void fetchContext_whenServerError_returnsEmpty() {
        mockServer.expect(requestTo(CONTEXT_URL
                        + "?latitude=36.7213&longitude=-4.4214&radiusMeters=1000"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withServerError());

        Optional<ExternalContextResponse> result = client.fetchContext(36.7213, -4.4214, 1000);

        mockServer.verify();
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("Debe degradar a vacío cuando la lectura supera el timeout")
    void fetchContext_whenTimeout_returnsEmpty() {
        mockServer.expect(requestTo(CONTEXT_URL
                        + "?latitude=36.7213&longitude=-4.4214&radiusMeters=1000"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        Optional<ExternalContextResponse> result = client.fetchContext(36.7213, -4.4214, 1000);

        mockServer.verify();
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("Debe degradar a vacío sin llamar al servicio cuando el circuito está abierto")
    void fetchContext_whenCircuitOpen_returnsEmptyWithoutRequest() {
        // Ventana de 1 petición: un único fallo abre el circuito.
        CircuitBreaker openBreaker = new CircuitBreaker(1, 0.5, 60_000L);
        openBreaker.recordFailure();
        ExternalDataClient openClient = new ExternalDataClient(restTemplate, openBreaker);

        Optional<ExternalContextResponse> result = openClient.fetchContext(36.7213, -4.4214, 1000);

        assertThat(result).isEmpty();
        assertThat(openBreaker.isOpen()).isTrue();
        mockServer.verify();
    }

    @Test
    @DisplayName("Debe conservar el timeout por defecto y aceptar uno configurable")
    void constructor_whenTimeoutConfigured_usesProvidedValue() {
        assertThat(client.getTimeoutMillis()).isEqualTo(ExternalDataClient.TIMEOUT_MILLIS);

        ExternalDataClient customClient = new ExternalDataClient(restTemplate, circuitBreaker, 2500);
        assertThat(customClient.getTimeoutMillis()).isEqualTo(2500);

        ExternalDataClient defaultedClient = new ExternalDataClient(restTemplate, circuitBreaker, 0);
        assertThat(defaultedClient.getTimeoutMillis()).isEqualTo(ExternalDataClient.TIMEOUT_MILLIS);
    }
}
