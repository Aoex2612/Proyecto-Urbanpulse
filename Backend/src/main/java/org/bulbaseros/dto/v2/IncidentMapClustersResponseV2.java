package org.bulbaseros.dto.v2;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * DTO de respuesta unificada para la consulta de agrupaciones y marcadores del mapa en la API v2.
 * <p>
 * Permite responder en una unica peticion acotada tanto en modo agrupado ({@code CLUSTERS},
 * combinando agrupaciones con marcadores individuales aislados) como en modo individual
 * ({@code MARKERS}), manteniendo el conteo total exacto de incidencias visibles y sin
 * exponer datos personales del ciudadano ni colecciones pesadas (RF-1, RF-4, RF-11).
 * </p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IncidentMapClustersResponseV2 {

    /**
     * Modo de representacion devuelto por el servidor: {@code "CLUSTERS"} o {@code "MARKERS"}.
     */
    private String mode;

    /**
     * Numero total de incidencias representables que cumplen los filtros en el area visible.
     */
    private long totalElements;

    /**
     * Lista de agrupaciones geograficas con dos o mas incidencias (vacia en modo {@code MARKERS}).
     */
    private List<MapClusterResponseV2> clusters;

    /**
     * Lista de marcadores individuales ligeros (celdas aisladas en modo {@code CLUSTERS} o
     * marcadores directos en modo {@code MARKERS}).
     */
    private List<IncidentMapResponseV2> incidents;

    /**
     * Indica si la respuesta de marcadores individuales en zoom maximo ha sido acotada al limite
     * de seguridad del servidor por superar el maximo permitido.
     */
    private boolean truncated;
}
