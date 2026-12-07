package org.bulbaseros.mappers;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.bulbaseros.dto.ReverseGeocodeResponse;
import org.bulbaseros.dto.external.EmtBlock;
import org.bulbaseros.dto.external.ExternalContextResponse;
import org.bulbaseros.dto.external.IncidentExternalContextResponse;
import org.bulbaseros.dto.external.WeatherSnapshot;
import org.bulbaseros.entity.ObservacionesExternas;
import org.springframework.stereotype.Component;

/**
 * Mapeador del contexto externo (AEMET y EMT) hacia DTOs y entidades de persistencia.
 *
 * <p>Convierte la meteorologia recibida del microservicio en las metricas de
 * {@code external_observations} con fuente {@code AEMET} y compone la respuesta
 * final del detalle de incidencia. Los valores ausentes se degradan a bloques
 * vacios o nulos sin lanzar excepciones (RF-10).</p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Component
public class ExternalContextMapper {

    /** Fuente registrada para las observaciones meteorologicas de AEMET. */
    public static final String AEMET_SOURCE = "AEMET";

    /**
     * Convierte una instantanea meteorologica de AEMET en observaciones externas.
     *
     * <p>Genera hasta tres metricas ({@code TEMPERATURE}, {@code PRECIPITATION} y
     * {@code WIND_SPEED}) omitiendo los valores nulos.</p>
     *
     * @param weather Instantanea meteorologica recibida, puede ser {@code null}.
     * @return Lista de observaciones listas para persistir; nunca {@code null}.
     */
    public List<ObservacionesExternas> toObservations(WeatherSnapshot weather) {
        if (weather == null) {
            return Collections.emptyList();
        }

        OffsetDateTime observedAt = weather.getObservedAt() != null
                ? OffsetDateTime.ofInstant(weather.getObservedAt(), ZoneOffset.UTC)
                : OffsetDateTime.now();

        List<ObservacionesExternas> observations = new ArrayList<>();

        if (weather.getTemperature() != null) {
            observations.add(buildObservation("TEMPERATURE", weather.getTemperature(),
                    weather.getTemperature() + " °C", observedAt));
        }
        if (weather.getPrecipitation() != null) {
            observations.add(buildObservation("PRECIPITATION", weather.getPrecipitation(),
                    weather.getPrecipitation() + " mm", observedAt));
        }
        if (weather.getWindSpeed() != null) {
            observations.add(buildObservation("WIND_SPEED", weather.getWindSpeed(),
                    weather.getWindSpeed() + " km/h", observedAt));
        }

        return observations;
    }

    /**
     * Compone la respuesta final del contexto externo de una incidencia.
     *
     * @param external   Respuesta del microservicio; puede ser {@code null}.
     * @param location   Resolucion territorial; puede ser {@code null}.
     * @return DTO con bloques degradados de forma segura; nunca {@code null}.
     */
    public IncidentExternalContextResponse toResponse(ExternalContextResponse external, ReverseGeocodeResponse location) {
        EmtBlock emt = external != null && external.getEmt() != null && external.getEmt().getStops() != null
                ? external.getEmt()
                : EmtBlock.builder().stops(Collections.emptyList()).build();

        return IncidentExternalContextResponse.builder()
                .weather(external != null ? external.getWeather() : null)
                .emt(emt)
                .district(location != null ? location.getDistrict() : null)
                .neighborhood(location != null ? location.getNeighborhood() : null)
                .build();
    }

    /**
     * Construye una observacion externa de AEMET para una metrica concreta.
     *
     * @param metricType Tipo de metrica.
     * @param value      Valor numerico.
     * @param valueText  Representacion textual con unidades.
     * @param observedAt Marca temporal de la observacion.
     * @return Entidad {@link ObservacionesExternas} poblada.
     */
    private ObservacionesExternas buildObservation(String metricType, Double value, String valueText,
                                                   OffsetDateTime observedAt) {
        ObservacionesExternas observation = new ObservacionesExternas();
        observation.setSource(AEMET_SOURCE);
        observation.setMetricType(metricType);
        observation.setValueNum(value);
        observation.setValueText(valueText);
        observation.setObservedAt(observedAt);
        return observation;
    }
}
