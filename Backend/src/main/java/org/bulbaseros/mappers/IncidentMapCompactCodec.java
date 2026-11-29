package org.bulbaseros.mappers;

import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.PrioridadIncidencia;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.ByteBuffer;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Codificador de los valores compactos empleados por la respuesta ligera del mapa (ADR-13).
 * <p>
 * Reduce el tamaño de cada marcador sin eliminar ninguno de los siete campos exigidos por RF-1:
 * el identificador UUID se codifica en Base64url sin relleno, la fecha se reduce al día en UTC,
 * las coordenadas se redondean a cuatro decimales y los enum y las categorías conocidas se
 * sustituyen por códigos cortos. Los valores desconocidos se devuelven sin modificar para no
 * perder información. La decodificación se realiza en el adaptador del frontend.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
public final class IncidentMapCompactCodec {

    /**
     * Número de decimales conservados en las coordenadas del mapa (aprox. 11 metros).
     */
    private static final int COORDINATE_SCALE = 4;

    /**
     * Códigos de una letra para los estados del ciclo de vida.
     */
    private static final Map<EstadoIncidencia, String> STATUS_CODES = new EnumMap<>(EstadoIncidencia.class);

    /**
     * Códigos de una letra para las prioridades.
     */
    private static final Map<PrioridadIncidencia, String> PRIORITY_CODES = new EnumMap<>(PrioridadIncidencia.class);

    /**
     * Códigos de dos letras para las categorías del conjunto de datos, indexados en minúsculas.
     */
    private static final Map<String, String> CATEGORY_CODES = Map.of(
            "alumbrado", "AL",
            "pavimento y aceras", "PV",
            "limpieza y basuras", "LB",
            "mobiliario urbano", "MU",
            "parques y jardines", "PJ",
            "trafico y senalizacion", "TS",
            "saneamiento y alcantarillado", "SA",
            "pintadas y vandalismo", "PI"
    );

    static {
        STATUS_CODES.put(EstadoIncidencia.REPORTED, "R");
        STATUS_CODES.put(EstadoIncidencia.VALIDATED, "V");
        STATUS_CODES.put(EstadoIncidencia.REJECTED, "J");
        STATUS_CODES.put(EstadoIncidencia.ASSIGNED, "A");
        STATUS_CODES.put(EstadoIncidencia.IN_PROGRESS, "I");
        STATUS_CODES.put(EstadoIncidencia.RESOLVED, "S");
        STATUS_CODES.put(EstadoIncidencia.REOPENED, "O");
        STATUS_CODES.put(EstadoIncidencia.CLOSED, "C");

        PRIORITY_CODES.put(PrioridadIncidencia.LOW, "L");
        PRIORITY_CODES.put(PrioridadIncidencia.MEDIUM, "M");
        PRIORITY_CODES.put(PrioridadIncidencia.HIGH, "H");
        PRIORITY_CODES.put(PrioridadIncidencia.CRITICAL, "C");
    }

    /**
     * Constructor privado: la clase solo expone operaciones estáticas sin estado.
     */
    private IncidentMapCompactCodec() {
    }

    /**
     * Codifica el identificador público como Base64url de sus 16 bytes, sin relleno (22 caracteres).
     *
     * @param publicId Identificador público de la incidencia; puede ser {@code null}.
     * @return Identificador compacto, o {@code null} si la entrada es nula.
     */
    public static String encodeId(UUID publicId) {
        if (publicId == null) {
            return null;
        }
        ByteBuffer buffer = ByteBuffer.allocate(16);
        buffer.putLong(publicId.getMostSignificantBits());
        buffer.putLong(publicId.getLeastSignificantBits());
        return Base64.getUrlEncoder().withoutPadding().encodeToString(buffer.array());
    }

    /**
     * Redondea una coordenada a cuatro decimales para reducir el tamaño del marcador.
     *
     * @param coordinate Latitud o longitud; puede ser {@code null}.
     * @return Coordenada redondeada, o {@code null} si la entrada es nula.
     */
    public static Double roundCoordinate(Double coordinate) {
        if (coordinate == null) {
            return null;
        }
        return BigDecimal.valueOf(coordinate)
                .setScale(COORDINATE_SCALE, RoundingMode.HALF_UP)
                .doubleValue();
    }

    /**
     * Codifica el estado como una letra.
     *
     * @param status Estado de la incidencia; puede ser {@code null}.
     * @return Código de una letra, o {@code null} si la entrada es nula.
     */
    public static String encodeStatus(EstadoIncidencia status) {
        return status != null ? STATUS_CODES.get(status) : null;
    }

    /**
     * Codifica la prioridad como una letra.
     *
     * @param priority Prioridad de la incidencia; puede ser {@code null}.
     * @return Código de una letra, o {@code null} si la entrada es nula.
     */
    public static String encodePriority(PrioridadIncidencia priority) {
        return priority != null ? PRIORITY_CODES.get(priority) : null;
    }

    /**
     * Codifica una categoría conocida como dos letras. Las categorías no incluidas en el
     * diccionario se devuelven textualmente para no perder información.
     *
     * @param category Categoría de la incidencia; puede ser {@code null}.
     * @return Código de dos letras o el texto original, {@code null} si la entrada es nula.
     */
    public static String encodeCategory(String category) {
        if (category == null) {
            return null;
        }
        String code = CATEGORY_CODES.get(category.toLowerCase(Locale.ROOT));
        return code != null ? code : category;
    }

    /**
     * Reduce la marca temporal a la fecha del día en UTC (`yyyy-MM-dd`).
     *
     * @param createdAt Fecha de creación; puede ser {@code null}.
     * @return Fecha en UTC, o {@code null} si la entrada es nula.
     */
    public static String encodeCreatedAt(OffsetDateTime createdAt) {
        if (createdAt == null) {
            return null;
        }
        return createdAt.withOffsetSameInstant(ZoneOffset.UTC).toLocalDate().toString();
    }
}
