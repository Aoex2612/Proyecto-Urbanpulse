package org.bulbaseros.externaldata.service;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bulbaseros.externaldata.client.AemetClient;
import org.bulbaseros.externaldata.document.AemetWeather;
import org.bulbaseros.externaldata.repository.AemetWeatherRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Ingesta programada de la predicción meteorológica de AEMET.
 *
 * <p>Cada ejecución obtiene la predicción con {@link AemetClient} y hace upsert
 * por municipio en {@link AemetWeatherRepository}. Si la descarga o el parseo
 * fallan, se registra el error y se conserva la última predicción válida (RF-3).</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AemetIngestionService {

    private final AemetClient aemetClient;
    private final AemetWeatherRepository weatherRepository;
    private final MeterRegistry meterRegistry;

    /**
     * Refresca la predicción de AEMET al cumplirse el intervalo configurado
     * ({@code external-data.aemet.refresh-ms}, 1 hora por defecto).
     */
    @Scheduled(fixedDelayString = "${external-data.aemet.refresh-ms}")
    public void refresh() {
        long start = System.nanoTime();
        boolean success = false;
        try {
            Optional<AemetWeather> weather = aemetClient.fetchCurrentWeather();
            if (weather.isPresent()) {
                upsert(weather.get());
                success = true;
            } else {
                log.warn("AEMET no devolvio ninguna prediccion utilizable: "
                        + "se conserva la anterior");
            }
        } catch (RuntimeException e) {
            log.error("Fallo al ingerir la prediccion de AEMET: se conserva la anterior", e);
        } finally {
            recordIngestion(start, success);
        }
    }

    /**
     * Registra el resultado y la duración de una ejecución de ingesta.
     *
     * @param startNanos instante de inicio en nanosegundos
     * @param success    {@code true} si la predicción se guardó correctamente
     */
    private void recordIngestion(long startNanos, boolean success) {
        String result = success ? "success" : "failure";
        meterRegistry.counter("external.data.aemet.ingestion", "result", result).increment();
        meterRegistry.timer("external.data.aemet.ingestion.duration", "result", result)
                .record(System.nanoTime() - startNanos, TimeUnit.NANOSECONDS);
    }

    /**
     * Inserta o actualiza la predicción del municipio conservando el identificador
     * del documento existente.
     *
     * @param weather predicción descargada y normalizada
     */
    private void upsert(AemetWeather weather) {
        weatherRepository.findByMunicipalityCode(weather.getMunicipalityCode())
                .ifPresent(existing -> weather.setId(existing.getId()));
        weatherRepository.save(weather);
        log.info("Prediccion de AEMET actualizada para el municipio {} (observada en {})",
                weather.getMunicipalityCode(), weather.getObservedAt());
    }
}
