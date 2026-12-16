package org.bulbaseros.mappers;

import org.bulbaseros.dto.v2.IncidentMapClustersResponseV2;
import org.bulbaseros.dto.v2.IncidentMapResponseV2;
import org.bulbaseros.dto.v2.MapClusterResponseV2;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.repository.MapClusterCellProjection;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Mapeador de componentes Spring para transformar proyecciones de celdas agregadas
 * ({@link MapClusterCellProjection}) y entidades aisladas ({@link Incidencia}) en los DTOs
 * de agrupacion del mapa de la API v2 ({@link MapClusterResponseV2} e
 * {@link IncidentMapClustersResponseV2}).
 * <p>
 * Reutiliza {@link IncidentMapMapperV2} e {@link IncidentMapCompactCodec} sin inyectar
 * repositorios ni ejecutar consultas adicionales, garantizando la ausencia de datos personales
 * del ciudadano (PII) y de colecciones pesadas (RF-1, RF-4, RF-5, RF-6, RF-11, NFR-7).
 * </p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
@Component
public class IncidentMapClusterMapperV2 {

    private final IncidentMapMapperV2 incidentMapMapperV2;

    /**
     * Construye el mapeador reutilizando el mapeador ligero de marcadores individuales.
     *
     * @param incidentMapMapperV2 Mapeador de incidencias individuales para el mapa v2.
     */
    public IncidentMapClusterMapperV2(IncidentMapMapperV2 incidentMapMapperV2) {
        this.incidentMapMapperV2 = incidentMapMapperV2;
    }

    /**
     * Convierte una proyeccion agregada de celda en su DTO de agrupacion del mapa.
     * <p>
     * Redondea el centroide y la caja geografica a cuatro decimales mediante
     * {@link IncidentMapCompactCodec#roundCoordinate(Double)} y traduce el rango numerico
     * de prioridad maxima a su nombre canonico ({@code CRITICAL > HIGH > MEDIUM > LOW},
     * con {@code MEDIUM} como valor por defecto).
     * </p>
     *
     * @param cell Proyeccion de la celda agregada; puede ser {@code null}.
     * @return DTO de agrupacion listo para serializar, o {@code null} si la entrada es nula.
     */
    public MapClusterResponseV2 toClusterDto(MapClusterCellProjection cell) {
        if (cell == null) {
            return null;
        }

        return MapClusterResponseV2.builder()
                .latitude(IncidentMapCompactCodec.roundCoordinate(cell.avgLat()))
                .longitude(IncidentMapCompactCodec.roundCoordinate(cell.avgLng()))
                .count(cell.count())
                .maxPriority(resolveMaxPriority(cell.maxPriorityRank()))
                .minLat(IncidentMapCompactCodec.roundCoordinate(cell.minLat()))
                .maxLat(IncidentMapCompactCodec.roundCoordinate(cell.maxLat()))
                .minLng(IncidentMapCompactCodec.roundCoordinate(cell.minLng()))
                .maxLng(IncidentMapCompactCodec.roundCoordinate(cell.maxLng()))
                .build();
    }

    /**
     * Construye la respuesta unificada del mapa combinando agrupaciones y marcadores individuales.
     *
     * @param mode            Modo de representacion ({@code "CLUSTERS"} o {@code "MARKERS"}).
     * @param totalElements   Total de incidencias representables en el area visible.
     * @param clusterCells    Lista de proyecciones de celdas agrupadas; puede ser {@code null}.
     * @param singleIncidents Lista de entidades aisladas o marcadores directos; puede ser {@code null}.
     * @param truncated       Indica si la lista de marcadores individuales supero el limite acotado.
     * @return Respuesta completa de agrupaciones y marcadores ligeros del mapa v2.
     */
    public IncidentMapClustersResponseV2 toClustersResponse(
            String mode,
            long totalElements,
            List<MapClusterCellProjection> clusterCells,
            List<Incidencia> singleIncidents,
            boolean truncated
    ) {
        List<MapClusterResponseV2> clusters = clusterCells == null
                ? Collections.emptyList()
                : clusterCells.stream()
                        .map(this::toClusterDto)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toList());

        List<IncidentMapResponseV2> incidents = incidentMapMapperV2.toDtoList(singleIncidents);

        return IncidentMapClustersResponseV2.builder()
                .mode(mode)
                .totalElements(totalElements)
                .clusters(clusters)
                .incidents(incidents)
                .truncated(truncated)
                .build();
    }

    /**
     * Traduce el rango numerico de prioridad maxima calculado en base de datos al literal
     * esperado por el contrato del frontend.
     *
     * @param maxPriorityRank Rango numerico ({@code 4=CRITICAL}, {@code 3=HIGH}, {@code 2=MEDIUM}, {@code 1=LOW}).
     * @return Nombre de la prioridad maxima, o {@code "MEDIUM"} ante cualquier valor desconocido.
     */
    private String resolveMaxPriority(int maxPriorityRank) {
        return switch (maxPriorityRank) {
            case 4 -> "CRITICAL";
            case 3 -> "HIGH";
            case 2 -> "MEDIUM";
            case 1 -> "LOW";
            default -> "MEDIUM";
        };
    }
}
