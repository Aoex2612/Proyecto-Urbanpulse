package org.bulbaseros.externaldata.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Política de frescura de los datos de EMT (RF-8).
 *
 * <p>Un dato es fresco solo si su {@code observedAt} es estrictamente posterior a
 * {@code now - maxAge}. En el límite exacto de {@code maxAge} se considera
 * caducado. La antigüedad máxima es configurable mediante
 * {@code external-data.emt.max-age-ms} (5 minutos por defecto).</p>
 */
@Component
public class EmtFreshnessPolicy {

    private final Clock clock;
    private final Duration maxAge;

    /**
     * Construye la política con el reloj y la antigüedad máxima configurada.
     *
     * @param clock    reloj en UTC
     * @param maxAgeMs antigüedad máxima en milisegundos
     */
    public EmtFreshnessPolicy(
            Clock clock,
            @Value("${external-data.emt.max-age-ms:300000}") long maxAgeMs) {
        this.clock = clock;
        this.maxAge = Duration.ofMillis(maxAgeMs);
    }

    /**
     * Comprueba si un dato observado es fresco respecto al instante actual.
     *
     * @param observedAt marca temporal UTC de la observación
     * @return {@code true} si es posterior a {@code now - maxAge}; {@code false} si
     *         es nulo, caduca o está justo en el límite
     */
    public boolean isFresh(Instant observedAt) {
        return isFresh(observedAt, clock.instant());
    }

    /**
     * Comprueba si un dato observado es fresco respecto a un instante dado.
     *
     * @param observedAt marca temporal UTC de la observación
     * @param now        instante de referencia
     * @return {@code true} si es posterior a {@code now - maxAge}
     */
    public boolean isFresh(Instant observedAt, Instant now) {
        if (observedAt == null) {
            return false;
        }
        return observedAt.isAfter(now.minus(maxAge));
    }
}
