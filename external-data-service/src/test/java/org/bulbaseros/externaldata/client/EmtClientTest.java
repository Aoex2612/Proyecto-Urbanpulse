package org.bulbaseros.externaldata.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Executor;
import org.bulbaseros.externaldata.document.EmtArrival;
import org.bulbaseros.externaldata.document.EmtStop;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

/**
 * Pruebas unitarias del cliente de EMT con {@link MockRestServiceServer}.
 */
class EmtClientTest {

    private static final String CATALOG_URL = "http://emt.test/catalogo.geojson";
    private static final String ARRIVALS_URL = "http://emt.test/arrivals?stopCode={stopCode}";
    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-12-05T12:20:00Z"), ZoneOffset.UTC);

    private MockRestServiceServer server;
    private EmtClient client;

    @BeforeEach
    void setUp() {
        RestTemplate restTemplate = new RestTemplate();
        server = MockRestServiceServer.bindTo(restTemplate).build();
        Executor executor = Runnable::run;
        client = new EmtClient(
                restTemplate, new ObjectMapper(), CLOCK, executor, CATALOG_URL, ARRIVALS_URL);
    }

    @Test
    void catalogoValidoDeduplicaParadasYAgregaLineas() {
        server.expect(requestTo(CATALOG_URL))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(fixture("catalogo-valido.json"), MediaType.APPLICATION_JSON));

        List<EmtStop> stops = client.fetchStops();

        assertThat(stops).hasSize(2);
        EmtStop alameda = stops.get(0);
        assertThat(alameda.getStopCode()).isEqualTo("101");
        assertThat(alameda.getName()).isEqualTo("Alameda Principal");
        assertThat(alameda.getLocation().getX()).isEqualTo(-4.4212);
        assertThat(alameda.getLocation().getY()).isEqualTo(36.7213);
        assertThat(alameda.getLines()).containsExactly("1", "37", "C2");
        assertThat(alameda.getFetchedAt()).isEqualTo(CLOCK.instant());

        EmtStop marina = stops.get(1);
        assertThat(marina.getStopCode()).isEqualTo("202");
        assertThat(marina.getLines()).containsExactly("3", "11");
        server.verify();
    }

    @Test
    void catalogoIncompletoDescartaRegistrosInvalidos() {
        server.expect(requestTo(CATALOG_URL))
                .andRespond(withSuccess(fixture("catalogo-incompleto.json"),
                        MediaType.APPLICATION_JSON));

        List<EmtStop> stops = client.fetchStops();

        assertThat(stops).hasSize(1);
        assertThat(stops.get(0).getStopCode()).isEqualTo("305");
        assertThat(stops.get(0).getLocation().getX()).isEqualTo(-4.4500);
        assertThat(stops.get(0).getLocation().getY()).isEqualTo(36.7150);
        assertThat(stops.get(0).getLines()).containsExactly("7");
        server.verify();
    }

    @Test
    void coordenadasFueraDeMalagaSeDescartan() {
        server.expect(requestTo(CATALOG_URL))
                .andRespond(withSuccess(fixture("catalogo-fuera-malaga.json"),
                        MediaType.APPLICATION_JSON));

        List<EmtStop> stops = client.fetchStops();

        assertThat(stops).extracting(EmtStop::getStopCode).containsExactly("403");
        server.verify();
    }

    @Test
    void catalogoRealEnArrayDeLineasAgrupaParadasPorCodigo() {
        String json = "[{\"codLineaStr\":\"1\",\"paradas\":["
                + "{\"parada\":{\"codParada\":152,\"nombreParada\":\"Postas\",\"latitud\":36.73,\"longitud\":-4.42}},"
                + "{\"parada\":{\"codParada\":153,\"nombreParada\":\"Emilio Diaz\",\"latitud\":36.73,\"longitud\":-4.42}}]},"
                + "{\"codLineaStr\":\"37\",\"paradas\":["
                + "{\"parada\":{\"codParada\":152,\"nombreParada\":\"Postas\",\"latitud\":36.73,\"longitud\":-4.42}}]}]";
        server.expect(requestTo(CATALOG_URL))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        List<EmtStop> stops = client.fetchStops();

        assertThat(stops).extracting(EmtStop::getStopCode).containsExactly("152", "153");
        assertThat(stops.get(0).getLines()).containsExactly("1", "37");
        assertThat(stops.get(1).getLines()).containsExactly("1");
        server.verify();
    }

    @Test
    void catalogoConFormatoInesperadoDevuelveListaVacia() {
        server.expect(requestTo(CATALOG_URL))
                .andRespond(withSuccess("{\"estado\":\"ok\"}", MediaType.APPLICATION_JSON));

        assertThat(client.fetchStops()).isEmpty();
        server.verify();
    }

    @Test
    void llegadasValidasAceptanVariasFormasDeJson() {
        server.expect(requestTo("http://emt.test/arrivals?stopCode=101"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(fixture("llegadas-valida.json"),
                        MediaType.APPLICATION_JSON));

        List<EmtArrival> arrivals = client.fetchArrivals("101");

        assertThat(arrivals).hasSize(3);
        assertThat(arrivals.get(0).getLine()).isEqualTo("1");
        assertThat(arrivals.get(0).getDestination()).isEqualTo("Alameda Principal");
        assertThat(arrivals.get(0).getMinutes()).isEqualTo(3);
        assertThat(arrivals.get(1).getLine()).isEqualTo("37");
        assertThat(arrivals.get(1).getMinutes()).isEqualTo(7);
        assertThat(arrivals.get(2).getLine()).isEqualTo("C2");
        assertThat(arrivals.get(2).getDestination()).isNull();
        assertThat(arrivals).allMatch(a -> a.getStopCode().equals("101"));
        assertThat(arrivals).allMatch(a -> a.getObservedAt().equals(CLOCK.instant()));
        server.verify();
    }

    @Test
    void llegadasConFormatoInesperadoDevuelvenListaVacia() {
        server.expect(requestTo("http://emt.test/arrivals?stopCode=101"))
                .andRespond(withSuccess(fixture("llegadas-formato-inesperado.json"),
                        MediaType.APPLICATION_JSON));

        assertThat(client.fetchArrivals("101")).isEmpty();
        server.verify();
    }

    private String fixture(String name) {
        try (InputStream in = getClass().getResourceAsStream("/fixtures/emt/" + name)) {
            if (in == null) {
                throw new IllegalStateException("No se encontro la fixture " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
