package org.bulbaseros.externaldata.config;

import java.time.Duration;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

/**
 * Configuración del cliente HTTP de EMT.
 *
 * <p>Crea un {@link RestTemplate} dedicado con timeouts configurables y un
 * {@link ExecutorService} de tamaño fijo que acota las descargas concurrentes
 * de tiempos de llegada para no saturar al proveedor.</p>
 */
@Configuration
public class EmtClientConfig {

    /**
     * Cliente HTTP usado exclusivamente para EMT.
     *
     * @param connectTimeoutMs timeout de conexión en milisegundos
     * @param readTimeoutMs    timeout de lectura en milisegundos
     * @return cliente HTTP con los timeouts indicados
     */
    @Bean
    public RestTemplate emtRestTemplate(
            @Value("${external-data.emt.connect-timeout-ms:3000}") long connectTimeoutMs,
            @Value("${external-data.emt.read-timeout-ms:3000}") long readTimeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        return new RestTemplate(factory);
    }

    /**
     * Pool compartido para las descargas concurrentes de llegadas.
     *
     * @param maxConcurrency número máximo de descargas simultáneas
     * @return ejecutor de tamaño fijo que se cierra al apagar el servicio
     */
    @Bean(destroyMethod = "shutdown")
    public ExecutorService emtExecutor(
            @Value("${external-data.emt.max-concurrency:4}") int maxConcurrency) {
        return Executors.newFixedThreadPool(Math.max(1, maxConcurrency));
    }
}
