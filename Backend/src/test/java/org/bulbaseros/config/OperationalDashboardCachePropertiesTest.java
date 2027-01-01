package org.bulbaseros.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas unitarias para {@link OperationalDashboardCacheProperties}.
 */
class OperationalDashboardCachePropertiesTest {

    @Test
    void deberiaUsarValoresPorDefecto() {
        OperationalDashboardCacheProperties properties = new OperationalDashboardCacheProperties();

        assertTrue(properties.isEnabled());
        assertEquals(60L, properties.getTtlSeconds());
        assertEquals(500L, properties.getMaxSize());
        assertEquals(60L, properties.resolveTtlSeconds());
        assertEquals(500L, properties.resolveMaxSize());
    }

    @Test
    void deberiaRespetarValoresPersonalizadosValidos() {
        OperationalDashboardCacheProperties properties = new OperationalDashboardCacheProperties();
        properties.setEnabled(false);
        properties.setTtlSeconds(120L);
        properties.setMaxSize(250L);

        assertFalse(properties.isEnabled());
        assertEquals(120L, properties.resolveTtlSeconds());
        assertEquals(250L, properties.resolveMaxSize());
    }

    @Test
    void deberiaAplicarFallbackSeguroCuandoValoresSonCero() {
        OperationalDashboardCacheProperties properties = new OperationalDashboardCacheProperties();
        properties.setTtlSeconds(0L);
        properties.setMaxSize(0L);

        assertEquals(OperationalDashboardCacheProperties.DEFAULT_TTL_SECONDS, properties.resolveTtlSeconds());
        assertEquals(OperationalDashboardCacheProperties.DEFAULT_MAX_SIZE, properties.resolveMaxSize());
    }

    @Test
    void deberiaAplicarFallbackSeguroCuandoValoresSonNegativos() {
        OperationalDashboardCacheProperties properties = new OperationalDashboardCacheProperties();
        properties.setTtlSeconds(-15L);
        properties.setMaxSize(-100L);

        assertEquals(OperationalDashboardCacheProperties.DEFAULT_TTL_SECONDS, properties.resolveTtlSeconds());
        assertEquals(OperationalDashboardCacheProperties.DEFAULT_MAX_SIZE, properties.resolveMaxSize());
    }
}
