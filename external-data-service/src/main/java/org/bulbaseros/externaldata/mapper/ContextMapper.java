package org.bulbaseros.externaldata.mapper;

import java.util.List;
import org.bulbaseros.externaldata.document.AemetWeather;
import org.bulbaseros.externaldata.document.EmtArrival;
import org.bulbaseros.externaldata.document.EmtStop;
import org.bulbaseros.externaldata.dto.ContextResponse;
import org.bulbaseros.externaldata.dto.EmtArrivalResponse;
import org.bulbaseros.externaldata.dto.EmtBlockResponse;
import org.bulbaseros.externaldata.dto.EmtStopResponse;
import org.bulbaseros.externaldata.dto.WeatherResponse;
import org.springframework.stereotype.Component;

/**
 * Mapper de documentos de dominio a DTOs de respuesta del microservicio.
 *
 * <p>Evita exponer directamente los documentos de MongoDB en la API. Las
 * llegadas se reciben ya filtradas por frescura desde el servicio.</p>
 */
@Component
public class ContextMapper {

    /**
     * Convierte una predicción de AEMET en su DTO.
     *
     * @param weather predicción almacenada; puede ser {@code null}
     * @return DTO meteorológico o {@code null} si no hay predicción
     */
    public WeatherResponse toWeather(AemetWeather weather) {
        if (weather == null) {
            return null;
        }
        return WeatherResponse.builder()
                .temperature(weather.getTemperature())
                .precipitation(weather.getPrecipitation())
                .windSpeed(weather.getWindSpeed())
                .skyState(weather.getSkyState())
                .observedAt(weather.getObservedAt())
                .build();
    }

    /**
     * Convierte una llegada de EMT en su DTO.
     *
     * @param arrival llegada almacenada
     * @return DTO de llegada
     */
    public EmtArrivalResponse toArrival(EmtArrival arrival) {
        return EmtArrivalResponse.builder()
                .line(arrival.getLine())
                .destination(arrival.getDestination())
                .minutes(arrival.getMinutes())
                .observedAt(arrival.getObservedAt())
                .build();
    }

    /**
     * Convierte una parada y sus llegadas frescas en su DTO.
     *
     * @param stop           parada almacenada
     * @param distanceMeters distancia calculada desde las coordenadas consultadas
     * @param arrivals       llegadas frescas de la parada
     * @return DTO de parada
     */
    public EmtStopResponse toStop(EmtStop stop, double distanceMeters, List<EmtArrival> arrivals) {
        return EmtStopResponse.builder()
                .stopCode(stop.getStopCode())
                .name(stop.getName())
                .lines(stop.getLines())
                .distanceMeters(distanceMeters)
                .arrivals(arrivals.stream().map(this::toArrival).toList())
                .build();
    }

    /**
     * Compone la respuesta de contexto.
     *
     * @param weather última predicción de AEMET; puede ser {@code null}
     * @param stops   paradas de EMT con llegadas frescas
     * @return respuesta de contexto
     */
    public ContextResponse toContext(AemetWeather weather, List<EmtStopResponse> stops) {
        return ContextResponse.builder()
                .weather(toWeather(weather))
                .emt(EmtBlockResponse.builder().stops(stops).build())
                .build();
    }
}
