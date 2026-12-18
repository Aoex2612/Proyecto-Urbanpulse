package org.bulbaseros.dto.v2;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO ligero que representa una agrupacion geografica (cluster) de incidencias en el mapa de la API v2.
 * <p>
 * Contiene unicamente el centroide redondeado, el contador total de incidencias agrupadas,
 * la prioridad maxima presente en la celda y la caja geografica delimitadora para permitir
 * hacer zoom hacia el area de la agrupacion al pulsarla. No incluye datos personales ni listas
 * de incidencias (RF-4, RF-5, RF-6, RF-11).
 * </p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MapClusterResponseV2 {

    /**
     * Latitud del centroide de la agrupacion, redondeada a cuatro decimales.
     */
    private Double latitude;

    /**
     * Longitud del centroide de la agrupacion, redondeada a cuatro decimales.
     */
    private Double longitude;

    /**
     * Numero total de incidencias representables contenidas en la agrupacion (siempre mayor o igual a 2).
     */
    private long count;

    /**
     * Prioridad mas alta presente entre las incidencias de la agrupacion
     * ({@code CRITICAL}, {@code HIGH}, {@code MEDIUM} o {@code LOW}).
     */
    private String maxPriority;

    /**
     * Latitud minima de las incidencias contenidas en la agrupacion, redondeada a cuatro decimales.
     */
    private Double minLat;

    /**
     * Latitud maxima de las incidencias contenidas en la agrupacion, redondeada a cuatro decimales.
     */
    private Double maxLat;

    /**
     * Longitud minima de las incidencias contenidas en la agrupacion, redondeada a cuatro decimales.
     */
    private Double minLng;

    /**
     * Longitud maxima de las incidencias contenidas en la agrupacion, redondeada a cuatro decimales.
     */
    private Double maxLng;
}
