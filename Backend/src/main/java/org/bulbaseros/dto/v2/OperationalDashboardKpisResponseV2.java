package org.bulbaseros.dto.v2;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * DTO de respuesta para los indicadores clave de rendimiento (KPIs) del Dashboard Operativo en la API v2.
 * <p>
 * Agrupa los seis contadores e indicadores operativos calculados sobre el conjunto filtrado de incidencias
 * (acotado obligatoriamente a las asignaciones activas cuando el usuario tiene rol {@code TECHNICIAN}),
 * junto con metadatos de conteo y marca temporal de generación.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OperationalDashboardKpisResponseV2 {

    /**
     * Número de incidencias activas en los estados {@code REPORTED}, {@code VALIDATED},
     * {@code ASSIGNED}, {@code IN_PROGRESS} y {@code REOPENED}.
     */
    private long activeIncidents;

    /**
     * Número de incidencias pendientes de validación (estado {@code REPORTED}).
     * Para el rol {@code TECHNICIAN} será habitualmente {@code 0}.
     */
    private long pendingValidation;

    /**
     * Número de incidencias en curso operativo (estados {@code ASSIGNED} e {@code IN_PROGRESS}).
     */
    private long assignedOrInProgress;

    /**
     * Número de incidencias activas con prioridad {@code CRITICAL}, plazo SLA vencido
     * o con menos del 20 % del plazo SLA restante (más del 80 % consumido).
     */
    private long criticalOrSlaAtRisk;

    /**
     * Número de incidencias resueltas o cerradas ({@code RESOLVED}, {@code CLOSED})
     * en los últimos 7 días naturales (sin filtro de fechas) o creadas dentro del rango filtrado.
     */
    private long recentlyResolved;

    /**
     * Porcentaje de cumplimiento de SLA en el rango {@code [0.0, 100.0]} excluyendo incidencias
     * {@code REJECTED}; es {@code null} cuando no existen incidencias evaluables.
     */
    private Double slaComplianceRate;

    /**
     * Número total de incidencias evaluables utilizadas para calcular el cumplimiento de SLA.
     */
    private long evaluableSlaCount;

    /**
     * Número total de incidencias que coinciden con los filtros y el ámbito del usuario.
     */
    private long totalFilteredIncidents;

    /**
     * Fecha y hora UTC en la que se calcularon los indicadores.
     */
    private OffsetDateTime generatedAt;
}
