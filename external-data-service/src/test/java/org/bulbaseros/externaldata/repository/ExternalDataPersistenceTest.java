package org.bulbaseros.externaldata.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.bulbaseros.externaldata.document.AemetWeather;
import org.bulbaseros.externaldata.document.EmtArrival;
import org.bulbaseros.externaldata.document.EmtStop;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.data.mongo.DataMongoTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.Metrics;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Pruebas de persistencia de los documentos y repositorios de datos externos
 * contra un MongoDB real en Testcontainers.
 *
 * <p>Se omiten automáticamente si Docker no está disponible.</p>
 */
@DataMongoTest(properties = "spring.data.mongodb.auto-index-creation=true")
@Testcontainers(disabledWithoutDocker = true)
class ExternalDataPersistenceTest {

    /** Contenedor MongoDB 7 compartido por las pruebas. */
    @Container
    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7.0");

    /**
     * Apunta Spring Data MongoDB al contenedor.
     *
     * @param registry registro de propiedades dinámicas
     */
    @DynamicPropertySource
    static void mongoProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", MONGO::getReplicaSetUrl);
    }

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private EmtStopRepository stopRepository;

    @Autowired
    private EmtArrivalRepository arrivalRepository;

    @Autowired
    private AemetWeatherRepository weatherRepository;

    @BeforeEach
    void cleanCollections() {
        stopRepository.deleteAll();
        arrivalRepository.deleteAll();
        weatherRepository.deleteAll();
    }

    @Test
    void creaIndicesGeoespacialesUnicosYDeLimpieza() {
        List<Document> stopIndexes = indexes("emt_stops");
        assertThat(stopIndexes).anySatisfy(index -> {
            assertThat(index.getString("name")).isEqualTo("stop_code_unique");
            assertThat(index.getBoolean("unique")).isTrue();
        });
        assertThat(stopIndexes).anySatisfy(index ->
                assertThat(index.get("key", Document.class).getString("location")).isEqualTo("2dsphere"));

        List<Document> arrivalIndexes = indexes("emt_arrivals");
        assertThat(arrivalIndexes).anySatisfy(index -> {
            assertThat(index.getString("name")).isEqualTo("stop_observed");
            assertThat(index.get("key", Document.class).keySet())
                    .containsExactly("stopCode", "observedAt");
        });
        assertThat(arrivalIndexes).anySatisfy(index -> {
            assertThat(index.getString("name")).isEqualTo("observed_at_ttl");
            assertThat(index.get("expireAfterSeconds", Number.class).longValue()).isEqualTo(3600L);
        });

        assertThat(indexes("aemet_weather")).anySatisfy(index -> {
            assertThat(index.getString("name")).isEqualTo("municipality_code_unique");
            assertThat(index.getBoolean("unique")).isTrue();
        });
    }

    @Test
    void consultaPorCercaniaDevuelveParadasOrdenadasPorDistancia() {
        Instant now = Instant.now();
        stopRepository.save(stop("P3", -4.4230, 36.7210, now));
        stopRepository.save(stop("P1", -4.4210, 36.7200, now));
        stopRepository.save(stop("P2", -4.4220, 36.7205, now));
        stopRepository.save(stop("LEJOS", -4.5000, 36.8000, now));

        List<EmtStop> nearby = stopRepository.findByLocationNear(
                new GeoJsonPoint(-4.4200, 36.7195), new Distance(1, Metrics.KILOMETERS));

        assertThat(nearby).extracting(EmtStop::getStopCode)
                .containsExactly("P1", "P2", "P3");
    }

    @Test
    void consultaPorCercaniaEstaPaginada() {
        Instant now = Instant.now();
        stopRepository.save(stop("P1", -4.4210, 36.7200, now));
        stopRepository.save(stop("P2", -4.4220, 36.7205, now));
        stopRepository.save(stop("P3", -4.4230, 36.7210, now));

        Page<EmtStop> page = stopRepository.findByLocationNear(
                new GeoJsonPoint(-4.4200, 36.7195),
                new Distance(1, Metrics.KILOMETERS),
                PageRequest.of(0, 2));

        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent()).hasSize(2);
    }

    @Test
    void eliminaLlegadasDeMasDeUnaHora() {
        Instant now = Instant.now();
        arrivalRepository.save(arrival("P1", now.minus(90, ChronoUnit.MINUTES)));
        arrivalRepository.save(arrival("P1", now.minus(2, ChronoUnit.HOURS)));
        arrivalRepository.save(arrival("P1", now.minus(1, ChronoUnit.MINUTES)));

        long deleted = arrivalRepository.deleteByObservedAtBefore(now.minus(1, ChronoUnit.HOURS));

        assertThat(deleted).isEqualTo(2);
        assertThat(arrivalRepository.findByStopCodeOrderByObservedAtDesc("P1")).hasSize(1);
    }

    @Test
    void recuperaPrediccionPorMunicipio() {
        weatherRepository.save(AemetWeather.builder()
                .municipalityCode("29067")
                .temperature(21.5)
                .precipitation(0.0)
                .windSpeed(12.0)
                .skyState("Despejado")
                .observedAt(Instant.now())
                .build());

        assertThat(weatherRepository.findByMunicipalityCode("29067"))
                .isPresent()
                .get()
                .extracting(AemetWeather::getTemperature)
                .isEqualTo(21.5);
    }

    private EmtStop stop(String code, double longitude, double latitude, Instant fetchedAt) {
        return EmtStop.builder()
                .stopCode(code)
                .name("Parada " + code)
                .location(new GeoJsonPoint(longitude, latitude))
                .lines(List.of("1", "2"))
                .fetchedAt(fetchedAt)
                .build();
    }

    private EmtArrival arrival(String stopCode, Instant observedAt) {
        return EmtArrival.builder()
                .stopCode(stopCode)
                .line("1")
                .destination("Centro")
                .minutes(5)
                .observedAt(observedAt)
                .build();
    }

    private List<Document> indexes(String collection) {
        Document cursor = mongoTemplate.getDb()
                .runCommand(new Document("listIndexes", collection))
                .get("cursor", Document.class);
        return cursor.getList("firstBatch", Document.class);
    }
}
