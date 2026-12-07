package org.bulbaseros.externaldata.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/**
 * Pruebas unitarias de {@link EmtFreshnessPolicy}.
 */
class EmtFreshnessPolicyTest {

    private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");
    private static final long MAX_AGE_MS = Duration.ofMinutes(5).toMillis();
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private final EmtFreshnessPolicy policy = new EmtFreshnessPolicy(CLOCK, MAX_AGE_MS);

    @Test
    void unDatoDentroDeLosCincoMinutosEsFresco() {
        assertThat(policy.isFresh(NOW.minus(Duration.ofMinutes(4)))).isTrue();
        assertThat(policy.isFresh(NOW)).isTrue();
    }

    @Test
    void exactamenteCincoMinutosSeConsideraCaducado() {
        assertThat(policy.isFresh(NOW.minus(Duration.ofMinutes(5)))).isFalse();
    }

    @Test
    void unDatoFueraDeLosCincoMinutosEsCaducado() {
        assertThat(policy.isFresh(NOW.minus(Duration.ofMinutes(6)))).isFalse();
    }

    @Test
    void unDatoSinObservacionSeConsideraCaducado() {
        assertThat(policy.isFresh(null)).isFalse();
    }
}
