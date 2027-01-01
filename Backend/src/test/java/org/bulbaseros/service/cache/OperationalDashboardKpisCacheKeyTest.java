package org.bulbaseros.service.cache;

import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.service.OperationalDashboardService;
import org.bulbaseros.specification.IncidentSpecifications;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Pruebas unitarias para {@link OperationalDashboardKpisCacheKey} y
 * {@link IncidentSpecifications#canonicalDistrictKey(String)}.
 */
class OperationalDashboardKpisCacheKeyTest {

    @Test
    void canonicalDistrictKeyNormalizesSpacesCaseDiacriticsAndPrefix() {
        assertEquals("centro", IncidentSpecifications.canonicalDistrictKey("  Centro  "));
        assertEquals("centro", IncidentSpecifications.canonicalDistrictKey("Distrito Centro"));
        assertEquals("centro", IncidentSpecifications.canonicalDistrictKey("  DISTRITO   centro "));
        assertEquals("chamberi", IncidentSpecifications.canonicalDistrictKey("Chamberí"));
        assertEquals("san blas-canillejas", IncidentSpecifications.canonicalDistrictKey("Distrito   San   Blas-Canillejas"));
        assertNull(IncidentSpecifications.canonicalDistrictKey(null));
        assertNull(IncidentSpecifications.canonicalDistrictKey("   "));
        assertNull(IncidentSpecifications.canonicalDistrictKey("distrito "));
        assertNull(IncidentSpecifications.canonicalDistrictKey("DISTRITO   "));
    }

    @Test
    void categoryNormalizationTrimsLowercasesAndMapsBlankToNull() {
        OperationalDashboardService.CallerScope global = new OperationalDashboardService.CallerScope(false, null);

        OperationalDashboardKpisCacheKey trimmedLower = OperationalDashboardKpisCacheKey.from(
                global, "  Alumbrado Público  ", null, null, null, null, null, null, false);
        OperationalDashboardKpisCacheKey canonical = OperationalDashboardKpisCacheKey.from(
                global, "alumbrado público", null, null, null, null, null, null, false);
        OperationalDashboardKpisCacheKey empty = OperationalDashboardKpisCacheKey.from(
                global, "", null, null, null, null, null, null, false);
        OperationalDashboardKpisCacheKey spaces = OperationalDashboardKpisCacheKey.from(
                global, "   ", null, null, null, null, null, null, false);

        assertEquals("alumbrado público", trimmedLower.category());
        assertEquals(trimmedLower, canonical);
        assertNull(empty.category());
        assertNull(spaces.category());
        assertEquals(empty, spaces);
    }

    @Test
    void equivalentFiltersProduceEqualGlobalKeysAcrossTimezones() {
        UUID deptId = UUID.randomUUID();
        OffsetDateTime startUtc = OffsetDateTime.of(2026, 5, 1, 10, 0, 0, 0, ZoneOffset.UTC);
        OffsetDateTime startPlusTwo = OffsetDateTime.of(2026, 5, 1, 12, 0, 0, 0, ZoneOffset.ofHours(2));
        OffsetDateTime endUtc = OffsetDateTime.of(2026, 5, 10, 18, 30, 0, 0, ZoneOffset.UTC);
        OffsetDateTime endMinusThree = OffsetDateTime.of(2026, 5, 10, 15, 30, 0, 0, ZoneOffset.ofHours(-3));

        OperationalDashboardKpisCacheKey key1 = OperationalDashboardKpisCacheKey.from(
                new OperationalDashboardService.CallerScope(false, null),
                "  Iluminación ",
                startUtc,
                endUtc,
                EstadoIncidencia.ASSIGNED,
                "Distrito   Chamberí",
                PrioridadIncidencia.HIGH,
                deptId,
                false
        );

        OperationalDashboardKpisCacheKey key2 = OperationalDashboardKpisCacheKey.from(
                null,
                "iluminación",
                startPlusTwo,
                endMinusThree,
                EstadoIncidencia.ASSIGNED,
                " chamberi ",
                PrioridadIncidencia.HIGH,
                deptId,
                false
        );

        assertEquals(key1, key2);
        assertEquals("GLOBAL", key1.scopeKey());
        assertEquals("iluminación", key1.category());
        assertEquals("chamberi", key1.district());
        assertEquals(Instant.parse("2026-05-01T10:00:00Z"), key1.startInstant());
        assertEquals(Instant.parse("2026-05-10T18:30:00Z"), key1.endInstant());
    }

    @Test
    void technicianScopeIsolatesByIdAndIgnoresDepartmentFilters() {
        UUID deptId = UUID.randomUUID();
        OperationalDashboardService.CallerScope tech1 = new OperationalDashboardService.CallerScope(true, 10L);
        OperationalDashboardService.CallerScope tech2 = new OperationalDashboardService.CallerScope(true, 20L);
        OperationalDashboardService.CallerScope global = new OperationalDashboardService.CallerScope(false, null);

        OperationalDashboardKpisCacheKey tech1WithDept = OperationalDashboardKpisCacheKey.from(
                tech1, "   ", null, null, null, null, null, deptId, true);
        OperationalDashboardKpisCacheKey tech1WithoutDept = OperationalDashboardKpisCacheKey.from(
                tech1, null, null, null, null, null, null, null, false);
        OperationalDashboardKpisCacheKey tech2Key = OperationalDashboardKpisCacheKey.from(
                tech2, null, null, null, null, null, null, null, false);
        OperationalDashboardKpisCacheKey globalKey = OperationalDashboardKpisCacheKey.from(
                global, null, null, null, null, null, null, null, false);

        assertEquals("TECH:10", tech1WithDept.scopeKey());
        assertNull(tech1WithDept.departmentPublicId());
        assertFalse(tech1WithDept.unassignedDepartment());
        assertNull(tech1WithDept.category());
        assertEquals(tech1WithDept, tech1WithoutDept);
        assertNotEquals(tech1WithDept, tech2Key);
        assertNotEquals(tech1WithDept, globalKey);
    }
}
