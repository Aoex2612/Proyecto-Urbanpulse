package org.bulbaseros.repository;

/**
 * Proyeccion interna que representa una celda agregada de la cuadricula geografica del mapa.
 * <p>
 * Alinea los tipos agregados devueltos por Hibernate 6 sobre los campos {@code Double} de
 * {@link org.bulbaseros.entity.Incidencia} para evitar conversiones repetidas y consultas N+1.
 * </p>
 *
 * @param count            Numero total de incidencias en la celda.
 * @param avgLat           Latitud media de las incidencias de la celda.
 * @param avgLng           Longitud media de las incidencias de la celda.
 * @param minLat           Latitud minima de la celda.
 * @param maxLat           Latitud maxima de la celda.
 * @param minLng           Longitud minima de la celda.
 * @param maxLng           Longitud maxima de la celda.
 * @param maxPriorityRank  Rango numerico de la prioridad maxima ({@code 4=CRITICAL}, {@code 3=HIGH},
 *                         {@code 2=MEDIUM}, {@code 1=LOW}).
 * @param singleIncidentId Identificador interno de la incidencia cuando {@code count == 1}
 *                         (obtenido mediante {@code MIN(id)}).
 */
public record MapClusterCellProjection(
        long count,
        double avgLat,
        double avgLng,
        double minLat,
        double maxLat,
        double minLng,
        double maxLng,
        int maxPriorityRank,
        Long singleIncidentId
) {
}
