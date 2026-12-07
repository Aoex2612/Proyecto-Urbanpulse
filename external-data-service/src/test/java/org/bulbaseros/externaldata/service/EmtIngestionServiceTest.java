package org.bulbaseros.externaldata.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.bulbaseros.externaldata.client.EmtClient;
import org.bulbaseros.externaldata.document.EmtArrival;
import org.bulbaseros.externaldata.document.EmtStop;
import org.bulbaseros.externaldata.exception.EmtClientException;
import org.bulbaseros.externaldata.repository.EmtArrivalRepository;
import org.bulbaseros.externaldata.repository.EmtStopRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;

/**
 * Pruebas unitarias de {@link EmtIngestionService}.
 */
@ExtendWith(MockitoExtension.class)
class EmtIngestionServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-05T12:20:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Mock
    private EmtClient emtClient;

    @Mock
    private EmtStopRepository stopRepository;

    @Mock
    private EmtArrivalRepository arrivalRepository;

    private SimpleMeterRegistry meterRegistry;

    private EmtIngestionService service;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        service = new EmtIngestionService(
                emtClient, stopRepository, arrivalRepository, CLOCK, meterRegistry);
    }

    @Test
    void catalogoCorrectoHaceUpsertYEliminaSoloLasParadasObsoletas() {
        EmtStop existing = stop("id-101", "101", "Alameda Principal");
        EmtStop obsolete = stop("id-202", "202", "Parada antigua");
        EmtStop fresh = stop(null, "101", "Alameda Principal actualizada");
        EmtStop added = stop(null, "303", "Nueva parada");
        when(emtClient.fetchStops()).thenReturn(List.of(fresh, added));
        when(stopRepository.findAll()).thenReturn(List.of(existing, obsolete));
        when(emtClient.fetchArrivalsByStop(anyList())).thenReturn(Map.of());

        service.refresh();

        assertThat(fresh.getId()).isEqualTo("id-101");
        assertThat(added.getId()).isNull();
        verify(stopRepository).saveAll(List.of(fresh, added));
        verify(stopRepository).deleteAll(List.of(obsolete));
        assertThat(meterRegistry.counter("external.data.emt.ingestion", "result", "success")
                .count()).isEqualTo(1.0);
    }

    @Test
    void unFalloDeCatalogoNoBorraNiSobrescribeLasParadasPrevias() {
        EmtStop existing = stop("id-101", "101", "Alameda Principal");
        when(emtClient.fetchStops()).thenThrow(new EmtClientException("EMT no disponible"));
        when(stopRepository.findAll()).thenReturn(List.of(existing));
        when(emtClient.fetchArrivalsByStop(anyList())).thenReturn(Map.of());

        service.refresh();

        verify(stopRepository, never()).saveAll(anyList());
        verify(stopRepository, never()).deleteAll(anyList());
    }

    @Test
    void unCatalogoVacioNoBorraLasParadasPrevias() {
        EmtStop existing = stop("id-101", "101", "Alameda Principal");
        when(emtClient.fetchStops()).thenReturn(List.of());
        when(stopRepository.findAll()).thenReturn(List.of(existing));
        when(emtClient.fetchArrivalsByStop(anyList())).thenReturn(Map.of());

        service.refresh();

        verify(stopRepository, never()).saveAll(anyList());
        verify(stopRepository, never()).deleteAll(anyList());
    }

    @Test
    void elFalloDeLlegadasDeUnaParadaNoBorraLasAnterioresNiAbortaLasDemas() {
        EmtStop first = stop("id-101", "101", "Alameda Principal");
        EmtStop second = stop("id-202", "202", "Parada sin respuesta");
        EmtArrival arrival = EmtArrival.builder()
                .stopCode("101")
                .line("1")
                .destination("Centro")
                .minutes(3)
                .observedAt(NOW)
                .build();
        when(emtClient.fetchStops()).thenReturn(List.of());
        when(stopRepository.findAll()).thenReturn(List.of(first, second));
        when(emtClient.fetchArrivalsByStop(anyList()))
                .thenReturn(Map.of("101", List.of(arrival)));

        service.refresh();

        verify(arrivalRepository).deleteByStopCode("101");
        verify(arrivalRepository).saveAll(List.of(arrival));
        verify(arrivalRepository, never()).deleteByStopCode("202");
        verify(arrivalRepository).deleteByObservedAtBefore(NOW.minus(Duration.ofHours(1)));
    }

    private static EmtStop stop(String id, String stopCode, String name) {
        return EmtStop.builder()
                .id(id)
                .stopCode(stopCode)
                .name(name)
                .location(new GeoJsonPoint(-4.4212, 36.7213))
                .lines(List.of("1"))
                .fetchedAt(NOW)
                .build();
    }
}
