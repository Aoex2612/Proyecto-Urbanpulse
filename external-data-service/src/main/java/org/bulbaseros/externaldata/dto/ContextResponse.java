package org.bulbaseros.externaldata.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Respuesta de contexto externo para unas coordenadas: meteorología de AEMET y
 * paradas de EMT cercanas.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContextResponse {

    /** Última predicción de AEMET o {@code null} si no hay datos almacenados. */
    private WeatherResponse weather;

    /** Paradas de EMT cercanas; vacío si no hay datos frescos (RF-8). */
    private EmtBlockResponse emt;
}
