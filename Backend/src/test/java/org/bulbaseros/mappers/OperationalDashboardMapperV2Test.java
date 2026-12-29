package org.bulbaseros.mappers;

import org.bulbaseros.dto.v2.OperationalDashboardKpisResponseV2;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Pruebas unitarias para {@link OperationalDashboardMapperV2}.
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
class OperationalDashboardMapperV2Test {

    private final OperationalDashboardMapperV2 mapper = new OperationalDashboardMapperV2();

    @Test
    @DisplayName("Debe mapear todos los KPIs operativos con porcentaje de SLA calculado")
    void shouldMapAllOperationalKpisWithSlaRate() {
        OffsetDateTime generatedAt = OffsetDateTime.of(2026, 12, 19, 10, 30, 0, 0, ZoneOffset.UTC);

        OperationalDashboardKpisResponseV2 result = mapper.toKpisResponse(
                12L,
                3L,
                7L,
                4L,
                5L,
                87.5,
                8L,
                20L,
                generatedAt
        );

        assertNotNull(result);
        assertEquals(12L, result.getActiveIncidents());
        assertEquals(3L, result.getPendingValidation());
        assertEquals(7L, result.getAssignedOrInProgress());
        assertEquals(4L, result.getCriticalOrSlaAtRisk());
        assertEquals(5L, result.getRecentlyResolved());
        assertEquals(87.5, result.getSlaComplianceRate());
        assertEquals(8L, result.getEvaluableSlaCount());
        assertEquals(20L, result.getTotalFilteredIncidents());
        assertEquals(generatedAt, result.getGeneratedAt());
    }

    @Test
    @DisplayName("Debe mantener slaComplianceRate como null cuando no existen incidencias evaluables")
    void shouldPreserveNullSlaComplianceRateWhenNoEvaluableIncidents() {
        OffsetDateTime generatedAt = OffsetDateTime.of(2026, 12, 19, 11, 0, 0, 0, ZoneOffset.UTC);

        OperationalDashboardKpisResponseV2 result = mapper.toKpisResponse(
                0L,
                0L,
                0L,
                0L,
                0L,
                null,
                0L,
                2L,
                generatedAt
        );

        assertNotNull(result);
        assertEquals(0L, result.getActiveIncidents());
        assertEquals(0L, result.getPendingValidation());
        assertEquals(0L, result.getAssignedOrInProgress());
        assertEquals(0L, result.getCriticalOrSlaAtRisk());
        assertEquals(0L, result.getRecentlyResolved());
        assertNull(result.getSlaComplianceRate());
        assertEquals(0L, result.getEvaluableSlaCount());
        assertEquals(2L, result.getTotalFilteredIncidents());
        assertEquals(generatedAt, result.getGeneratedAt());
    }
}
