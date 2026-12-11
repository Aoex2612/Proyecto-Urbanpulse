package org.bulbaseros.externaldata.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.bulbaseros.externaldata.document.AemetWeather;
import org.bulbaseros.externaldata.exception.AemetClientException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

/**
 * Pruebas unitarias del cliente de AEMET con {@link MockRestServiceServer}.
 */
class AemetClientTest {

    private static final String BASE_URL = "http://aemet.test/opendata";
    private static final String MUNICIPALITY = "29067";
    private static final String API_KEY = "test-key";
    private static final String DATA_URL = "http://aemet.test/prediccion.json";
    private static final String FIRST_URL =
            BASE_URL + "/api/prediccion/especifica/municipio/horaria/29067?api_key=test-key";
    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-12-05T12:20:00Z"), ZoneOffset.UTC);

    private MockRestServiceServer server;
    private AemetClient client;

    @BeforeEach
    void setUp() {
        RestTemplate restTemplate = new RestTemplate();
        server = MockRestServiceServer.bindTo(restTemplate).build();
        client = new AemetClient(
                restTemplate, new ObjectMapper(), CLOCK, BASE_URL, MUNICIPALITY, API_KEY);
    }

    @Test
    void flujoDosPasosNormalizaLaHoraMasCercana() {
        server.expect(requestTo(FIRST_URL))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(fixture("respuesta-inicial-valida.json"),
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(DATA_URL))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(fixture("prediccion-valida.json"),
                        MediaType.APPLICATION_JSON));

        Optional<AemetWeather> result = client.fetchCurrentWeather();

        assertThat(result).isPresent();
        AemetWeather weather = result.get();
        assertThat(weather.getMunicipalityCode()).isEqualTo(MUNICIPALITY);
        assertThat(weather.getTemperature()).isEqualTo(21.5);
        assertThat(weather.getPrecipitation()).isEqualTo(0.5);
        assertThat(weather.getWindSpeed()).isEqualTo(12.0);
        assertThat(weather.getSkyState()).isEqualTo("Nuboso");
        assertThat(weather.getObservedAt()).isEqualTo(Instant.parse("2026-12-05T12:00:00Z"));
        server.verify();
    }

    @Test
    void respuestaIncompletaDevuelveVacioSinExcepcion() {
        server.expect(requestTo(FIRST_URL))
                .andRespond(withSuccess(fixture("respuesta-inicial-valida.json"),
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(DATA_URL))
                .andRespond(withSuccess(fixture("prediccion-incompleta.json"),
                        MediaType.APPLICATION_JSON));

        assertThat(client.fetchCurrentWeather()).isEmpty();
        server.verify();
    }

    @Test
    void prediccionCorruptaLanzaExcepcionControlada() {
        server.expect(requestTo(FIRST_URL))
                .andRespond(withSuccess(fixture("respuesta-inicial-valida.json"),
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(DATA_URL))
                .andRespond(withSuccess(fixture("prediccion-corrupta.json"),
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.fetchCurrentWeather())
                .isInstanceOf(AemetClientException.class);
        server.verify();
    }

    @Test
    void error401LanzaExcepcionControlada() {
        server.expect(requestTo(FIRST_URL))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.fetchCurrentWeather())
                .isInstanceOf(AemetClientException.class);
        server.verify();
    }

    @Test
    void error429LanzaExcepcionControlada() {
        server.expect(requestTo(FIRST_URL))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> client.fetchCurrentWeather())
                .isInstanceOf(AemetClientException.class);
        server.verify();
    }

    private String fixture(String name) {
        try (InputStream in = getClass().getResourceAsStream("/fixtures/aemet/" + name)) {
            if (in == null) {
                throw new IllegalStateException("No se encontro la fixture " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
