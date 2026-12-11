package org.bulbaseros.externaldata.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.Optional;
import org.bulbaseros.externaldata.client.AemetClient;
import org.bulbaseros.externaldata.document.AemetWeather;
import org.bulbaseros.externaldata.exception.AemetClientException;
import org.bulbaseros.externaldata.repository.AemetWeatherRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Pruebas unitarias de {@link AemetIngestionService}.
 */
@ExtendWith(MockitoExtension.class)
class AemetIngestionServiceTest {

    private static final Instant OBSERVED_AT = Instant.parse("2026-12-05T12:00:00Z");

    @Mock
    private AemetClient aemetClient;

    @Mock
    private AemetWeatherRepository weatherRepository;

    private SimpleMeterRegistry meterRegistry;

    private AemetIngestionService service;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        service = new AemetIngestionService(aemetClient, weatherRepository, meterRegistry);
    }

    @Test
    void exitoActualizaLaPrediccionConservandoElIdExistente() {
        AemetWeather existing = AemetWeather.builder()
                .id("existing-id")
                .municipalityCode("29067")
                .temperature(10.0)
                .observedAt(Instant.parse("2026-12-05T11:00:00Z"))
                .build();
        AemetWeather fresh = AemetWeather.builder()
                .municipalityCode("29067")
                .temperature(18.5)
                .precipitation(0.0)
                .windSpeed(12.0)
                .skyState("Despejado")
                .observedAt(OBSERVED_AT)
                .build();
        when(aemetClient.fetchCurrentWeather()).thenReturn(Optional.of(fresh));
        when(weatherRepository.findByMunicipalityCode("29067")).thenReturn(Optional.of(existing));

        service.refresh();

        assertThat(fresh.getId()).isEqualTo("existing-id");
        assertThat(fresh.getObservedAt()).isEqualTo(OBSERVED_AT);
        verify(weatherRepository).save(fresh);
        assertThat(meterRegistry.counter("external.data.aemet.ingestion", "result", "success")
                .count()).isEqualTo(1.0);
    }

    @Test
    void unFalloDeDescargaNoSobrescribeLaPrediccionPrevia() {
        when(aemetClient.fetchCurrentWeather())
                .thenThrow(new AemetClientException("AEMET no disponible"));

        service.refresh();

        verifyNoInteractions(weatherRepository);
    }

    @Test
    void unaPrediccionVaciaNoSobrescribeLaPrevia() {
        when(aemetClient.fetchCurrentWeather()).thenReturn(Optional.empty());

        service.refresh();

        verifyNoInteractions(weatherRepository);
    }
}
