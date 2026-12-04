package org.bulbaseros.mappers;

import org.bulbaseros.dto.v2.IncidentMapResponseV2;
import org.bulbaseros.entity.Incidencia;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Mapeador de componentes Spring para la conversion de entidades {@link Incidencia}
 * al DTO ligero {@link IncidentMapResponseV2} empleado por el mapa de la API v2.
 * <p>
 * No inyecta repositorios ni resuelve relaciones adicionales: solo copia los campos
 * necesarios para representar el marcador y descarta las incidencias cuyas coordenadas
 * no son validas. De este modo la ruta del mapa no puede provocar consultas N+1. Los
 * valores se compactan con {@link IncidentMapCompactCodec} para cumplir NFR-1 (ADR-13).
 * </p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
@Component
public class IncidentMapMapperV2 {

    /**
     * Longitud maxima del titulo corto devuelto en el mapa.
     */
    private static final int MAX_TITLE_LENGTH = 80;

    /**
     * Caracter de elipsis (U+2026) usado al truncar el titulo corto.
     */
    private static final char ELLIPSIS = '\u2026';

    /**
     * Convierte una entidad {@link Incidencia} en su DTO ligero de mapa.
     * <p>
     * Devuelve {@code null} cuando la entidad es nula o cuando sus coordenadas son nulas
     * o estan fuera de rango (latitud fuera de [-90, 90] o longitud fuera de [-180, 180]).
     * El titulo se trunca a {@value #MAX_TITLE_LENGTH} caracteres anadiendo elipsis y el resto
     * de campos se codifica en su representacion compacta (ADR-13).
     * </p>
     *
     * @param entity Entidad de incidencia a convertir; puede ser {@code null}.
     * @return DTO ligero de mapa, o {@code null} si la entidad o sus coordenadas no son validas.
     */
    public IncidentMapResponseV2 toDto(Incidencia entity) {
        if (entity == null) {
            return null;
        }
        if (!hasValidCoordinates(entity.getLatitude(), entity.getLongitude())) {
            return null;
        }

        String id = IncidentMapCompactCodec.encodeId(entity.getPublicId());

        return IncidentMapResponseV2.builder()
                .id(id)
                .latitude(IncidentMapCompactCodec.roundCoordinate(entity.getLatitude()))
                .longitude(IncidentMapCompactCodec.roundCoordinate(entity.getLongitude()))
                .status(IncidentMapCompactCodec.encodeStatus(entity.getStatus()))
                .priority(IncidentMapCompactCodec.encodePriority(entity.getPriority()))
                .category(IncidentMapCompactCodec.encodeCategory(entity.getCategory()))
                .createdAt(IncidentMapCompactCodec.encodeCreatedAt(entity.getCreatedAt()))
                .title(shortenTitle(entity.getTitle()))
                .build();
    }

    /**
     * Convierte una lista de entidades {@link Incidencia} en una lista de DTOs ligeros de mapa,
     * omitiendo las incidencias con coordenadas nulas o fuera de rango.
     *
     * @param entities Entidades de incidencia a convertir; puede ser {@code null}.
     * @return Lista de DTOs validos en el mismo orden que la entrada; lista vacia si la entrada es nula.
     */
    public List<IncidentMapResponseV2> toDtoList(List<Incidencia> entities) {
        if (entities == null) {
            return Collections.emptyList();
        }
        return entities.stream()
                .map(this::toDto)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    /**
     * Comprueba que la pareja de coordenadas es no nula y esta dentro de los rangos geograficos validos.
     *
     * @param latitude  Latitud a validar.
     * @param longitude Longitud a validar.
     * @return {@code true} si ambas coordenadas son validas; {@code false} en caso contrario.
     */
    private boolean hasValidCoordinates(Double latitude, Double longitude) {
        if (latitude == null || longitude == null) {
            return false;
        }
        return latitude >= -90.0 && latitude <= 90.0
                && longitude >= -180.0 && longitude <= 180.0;
    }

    /**
     * Trunca el titulo al maximo permitido, sustituyendo el ultimo caracter por una elipsis.
     *
     * @param title Titulo original; puede ser {@code null}.
     * @return Titulo intacto si no supera el maximo, titulo truncado de longitud exacta
     *         {@value #MAX_TITLE_LENGTH} con elipsis final, o {@code null} si el titulo es nulo.
     */
    private String shortenTitle(String title) {
        if (title == null) {
            return null;
        }
        if (title.length() <= MAX_TITLE_LENGTH) {
            return title;
        }
        return title.substring(0, MAX_TITLE_LENGTH - 1) + ELLIPSIS;
    }
}
