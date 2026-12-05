package org.bulbaseros.externaldata.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bulbaseros.externaldata.client.EmtClient;
import org.bulbaseros.externaldata.document.EmtArrival;
import org.bulbaseros.externaldata.document.EmtStop;
import org.bulbaseros.externaldata.repository.EmtArrivalRepository;
import org.bulbaseros.externaldata.repository.EmtStopRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Ingesta programada del catálogo de paradas y de los tiempos de llegada de EMT.
 *
 * <p>El catálogo se actualiza por {@code stopCode} y solo se eliminan las paradas
 * que ya no aparecen cuando la descarga es correcta y no vacía. Las llegadas se
 * refrescan por parada: el fallo de una parada no borra sus llegadas previas ni
 * afecta al resto (RF-3). Las marcas temporales siempre son {@link Instant} UTC.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmtIngestionService {

    /** Antigüedad máxima de las llegadas almacenadas antes de limpiarlas. */
    private static final Duration ARRIVALS_RETENTION = Duration.ofHours(1);

    private final EmtClient emtClient;
    private final EmtStopRepository stopRepository;
    private final EmtArrivalRepository arrivalRepository;
    private final Clock clock;

    /**
     * Refresca catálogo y llegadas al cumplirse el intervalo configurado
     * ({@code external-data.emt.refresh-ms}, 3 minutos por defecto).
     */
    @Scheduled(fixedDelayString = "${external-data.emt.refresh-ms}")
    public void refresh() {
        refreshCatalog();
        refreshArrivals();
        cleanupArrivals();
    }

    /**
     * Descarga el catálogo y lo upserta por {@code stopCode}.
     *
     * <p>Ante un fallo o una descarga vacía no se modifica nada. Con una descarga
     * correcta se eliminan las paradas que ya no aparecen.</p>
     */
    private void refreshCatalog() {
        List<EmtStop> stops;
        try {
            stops = emtClient.fetchStops();
        } catch (RuntimeException e) {
            log.error("Fallo al ingerir el catalogo de EMT: se conserva el anterior", e);
            return;
        }
        if (stops.isEmpty()) {
            log.warn("El catalogo de EMT llego vacio: se conserva el anterior");
            return;
        }

        Map<String, EmtStop> existing = byStopCode(stopRepository.findAll());
        List<EmtStop> toSave = stops.stream()
                .peek(stop -> {
                    EmtStop previous = existing.get(stop.getStopCode());
                    if (previous != null) {
                        stop.setId(previous.getId());
                    }
                })
                .toList();
        stopRepository.saveAll(toSave);

        Set<String> downloaded = stops.stream()
                .map(EmtStop::getStopCode)
                .collect(Collectors.toSet());
        List<EmtStop> obsolete = existing.values().stream()
                .filter(stop -> !downloaded.contains(stop.getStopCode()))
                .toList();
        if (!obsolete.isEmpty()) {
            stopRepository.deleteAll(obsolete);
            log.info("Catalogo de EMT actualizado: {} paradas, {} eliminadas",
                    toSave.size(), obsolete.size());
        } else {
            log.info("Catalogo de EMT actualizado: {} paradas", toSave.size());
        }
    }

    /**
     * Descarga y reemplaza las llegadas de cada parada de forma independiente.
     *
     * <p>Las paradas que fallan se omiten del resultado del cliente, por lo que
     * conservan sus llegadas anteriores.</p>
     */
    private void refreshArrivals() {
        List<String> stopCodes = stopRepository.findAll().stream()
                .map(EmtStop::getStopCode)
                .toList();
        if (stopCodes.isEmpty()) {
            return;
        }
        Map<String, List<EmtArrival>> arrivals = emtClient.fetchArrivalsByStop(stopCodes);
        arrivals.forEach((stopCode, stopArrivals) -> {
            if (stopArrivals.isEmpty()) {
                return;
            }
            try {
                arrivalRepository.deleteByStopCode(stopCode);
                arrivalRepository.saveAll(stopArrivals);
            } catch (RuntimeException e) {
                log.error("Fallo al guardar las llegadas de la parada {}: se conservan las anteriores",
                        stopCode, e);
            }
        });
    }

    /**
     * Limpia las llegadas con más de una hora de antigüedad.
     */
    private void cleanupArrivals() {
        try {
            Instant threshold = clock.instant().minus(ARRIVALS_RETENTION);
            long deleted = arrivalRepository.deleteByObservedAtBefore(threshold);
            if (deleted > 0) {
                log.info("Llegadas de EMT eliminadas por antiguedad: {}", deleted);
            }
        } catch (RuntimeException e) {
            log.error("Fallo al limpiar las llegadas antiguas de EMT", e);
        }
    }

    private static Map<String, EmtStop> byStopCode(List<EmtStop> stops) {
        Map<String, EmtStop> result = new LinkedHashMap<>();
        for (EmtStop stop : stops) {
            result.put(stop.getStopCode(), stop);
        }
        return result;
    }
}
