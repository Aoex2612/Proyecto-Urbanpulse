package org.bulbaseros.service.cache;

import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.bulbaseros.config.OperationalDashboardCacheConfig;
import org.bulbaseros.dto.CreateIncidentRequest;
import org.bulbaseros.dto.v2.OperationalDashboardKpisResponseV2;
import org.bulbaseros.entity.RolUsuario;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.repository.IncidenciaRepository;
import org.bulbaseros.repository.UserRepository;
import org.bulbaseros.service.IncidentService;
import org.bulbaseros.service.OperationalDashboardService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Collection;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Prueba de integración en contexto Spring Boot con H2 y Actuator para verificar:
 * <ul>
 *   <li>Aciertos de caché y recálculo tras confirmar una transacción que crea una incidencia (RF-12, RF-17).</li>
 *   <li>Coherencia de KPIs tras el rollback de una transacción fallida (RF-17).</li>
 *   <li>Registro único de métricas Micrometer ({@code cache.gets}, {@code cache.evictions}, {@code cache.size})
 *       sin doble registro para {@code operationalDashboardKpis} (RF-21).</li>
 * </ul>
 */
@SpringBootTest
class OperationalDashboardCacheSpringIntegrationTest {

    @Autowired
    private OperationalDashboardService operationalDashboardService;

    @Autowired
    private IncidentService incidentService;

    @Autowired
    private OperationalDashboardKpisCache operationalDashboardKpisCache;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private IncidenciaRepository incidenciaRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private MeterRegistry meterRegistry;

    private String operatorEmail;
    private String citizenEmail;

    @BeforeEach
    void setUp() {
        operationalDashboardKpisCache.evictNow();

        operatorEmail = "cache.op." + UUID.randomUUID() + "@urbanpulse.es";
        Usuario operator = new Usuario(operatorEmail, "$2a$10$hashedPass", "Cache Operator");
        operator.setRole(RolUsuario.OPERATOR);
        userRepository.save(operator);

        citizenEmail = "cache.cit." + UUID.randomUUID() + "@urbanpulse.es";
        Usuario citizen = new Usuario(citizenEmail, "$2a$10$hashedPass", "Cache Citizen");
        citizen.setRole(RolUsuario.CITIZEN);
        userRepository.save(citizen);
    }

    private CreateIncidentRequest buildCreateRequest(String title, String category) {
        CreateIncidentRequest req = new CreateIncidentRequest();
        req.setTitle(title);
        req.setDescription("Descripción de prueba caché");
        req.setCategory(category);
        req.setLatitude(36.7213);
        req.setLongitude(-4.4214);
        req.setAddress("Calle Larios 10");
        req.setDistrict("Centro");
        req.setNeighborhood("Centro");
        return req;
    }

    @Test
    @DisplayName("Dos lecturas producen hit, commit invalida y recalcula, rollback mantiene coherencia y metricas sin duplicados")
    void shouldHitCacheInvalidateOnCommitKeepConsistentOnRollbackAndExposeUniqueMetrics() {
        String category = "CACHE_TEST_" + UUID.randomUUID().toString().substring(0, 8);

        // (a) Dos lecturas -> miss + hit
        OperationalDashboardKpisResponseV2 firstRead = operationalDashboardService.getOperationalKpis(
                null, category, null, null, null, null, null, null, false, operatorEmail);
        OperationalDashboardKpisResponseV2 secondRead = operationalDashboardService.getOperationalKpis(
                null, category, null, null, null, null, null, null, false, operatorEmail);

        assertEquals(0L, firstRead.getActiveIncidents());
        assertEquals(firstRead.getGeneratedAt(), secondRead.getGeneratedAt());

        // Escritura confirmada -> invalida caché tras commit
        transactionTemplate.executeWithoutResult(status ->
                incidentService.createIncident(buildCreateRequest("Incidencia confirmada", category), citizenEmail)
        );

        OperationalDashboardKpisResponseV2 afterCommit = operationalDashboardService.getOperationalKpis(
                null, category, null, null, null, null, null, null, false, operatorEmail);
        assertEquals(1L, afterCommit.getActiveIncidents());

        // (b) Escritura con rollback -> los KPIs siguen reflejando solo la incidencia confirmada
        assertThrows(RuntimeException.class, () -> transactionTemplate.executeWithoutResult(status -> {
            incidentService.createIncident(buildCreateRequest("Incidencia revertida", category), citizenEmail);
            throw new RuntimeException("Fallo simulado para forzar rollback");
        }));

        OperationalDashboardKpisResponseV2 afterRollback = operationalDashboardService.getOperationalKpis(
                null, category, null, null, null, null, null, null, false, operatorEmail);
        assertEquals(1L, afterRollback.getActiveIncidents());

        // (c) Verificar métricas Actuator sin doble registro para operationalDashboardKpis
        Collection<FunctionCounter> hitCounters = meterRegistry.find("cache.gets")
                .tags("cache", OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE, "result", "hit")
                .functionCounters();
        Collection<FunctionCounter> missCounters = meterRegistry.find("cache.gets")
                .tags("cache", OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE, "result", "miss")
                .functionCounters();
        Collection<FunctionCounter> evictionCounters = meterRegistry.find("cache.evictions")
                .tags("cache", OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE)
                .functionCounters();
        Collection<Gauge> sizeGauges = meterRegistry.find("cache.size")
                .tags("cache", OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE)
                .gauges();

        assertEquals(1, hitCounters.size(), "Debe existir exactamente una serie cache.gets[result=hit]");
        assertEquals(1, missCounters.size(), "Debe existir exactamente una serie cache.gets[result=miss]");
        assertEquals(1, evictionCounters.size(), "Debe existir exactamente una serie cache.evictions");
        assertEquals(1, sizeGauges.size(), "Debe existir exactamente una serie cache.size");

        FunctionCounter hits = hitCounters.iterator().next();
        FunctionCounter misses = missCounters.iterator().next();
        assertNotNull(hits);
        assertNotNull(misses);
        assertTrue(hits.count() >= 1.0, "Debe haberse registrado al menos 1 hit en caché");
        assertTrue(misses.count() >= 2.0, "Deben haberse registrado al menos 2 misses (inicial y tras invalidación)");
    }
}
