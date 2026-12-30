package org.bulbaseros.config;

import io.micrometer.core.instrument.MeterRegistry;
import org.bulbaseros.service.resilience.CircuitBreaker;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuración centralizada de instancias aisladas de {@link CircuitBreaker}
 * para las integraciones externas de UrbanPulse.
 * <p>
 * Cada dependencia externa dispone de su propia ventana deslizante, umbral de fallo,
 * periodo de enfriamiento (cooldown) e identificador {@code dependency} en Micrometer,
 * garantizando que la degradación de un proveedor externo no afecte al resto.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Configuration
public class ResilienceConfig {

    /**
     * Crea el {@link CircuitBreaker} dedicado al microservicio {@code external-data-service}.
     *
     * @param meterRegistry Registro de métricas Micrometer.
     * @param windowSize Tamaño de la ventana deslizante de peticiones.
     * @param failureRateThreshold Umbral de tasa de fallos en {@code (0.0, 1.0]}.
     * @param cooldownMillis Tiempo de enfriamiento en milisegundos antes de pasar a HALF_OPEN.
     * @return {@link CircuitBreaker} aislado para {@code external-data-service}.
     */
    @Bean
    @Qualifier("externalDataCircuitBreaker")
    public CircuitBreaker externalDataCircuitBreaker(
            MeterRegistry meterRegistry,
            @Value("${resilience.circuit-breaker.external-data-service.window-size:10}") int windowSize,
            @Value("${resilience.circuit-breaker.external-data-service.failure-rate-threshold:0.5}") double failureRateThreshold,
            @Value("${resilience.circuit-breaker.external-data-service.cooldown-millis:30000}") long cooldownMillis) {
        return new CircuitBreaker("external-data-service", windowSize, failureRateThreshold, cooldownMillis, meterRegistry);
    }

    /**
     * Crea el {@link CircuitBreaker} dedicado al portal de Datos Abiertos de Málaga ({@code malaga-open-data}).
     *
     * @param meterRegistry Registro de métricas Micrometer.
     * @param windowSize Tamaño de la ventana deslizante de peticiones.
     * @param failureRateThreshold Umbral de tasa de fallos en {@code (0.0, 1.0]}.
     * @param cooldownMillis Tiempo de enfriamiento en milisegundos antes de pasar a HALF_OPEN.
     * @return {@link CircuitBreaker} aislado para {@code malaga-open-data}.
     */
    @Bean
    @Qualifier("malagaOpenDataCircuitBreaker")
    public CircuitBreaker malagaOpenDataCircuitBreaker(
            MeterRegistry meterRegistry,
            @Value("${resilience.circuit-breaker.malaga-open-data.window-size:10}") int windowSize,
            @Value("${resilience.circuit-breaker.malaga-open-data.failure-rate-threshold:0.5}") double failureRateThreshold,
            @Value("${resilience.circuit-breaker.malaga-open-data.cooldown-millis:30000}") long cooldownMillis) {
        return new CircuitBreaker("malaga-open-data", windowSize, failureRateThreshold, cooldownMillis, meterRegistry);
    }

    /**
     * Crea el {@link CircuitBreaker} dedicado al servicio de geocodificación inversa Nominatim ({@code nominatim}).
     *
     * @param meterRegistry Registro de métricas Micrometer.
     * @param windowSize Tamaño de la ventana deslizante de peticiones.
     * @param failureRateThreshold Umbral de tasa de fallos en {@code (0.0, 1.0]}.
     * @param cooldownMillis Tiempo de enfriamiento en milisegundos antes de pasar a HALF_OPEN.
     * @return {@link CircuitBreaker} aislado para {@code nominatim}.
     */
    @Bean
    @Qualifier("nominatimCircuitBreaker")
    public CircuitBreaker nominatimCircuitBreaker(
            MeterRegistry meterRegistry,
            @Value("${resilience.circuit-breaker.nominatim.window-size:10}") int windowSize,
            @Value("${resilience.circuit-breaker.nominatim.failure-rate-threshold:0.5}") double failureRateThreshold,
            @Value("${resilience.circuit-breaker.nominatim.cooldown-millis:30000}") long cooldownMillis) {
        return new CircuitBreaker("nominatim", windowSize, failureRateThreshold, cooldownMillis, meterRegistry);
    }

    /**
     * Crea el {@link CircuitBreaker} dedicado al servicio meteorológico Open-Meteo ({@code open-meteo}).
     *
     * @param meterRegistry Registro de métricas Micrometer.
     * @param windowSize Tamaño de la ventana deslizante de peticiones.
     * @param failureRateThreshold Umbral de tasa de fallos en {@code (0.0, 1.0]}.
     * @param cooldownMillis Tiempo de enfriamiento en milisegundos antes de pasar a HALF_OPEN.
     * @return {@link CircuitBreaker} aislado para {@code open-meteo}.
     */
    @Bean
    @Qualifier("weatherCircuitBreaker")
    public CircuitBreaker weatherCircuitBreaker(
            MeterRegistry meterRegistry,
            @Value("${resilience.circuit-breaker.open-meteo.window-size:10}") int windowSize,
            @Value("${resilience.circuit-breaker.open-meteo.failure-rate-threshold:0.5}") double failureRateThreshold,
            @Value("${resilience.circuit-breaker.open-meteo.cooldown-millis:30000}") long cooldownMillis) {
        return new CircuitBreaker("open-meteo", windowSize, failureRateThreshold, cooldownMillis, meterRegistry);
    }
}
