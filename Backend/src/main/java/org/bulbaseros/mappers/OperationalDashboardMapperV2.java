package org.bulbaseros.mappers;

import org.bulbaseros.dto.v2.OperationalDashboardKpisResponseV2;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;

/**
 * Mapeador de componentes Spring para construir la respuesta de indicadores operativos
 * del Dashboard Operativo ({@link OperationalDashboardKpisResponseV2}) en la API v2.
 * <p>
 * Desacopla la construcción del DTO de KPIs de las entidades JPA de dominio y de la lógica
 * de agregación del servicio operativo.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
@Component
public class OperationalDashboardMapperV2 {

    /**
     * Construye el DTO {@link OperationalDashboardKpisResponseV2} a partir de las métricas
     * operativas calculadas sobre el ámbito filtrado.
     *
     * @param activeIncidents        Total de incidencias activas ({@code REPORTED}, {@code VALIDATED},
     *                               {@code ASSIGNED}, {@code IN_PROGRESS}, {@code REOPENED}).
     * @param pendingValidation      Total de incidencias pendientes de validar ({@code REPORTED}).
     * @param assignedOrInProgress   Total de incidencias asignadas o en progreso ({@code ASSIGNED}, {@code IN_PROGRESS}).
     * @param criticalOrSlaAtRisk    Total de incidencias activas críticas o en riesgo de SLA.
     * @param recentlyResolved       Total de incidencias resueltas recientes según ventana o rango filtrado.
     * @param slaComplianceRate      Porcentaje de cumplimiento de SLA, o {@code null} si no hay evaluables.
     * @param evaluableSlaCount      Total de incidencias evaluables para el cálculo de SLA.
     * @param totalFilteredIncidents Total de incidencias coincidentes con los filtros aplicados.
     * @param generatedAt            Marca temporal de generación de los indicadores.
     * @return DTO {@link OperationalDashboardKpisResponseV2} listo para serializar.
     */
    public OperationalDashboardKpisResponseV2 toKpisResponse(
            long activeIncidents,
            long pendingValidation,
            long assignedOrInProgress,
            long criticalOrSlaAtRisk,
            long recentlyResolved,
            Double slaComplianceRate,
            long evaluableSlaCount,
            long totalFilteredIncidents,
            OffsetDateTime generatedAt
    ) {
        return OperationalDashboardKpisResponseV2.builder()
                .activeIncidents(activeIncidents)
                .pendingValidation(pendingValidation)
                .assignedOrInProgress(assignedOrInProgress)
                .criticalOrSlaAtRisk(criticalOrSlaAtRisk)
                .recentlyResolved(recentlyResolved)
                .slaComplianceRate(slaComplianceRate)
                .evaluableSlaCount(evaluableSlaCount)
                .totalFilteredIncidents(totalFilteredIncidents)
                .generatedAt(generatedAt)
                .build();
    }
}
