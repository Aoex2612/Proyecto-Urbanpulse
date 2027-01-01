package org.bulbaseros.service.cache;

import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.service.OperationalDashboardService;
import org.bulbaseros.specification.IncidentSpecifications;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.UUID;

/**
 * Clave canónica e inmutable para indexar las entradas de la caché de KPIs del Dashboard Operativo.
 * <p>
 * Garantiza el aislamiento estricto por ámbito de seguridad ({@code "GLOBAL"} para roles globales
 * y {@code "TECH:<id>"} para técnicos) y normaliza los filtros estructurados para que consultas
 * equivalentes reutilicen la misma entrada de caché (RF-3, RF-7, RF-8, RF-9).
 * </p>
 *
 * @param scopeKey             Identificador de ámbito ({@code "GLOBAL"} o {@code "TECH:<technicianId>"}).
 * @param category             Categoría normalizada en minúsculas sin espacios exteriores, o {@code null}.
 * @param startInstant         Instante UTC de inicio del rango de creación, o {@code null}.
 * @param endInstant           Instante UTC de fin del rango de creación, o {@code null}.
 * @param status               Estado explícito de la incidencia, o {@code null}.
 * @param district             Clave canónica del distrito (vía {@link IncidentSpecifications#canonicalDistrictKey(String)}), o {@code null}.
 * @param priority             Prioridad técnica de la incidencia, o {@code null}.
 * @param departmentPublicId   UUID público del departamento (forzado a {@code null} para técnicos).
 * @param unassignedDepartment {@code true} si se filtran incidencias sin departamento (forzado a {@code false} para técnicos).
 */
public record OperationalDashboardKpisCacheKey(
        String scopeKey,
        String category,
        Instant startInstant,
        Instant endInstant,
        EstadoIncidencia status,
        String district,
        PrioridadIncidencia priority,
        UUID departmentPublicId,
        boolean unassignedDepartment
) {

    /**
     * Construye una clave de caché canónica a partir del ámbito operativo resuelto y los
     * filtros estructurados de la consulta de KPIs.
     * <p>
     * Para el ámbito de técnico ({@code scope != null && scope.technician()}), fuerza
     * {@code departmentPublicId = null} y {@code unassignedDepartment = false} (RF-9).
     * Las fechas se convierten a {@link Instant} para equiparar instantes equivalentes en
     * distintos husos horarios (RF-3).
     * </p>
     *
     * @param scope                Ámbito operativo resuelto del usuario autenticado.
     * @param category             Categoría de la incidencia (opcional).
     * @param start                Fecha y hora de inicio del rango de creación (opcional).
     * @param end                  Fecha y hora de fin del rango de creación (opcional).
     * @param status               Estado de la incidencia (opcional).
     * @param district             Distrito municipal (opcional).
     * @param priority             Prioridad técnica (opcional).
     * @param departmentPublicId   UUID público del departamento (opcional, ignorado para técnicos).
     * @param unassignedDepartment Indica si se filtran incidencias sin departamento (ignorado para técnicos).
     * @return Instancia inmutable de {@link OperationalDashboardKpisCacheKey}.
     */
    public static OperationalDashboardKpisCacheKey from(
            OperationalDashboardService.CallerScope scope,
            String category,
            OffsetDateTime start,
            OffsetDateTime end,
            EstadoIncidencia status,
            String district,
            PrioridadIncidencia priority,
            UUID departmentPublicId,
            boolean unassignedDepartment
    ) {
        boolean isTechnician = scope != null && scope.technician();
        String scopeKey = isTechnician ? "TECH:" + scope.technicianId() : "GLOBAL";
        UUID effectiveDepartmentPublicId = isTechnician ? null : departmentPublicId;
        boolean effectiveUnassignedDepartment = !isTechnician && unassignedDepartment;

        return new OperationalDashboardKpisCacheKey(
                scopeKey,
                normalizeCategory(category),
                start != null ? start.toInstant() : null,
                end != null ? end.toInstant() : null,
                status,
                IncidentSpecifications.canonicalDistrictKey(district),
                priority,
                effectiveDepartmentPublicId,
                effectiveUnassignedDepartment
        );
    }

    /**
     * Normaliza una categoría recortando espacios exteriores y convirtiendo a minúsculas.
     *
     * @param category Texto de categoría sin normalizar.
     * @return Categoría normalizada, o {@code null} si es nula o solo contiene espacios.
     */
    private static String normalizeCategory(String category) {
        if (category == null) {
            return null;
        }
        String normalized = category.trim().toLowerCase(Locale.ROOT);
        return normalized.isEmpty() ? null : normalized;
    }
}
