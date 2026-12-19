package org.bulbaseros.config;

import com.cloudinary.Cloudinary;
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
     * para aislar sus fallos del resto de integraciones externas.
     *
     * @return {@link CircuitBreaker} dedicado a Cloudinary.
     */
    @Bean
    @Qualifier("cloudinaryCircuitBreaker")
    public CircuitBreaker cloudinaryCircuitBreaker() {
        return new CircuitBreaker();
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
