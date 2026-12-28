package org.bulbaseros.specification;

import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.bulbaseros.dto.IncidentFilterCriteria;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.entity.Tareas;
import org.springframework.data.jpa.domain.Specification;

import java.text.Normalizer;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

/**
 * Clase de especificaciones JPA Criteria API para la construcción dinámica de predicados
 * de búsqueda y filtrado multicriterio de incidencias urbanas.
 * <p>
 * Proporciona métodos estáticos que generan predicados combinables mediante operador {@code and}
 * para los criterios de texto libre, categoría, rango de fechas, estado del ciclo de vida,
 * distrito, prioridad y departamento asignado.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
public class IncidentSpecifications {

    /**
     * Constructor privado para evitar instanciación de clase utilitaria.
     */
    private IncidentSpecifications() {
        // Clase utilitaria, no instanciable
    }

    /**
     * Genera una especificación que filtra incidencias cuyo título o descripción contienen
     * el texto especificado (búsqueda insensible a mayúsculas/minúsculas).
     *
     * @param text Cadena de texto libre a buscar en título y descripción.
     * @return Especificación de tipo {@link Specification} para el filtro de texto, o {@code null} si el texto es vacío.
     */
    public static Specification<Incidencia> hasTextSearch(String text) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        String pattern = "%" + text.trim().toLowerCase() + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("title")), pattern),
                cb.like(cb.lower(root.get("description")), pattern)
        );
    }

    /**
     * Genera una especificación que filtra incidencias por categoría exacta (insensible a mayúsculas).
     *
     * @param category Categoría de la incidencia a filtrar.
     * @return Especificación de tipo {@link Specification} para el filtro de categoría, o {@code null} si es vacía.
     */
    public static Specification<Incidencia> hasCategory(String category) {
        if (category == null || category.trim().isEmpty()) {
            return null;
        }
        return (root, query, cb) -> cb.equal(cb.lower(root.get("category")), category.trim().toLowerCase());
    }

    /**
     * Genera una especificación que filtra incidencias creadas a partir de la fecha indicada (inclusive).
     *
     * @param start Fecha y hora de inicio del rango de creación.
     * @return Especificación de tipo {@link Specification} para el filtro de fecha inicial, o {@code null} si es nula.
     */
    public static Specification<Incidencia> hasCreatedAfter(OffsetDateTime start) {
        if (start == null) {
            return null;
        }
        return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("createdAt"), start);
    }

    /**
     * Genera una especificación que filtra incidencias creadas hasta la fecha indicada (inclusive).
     *
     * @param end Fecha y hora de fin del rango de creación.
     * @return Especificación de tipo {@link Specification} para el filtro de fecha final, o {@code null} si es nula.
     */
    public static Specification<Incidencia> hasCreatedBefore(OffsetDateTime end) {
        if (end == null) {
            return null;
        }
        return (root, query, cb) -> cb.lessThanOrEqualTo(root.get("createdAt"), end);
    }

    /**
     * Genera una especificación que filtra incidencias por estado exacto del ciclo de vida.
     *
     * @param status Estado de la incidencia a filtrar.
     * @return Especificación de tipo {@link Specification} para el filtro de estado, o {@code null} si es nulo.
     */
    public static Specification<Incidencia> hasStatus(EstadoIncidencia status) {
        if (status == null) {
            return null;
        }
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    private static final String ACCENTED_CHARS = "áéíóúàèìòùäëïöüñ";
    private static final String PLAIN_CHARS = "aeiouaeiouaeioun";

    /**
     * Genera una especificación que filtra incidencias por distrito municipal,
     * normalizando mayúsculas/minúsculas, espacios exteriores, diacríticos (tildes)
     * y el prefijo opcional {@code "Distrito "} presente en los datos semilla y de geocodificación.
     * <p>
     * Utiliza la función SQL estándar {@code TRANSLATE} (compatible con PostgreSQL y H2)
     * combinada con una lista cerrada de variantes exactas ({@code "<nombre>"} y
     * {@code "distrito <nombre>"}) para evitar falsos positivos entre distritos distintos.
     * </p>
     *
     * @param district Nombre del distrito a filtrar.
     * @return Especificación de tipo {@link Specification} para el filtro de distrito, o {@code null} si es vacío.
     */
    public static Specification<Incidencia> hasDistrict(String district) {
        String baseName = canonicalDistrictKey(district);
        if (baseName == null) {
            return null;
        }
        List<String> candidates = List.of(baseName, "distrito " + baseName);

        return (root, query, cb) -> {
            Expression<String> normalizedColumn = cb.function(
                    "translate",
                    String.class,
                    cb.lower(cb.trim(root.get("district"))),
                    cb.literal(ACCENTED_CHARS),
                    cb.literal(PLAIN_CHARS)
            );
            return normalizedColumn.in(candidates);
        };
    }

    /**
     * Devuelve la forma canónica de un nombre de distrito para reutilizarla de forma coherente
     * tanto en consultas SQL ({@link #hasDistrict(String)}) como en claves de caché.
     * <p>
     * Colapsa espacios redundantes, convierte a minúsculas, elimina marcas diacríticas (tildes)
     * y retira el prefijo inicial {@code "distrito "} si está presente.
     * </p>
     *
     * @param district Nombre de distrito sin normalizar (puede ser {@code null}).
     * @return Nombre canónico del distrito, o {@code null} si el texto es nulo, vacío o solo contiene espacios.
     */
    public static String canonicalDistrictKey(String district) {
        if (district == null || district.trim().isEmpty()) {
            return null;
        }
        String normalized = normalizeDistrictName(district);
        String baseName = normalized.replaceFirst("^distrito(?:\\s+|$)", "").trim();
        return baseName.isEmpty() ? null : baseName;
    }

    /**
     * Normaliza un nombre de distrito eliminando espacios redundantes, convirtiendo a minúsculas
     * y retirando marcas diacríticas (tildes) para comparación homogénea.
     *
     * @param raw Texto de distrito sin normalizar.
     * @return Texto normalizado en minúsculas y sin diacríticos.
     */
    private static String normalizeDistrictName(String raw) {
        String collapsed = raw.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        return Normalizer.normalize(collapsed, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
    }

    /**
     * Genera una especificación que filtra incidencias por prioridad técnica exacta.
     *
     * @param priority Prioridad de la incidencia a filtrar.
     * @return Especificación de tipo {@link Specification} para el filtro de prioridad, o {@code null} si es nula.
     */
    public static Specification<Incidencia> hasPriority(PrioridadIncidencia priority) {
        if (priority == null) {
            return null;
        }
        return (root, query, cb) -> cb.equal(root.get("priority"), priority);
    }

    /**
     * Genera una especificación que filtra incidencias con al menos una tarea activa
     * asignada al departamento indicado, mediante subconsulta correlacionada {@code EXISTS}.
     *
     * @param departmentId Identificador numérico del departamento municipal.
     * @return Especificación de tipo {@link Specification} para el filtro de departamento, o {@code null} si es nulo.
     */
    public static Specification<Incidencia> hasDepartment(Long departmentId) {
        if (departmentId == null) {
            return null;
        }
        return (root, query, cb) -> {
            Subquery<Long> subquery = query.subquery(Long.class);
            Root<Tareas> tareas = subquery.from(Tareas.class);
            subquery.select(tareas.get("id")).where(
                    cb.equal(tareas.get("incident"), root),
                    cb.equal(tareas.get("department").get("id"), departmentId),
                    cb.isTrue(tareas.get("isActive"))
            );
            return cb.exists(subquery);
        };
    }

    /**
     * Genera una especificación que filtra incidencias sin ninguna tarea activa asignada
     * a un departamento, mediante subconsulta correlacionada {@code NOT EXISTS}.
     *
     * @return Especificación de tipo {@link Specification} para incidencias sin departamento.
     */
    public static Specification<Incidencia> hasNoDepartment() {
        return (root, query, cb) -> {
            Subquery<Long> subquery = query.subquery(Long.class);
            Root<Tareas> tareas = subquery.from(Tareas.class);
            subquery.select(tareas.get("id")).where(
                    cb.equal(tareas.get("incident"), root),
                    cb.isTrue(tareas.get("isActive"))
            );
            return cb.not(cb.exists(subquery));
        };
    }

    /**
     * Genera una especificación que filtra incidencias con al menos una tarea activa
     * asignada al técnico indicado, mediante subconsulta correlacionada {@code EXISTS}.
     *
     * @param technicianId Identificador numérico del usuario técnico asignado.
     * @return Especificación de tipo {@link Specification} para el ámbito de técnico, o {@code null} si es nulo.
     */
    public static Specification<Incidencia> hasAssignedTechnician(Long technicianId) {
        if (technicianId == null) {
            return null;
        }
        return (root, query, cb) -> {
            Subquery<Long> subquery = query.subquery(Long.class);
            Root<Tareas> tareas = subquery.from(Tareas.class);
            subquery.select(tareas.get("id")).where(
                    cb.equal(tareas.get("incident"), root),
                    cb.equal(tareas.get("technician").get("id"), technicianId),
                    cb.isTrue(tareas.get("isActive"))
            );
            return cb.exists(subquery);
        };
    }

    /**
     * Genera una especificación que excluye las incidencias en estados finales
     * ({@link EstadoIncidencia#CLOSED} y {@link EstadoIncidencia#REJECTED}) para el ámbito
     * operativo por defecto cuando no hay filtro de estado explícito.
     *
     * @return Especificación de tipo {@link Specification} para estados operativos activos.
     */
    public static Specification<Incidencia> isActiveOperationalStatus() {
        return (root, query, cb) -> cb.not(
                root.get("status").in(List.of(EstadoIncidencia.CLOSED, EstadoIncidencia.REJECTED))
        );
    }

    /**
     * Genera una especificación que filtra incidencias con coordenadas válidas no nulas
     * dentro de la caja geográfica {@code [minLat, maxLat]} y {@code [minLng, maxLng]},
     * sin acoplar exclusiones de estado para permitir consultas explícitas de cualquier estado.
     *
     * @param minLat Latitud mínima del área visible (inclusive).
     * @param maxLat Latitud máxima del área visible (inclusive).
     * @param minLng Longitud mínima del área visible (inclusive).
     * @param maxLng Longitud máxima del área visible (inclusive).
     * @return Especificación de tipo {@link Specification} por área visible, o {@code null} si algún límite es nulo.
     */
    public static Specification<Incidencia> withinBoundingBox(
            Double minLat, Double maxLat, Double minLng, Double maxLng) {
        if (minLat == null || maxLat == null || minLng == null || maxLng == null) {
            return null;
        }
        return (root, query, cb) -> cb.and(
                cb.isNotNull(root.get("latitude")),
                cb.isNotNull(root.get("longitude")),
                cb.between(root.get("latitude"), minLat, maxLat),
                cb.between(root.get("longitude"), minLng, maxLng)
        );
    }

    /**
     * Construye una especificación combinada a partir del DTO de criterios de búsqueda,
     * aplicando todos los predicados activos mediante {@code AND}.
     * <p>
     * Los filtros de estado, prioridad y departamento solo se aplican si
     * {@code criteria.includeInternalFilters()} es {@code true}; en caso contrario se omiten
     * silenciosamente (control de acceso RBAC).
     * </p>
     *
     * @param criteria Criterios de búsqueda multicriterio (puede ser {@code null}).
     * @return Especificación combinada con todos los predicados activos; {@code Specification.where(null)} si ninguno aplica.
     */
    public static Specification<Incidencia> build(IncidentFilterCriteria criteria) {
        if (criteria == null) {
            return Specification.where(null);
        }
        Specification<Incidencia> spec = Specification.where(null);
        spec = andIfNotNull(spec, hasTextSearch(criteria.text()));
        spec = andIfNotNull(spec, hasCategory(criteria.category()));
        spec = andIfNotNull(spec, hasCreatedAfter(criteria.start()));
        spec = andIfNotNull(spec, hasCreatedBefore(criteria.end()));
        spec = andIfNotNull(spec, hasDistrict(criteria.district()));
        if (criteria.includeInternalFilters()) {
            spec = andIfNotNull(spec, hasStatus(criteria.status()));
            spec = andIfNotNull(spec, hasPriority(criteria.priority()));
            spec = andIfNotNull(spec, hasDepartment(criteria.departmentId()));
            if (criteria.unassignedDepartment()) {
                spec = andIfNotNull(spec, hasNoDepartment());
            }
        }
        return spec;
    }

    /**
     * Construye una especificación combinada con los criterios de la firma previa.
     * <p>
     * Sobrecarga retrocompatible que delega en {@link #build(IncidentFilterCriteria)} sin
     * distrito, prioridad ni departamento.
     * </p>
     *
     * @param text          Texto libre para buscar en título y descripción (opcional).
     * @param category      Categoría exacta de la incidencia (opcional).
     * @param start         Fecha de inicio del rango de creación (opcional).
     * @param end           Fecha de fin del rango de creación (opcional).
     * @param status        Estado del ciclo de vida de la incidencia (opcional).
     * @param includeStatus Si {@code true}, incluye el filtro de estado; si {@code false}, lo ignora.
     * @return Especificación combinada con todos los predicados activos; {@code Specification.where(null)} si ninguno aplica.
     */
    public static Specification<Incidencia> build(String text, String category,
                                                   OffsetDateTime start, OffsetDateTime end,
                                                   EstadoIncidencia status, boolean includeStatus) {
        return build(new IncidentFilterCriteria(text, category, start, end, status,
                null, null, null, false, includeStatus));
    }

    /**
     * Combina dos especificaciones con {@code AND} si la segunda no es nula.
     *
     * @param base      Especificación base.
     * @param addition  Especificación a añadir con {@code AND} si no es nula.
     * @return Especificación combinada.
     */
    private static Specification<Incidencia> andIfNotNull(Specification<Incidencia> base,
                                                            Specification<Incidencia> addition) {
        return addition != null ? base.and(addition) : base;
    }
}
