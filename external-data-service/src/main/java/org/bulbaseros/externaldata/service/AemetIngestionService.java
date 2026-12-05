package org.bulbaseros.externaldata.service;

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

    /**
     * Refresca la predicción de AEMET al cumplirse el intervalo configurado
     * ({@code external-data.aemet.refresh-ms}, 1 hora por defecto).
     */
    @Scheduled(fixedDelayString = "${external-data.aemet.refresh-ms}")
    public void refresh() {
        try {
            aemetClient.fetchCurrentWeather().ifPresentOrElse(
                    this::upsert,
                    () -> log.warn("AEMET no devolvio ninguna prediccion utilizable: "
                            + "se conserva la anterior"));
        } catch (RuntimeException e) {
            log.error("Fallo al ingerir la prediccion de AEMET: se conserva la anterior", e);
        }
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
