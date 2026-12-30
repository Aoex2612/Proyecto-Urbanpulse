package org.bulbaseros.config;

import com.cloudinary.Cloudinary;
import io.micrometer.core.instrument.MeterRegistry;
import org.bulbaseros.service.resilience.CircuitBreaker;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

/**
 * Configuración de integración con Cloudinary y su mecanismo independiente de resiliencia.
 * <p>
 * Permite arrancar la aplicación con normalidad en entornos de desarrollo, CI o pruebas
 * donde las credenciales de Cloudinary no estén definidas. Cuando falten credenciales,
 * el cliente se crea sin configurar y {@link org.bulbaseros.service.CloudinaryStorageService}
 * responde con un error controlado {@code 503 Service Unavailable} al intentar subir o borrar imágenes.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Configuration
public class CloudinaryConfig {

    @Value("${cloudinary.cloud-name:}")
    private String cloudName;

    @Value("${cloudinary.api-key:}")
    private String apiKey;

    @Value("${cloudinary.api-secret:}")
    private String apiSecret;

    /**
     * Crea el cliente oficial de {@link Cloudinary} a partir de las variables de entorno.
     * Si alguna credencial está vacía, se devuelve una instancia sin credenciales para no
     * impedir el arranque de Spring Boot.
     *
     * @return Instancia de {@link Cloudinary}.
     */
    @Bean
    public Cloudinary cloudinary() {
        Map<String, Object> config = new HashMap<>();
        config.put("secure", true);
        if (hasCredentials()) {
            config.put("cloud_name", cloudName.trim());
            config.put("api_key", apiKey.trim());
            config.put("api_secret", apiSecret.trim());
        }
        return new Cloudinary(config);
    }

    /**
     * Instancia independiente de {@link CircuitBreaker} dedicada exclusivamente a Cloudinary
     * para aislar sus fallos del resto de integraciones externas y exponer sus métricas en Micrometer.
     *
     * @param meterRegistry Registro de métricas Micrometer.
     * @param windowSize Tamaño de la ventana deslizante de peticiones.
     * @param failureRateThreshold Umbral de tasa de fallos en {@code (0.0, 1.0]}.
     * @param cooldownMillis Tiempo de enfriamiento en milisegundos antes de pasar a HALF_OPEN.
     * @return {@link CircuitBreaker} dedicado a Cloudinary.
     */
    @Bean
    @Qualifier("cloudinaryCircuitBreaker")
    public CircuitBreaker cloudinaryCircuitBreaker(
            MeterRegistry meterRegistry,
            @Value("${resilience.circuit-breaker.cloudinary.window-size:10}") int windowSize,
            @Value("${resilience.circuit-breaker.cloudinary.failure-rate-threshold:0.5}") double failureRateThreshold,
            @Value("${resilience.circuit-breaker.cloudinary.cooldown-millis:30000}") long cooldownMillis) {
        return new CircuitBreaker("cloudinary", windowSize, failureRateThreshold, cooldownMillis, meterRegistry);
    }

    /**
     * Indica si las tres credenciales requeridas por Cloudinary están definidas y no están en blanco.
     *
     * @return {@code true} si {@code cloud_name}, {@code api_key} y {@code api_secret} están configurados.
     */
    public boolean hasCredentials() {
        return isPresent(cloudName) && isPresent(apiKey) && isPresent(apiSecret);
    }

    private boolean isPresent(String value) {
        return value != null && !value.isBlank();
    }
}
