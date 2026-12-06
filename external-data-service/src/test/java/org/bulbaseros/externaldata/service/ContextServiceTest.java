package org.bulbaseros.externaldata.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.bulbaseros.externaldata.document.AemetWeather;
import org.bulbaseros.externaldata.document.EmtArrival;
import org.bulbaseros.externaldata.document.EmtStop;
import org.bulbaseros.externaldata.dto.ContextResponse;
import org.bulbaseros.externaldata.dto.EmtArrivalResponse;
import org.bulbaseros.externaldata.dto.EmtStopResponse;
import org.bulbaseros.externaldata.dto.PageResponse;
import org.bulbaseros.externaldata.mapper.ContextMapper;
import org.bulbaseros.externaldata.repository.AemetWeatherRepository;
import org.bulbaseros.externaldata.repository.EmtArrivalRepository;
import org.bulbaseros.externaldata.repository.EmtStopRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.Metrics;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;

/**
 * Pruebas unitarias de {@link ContextService} con repositorios mockeados.
 */
@ExtendWith(MockitoExtension.class)
class ContextServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final double LAT = 36.7213;
    private static final double LON = -4.4212;

    @Mock
    private AemetWeatherRepository weatherRepository;

    @Mock
    private EmtStopRepository stopRepository;

    @Mock
    private EmtArrivalRepository arrivalRepository;

    private ContextService service;

    @BeforeEach
    void setUp() {
        EmtFreshnessPolicy policy = new EmtFreshnessPolicy(CLOCK, Duration.ofMinutes(5).toMillis());
        service = new ContextService(weatherRepository, stopRepository, arrivalRepository,
                policy, new ContextMapper(), CLOCK, "29067", 1000);
    }

    @Test
    void usaUnKilometroPorDefectoCuandoNoSeIndicaRadio() {
        when(weatherRepository.findByMunicipalityCode("29067")).thenReturn(Optional.empty());
        when(stopRepository.findByLocationNear(any(), any())).thenReturn(List.of());

        service.getContext(LAT, LON, null);

        Distance distance = capturedRadius();
        assertThat(distance.getMetric()).isEqualTo(Metrics.KILOMETERS);
        assertThat(distance.getValue()).isCloseTo(1.0, org.assertj.core.data.Offset.offset(0.0001));
    }

    @Test
    void aplicaElRadioPersonalizadoIndicado() {
        when(weatherRepository.findByMunicipalityCode("29067")).thenReturn(Optional.empty());
        when(stopRepository.findByLocationNear(any(), any())).thenReturn(List.of());

        service.getContext(LAT, LON, 2500);

        Distance distance = capturedRadius();
        assertThat(distance.getValue()).isCloseTo(2.5, org.assertj.core.data.Offset.offset(0.0001));
    }

    @Test
    void ordenaLasParadasPorDistanciaAscendente() {
        EmtStop far = stop("301", 36.7300, -4.4212);
        EmtStop near = stop("101", 36.7218, -4.4212);
        when(weatherRepository.findByMunicipalityCode("29067")).thenReturn(Optional.empty());
        when(stopRepository.findByLocationNear(any(), any())).thenReturn(List.of(far, near));
        when(arrivalRepository.findByStopCodeOrderByObservedAtDesc(anyString()))
                .thenReturn(List.of(freshArrival("1")));

        ContextResponse response = service.getContext(LAT, LON, null);

        assertThat(response.getEmt().getStops())
                .extracting(stop -> stop.getStopCode())
                .containsExactly("101", "301");
        assertThat(response.getEmt().getStops().get(0).getDistanceMeters())
                .isLessThan(response.getEmt().getStops().get(1).getDistanceMeters());
    }

    @Test
    void devuelveBloquesVaciosSinErrorSiLasCoordenadasEstanFueraDeMalaga() {
        when(weatherRepository.findByMunicipalityCode("29067")).thenReturn(Optional.empty());

        ContextResponse response = service.getContext(40.4168, -3.7038, null);

        assertThat(response.getEmt().getStops()).isEmpty();
        assertThat(response.getWeather()).isNull();
        verify(stopRepository, never()).findByLocationNear(any(), any());
    }

    @Test
    void incluyeLaParadaConLlegadasVaciasCuandoNoHayLlegadasFrescas() {
        EmtStop stop = stop("101", 36.7218, -4.4212);
        when(weatherRepository.findByMunicipalityCode("29067")).thenReturn(Optional.empty());
        when(stopRepository.findByLocationNear(any(), any())).thenReturn(List.of(stop));
        when(arrivalRepository.findByStopCodeOrderByObservedAtDesc("101"))
                .thenReturn(List.of(staleArrival("1")));

        ContextResponse response = service.getContext(LAT, LON, null);

        assertThat(response.getEmt().getStops()).hasSize(1);
        assertThat(response.getEmt().getStops().get(0).getArrivals()).isEmpty();
    }

    @Test
    void sirveLaPrediccionAntiguaDeAemetSinCaducidad() {
        AemetWeather old = AemetWeather.builder()
                .municipalityCode("29067")
                .temperature(18.5)
                .precipitation(0.0)
                .windSpeed(12.0)
                .skyState("Despejado")
                .observedAt(NOW.minus(Duration.ofDays(10)))
                .build();
        when(weatherRepository.findByMunicipalityCode("29067")).thenReturn(Optional.of(old));
        when(stopRepository.findByLocationNear(any(), any())).thenReturn(List.of());

        ContextResponse response = service.getContext(LAT, LON, null);

        assertThat(response.getWeather()).isNotNull();
        assertThat(response.getWeather().getObservedAt()).isEqualTo(old.getObservedAt());
        assertThat(response.getEmt().getStops()).isEmpty();
    }

    @Test
    void listaParadasPaginadasConElTotalDeElementos() {
        EmtStop stop = stop("101", 36.7218, -4.4212);
        when(stopRepository.findByLocationNear(any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(stop), PageRequest.of(1, 20), 21));
        when(arrivalRepository.findByStopCodeOrderByObservedAtDesc("101"))
                .thenReturn(List.of(freshArrival("1")));

        PageResponse<EmtStopResponse> page = service.getStops(LAT, LON, null, 1, 20);

        assertThat(page.getPage()).isEqualTo(1);
        assertThat(page.getSize()).isEqualTo(20);
        assertThat(page.getTotalElements()).isEqualTo(21);
        assertThat(page.getContent()).extracting(EmtStopResponse::getStopCode)
                .containsExactly("101");
    }

    @Test
    void limitaElTamanoMaximoDePaginaACien() {
        when(stopRepository.findByLocationNear(any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 100), 0));

        service.getStops(LAT, LON, null, 0, 500);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(stopRepository).findByLocationNear(any(), any(), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(100);
    }

    @Test
    void devuelveUnaPaginaVaciaSiLasCoordenadasEstanFueraDeMalaga() {
        PageResponse<EmtStopResponse> page = service.getStops(40.4168, -3.7038, null, 0, 20);

        assertThat(page.getContent()).isEmpty();
        assertThat(page.getTotalElements()).isZero();
        verify(stopRepository, never()).findByLocationNear(any(), any(), any());
    }

    @Test
    void devuelveSoloLasLlegadasFrescasDeUnaParada() {
        when(arrivalRepository.findByStopCodeOrderByObservedAtDesc("101"))
                .thenReturn(List.of(freshArrival("1"), staleArrival("2")));

        List<EmtArrivalResponse> arrivals = service.getArrivals("101");

        assertThat(arrivals).extracting(EmtArrivalResponse::getLine).containsExactly("1");
    }

    @Test
    void calculaDistanciasConHaversine() {
        double meters = ContextService.haversine(36.7213, -4.4212, 36.7223, -4.4212);

        assertThat(meters).isCloseTo(111.2, org.assertj.core.data.Offset.offset(1.0));
    }

    private Distance capturedRadius() {
        ArgumentCaptor<Distance> captor = ArgumentCaptor.forClass(Distance.class);
        verify(stopRepository).findByLocationNear(any(), captor.capture());
        return captor.getValue();
    }

    private static EmtStop stop(String stopCode, double latitude, double longitude) {
        return EmtStop.builder()
                .stopCode(stopCode)
                .name("Parada " + stopCode)
                .location(new GeoJsonPoint(longitude, latitude))
                .lines(List.of("1"))
                .fetchedAt(NOW)
                .build();
    }

    private static EmtArrival freshArrival(String line) {
        return arrival(line, NOW.minus(Duration.ofMinutes(1)));
    }

    private static EmtArrival staleArrival(String line) {
        return arrival(line, NOW.minus(Duration.ofMinutes(6)));
    }

    private static EmtArrival arrival(String line, Instant observedAt) {
        return EmtArrival.builder()
                .stopCode("101")
                .line(line)
                .destination("Centro")
                .minutes(3)
                .observedAt(observedAt)
                .build();
    }
}
