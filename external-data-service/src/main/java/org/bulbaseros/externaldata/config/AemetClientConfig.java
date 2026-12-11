package org.bulbaseros.externaldata.config;

import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

/**
 * Configuración del cliente HTTP de AEMET.
 *
 * <p>Crea un {@link RestTemplate} dedicado con timeouts de conexión y lectura
 * configurables, además de un {@link Clock} en UTC que la normalización usa para
 * elegir la hora de la predicción más cercana al instante actual.</p>
 */
@Configuration
public class AemetClientConfig {

    /**
     * Reloj del sistema en UTC, sustituible en pruebas.
     *
     * @return reloj en UTC
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    /**
     * Cliente HTTP usado exclusivamente para AEMET.
     *
     * @param connectTimeoutMs timeout de conexión en milisegundos
     * @param readTimeoutMs    timeout de lectura en milisegundos
     * @return cliente HTTP con los timeouts indicados
     */
    @Bean
    public RestTemplate aemetRestTemplate(
            @Value("${external-data.aemet.connect-timeout-ms:3000}") long connectTimeoutMs,
            @Value("${external-data.aemet.read-timeout-ms:3000}") long readTimeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        return new RestTemplate(factory);
    }
}
