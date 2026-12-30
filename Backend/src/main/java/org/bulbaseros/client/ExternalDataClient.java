package org.bulbaseros.client;

import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.bulbaseros.dto.external.ExternalContextResponse;
import org.bulbaseros.service.resilience.CircuitBreaker;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Cliente HTTP del microservicio de datos externos (AEMET y EMT).
 *
 * <p>Aplica tiempos de espera cortos (3.000 ms de conexión y lectura), la
 * cabecera interna {@code X-Internal-Api-Key} cuando está configurada y el
 * {@link CircuitBreaker} compartido para proteger al sistema principal frente a
 * fallos en cascada (RF-10, RF-14). Ante timeout, error HTTP o circuito abierto
 * devuelve {@link Optional#empty()} y registra una advertencia.</p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Component
@Slf4j
public class ExternalDataClient {

    /** Timeout de conexión y lectura en milisegundos. */
    public static final int TIMEOUT_MILLIS = 3000;

    /** URL base predeterminada del microservicio. */
    public static final String DEFAULT_SERVICE_URL = "http://localhost:8081";

    /** Ruta del endpoint de contexto externo. */
    private static final String CONTEXT_PATH = "/api/v1/context";

    /** Cabecera de autenticación entre servicios. */
    private static final String INTERNAL_API_KEY_HEADER = "X-Internal-Api-Key";

    private final RestTemplate restTemplate;
    private final CircuitBreaker circuitBreaker;

    @Value("${external-data.service-url:" + DEFAULT_SERVICE_URL + "}")
    private String serviceUrl = DEFAULT_SERVICE_URL;

    @Value("${external-data.internal-api-key:}")
    private String internalApiKey = "";

    /**
     * Constructor principal inyectado por Spring.
     *
     * @param restTemplateBuilder generador de {@link RestTemplate} con timeouts configurados
     * @param circuitBreaker componente de resiliencia compartido
     */
    @Autowired
    public ExternalDataClient(
            RestTemplateBuilder restTemplateBuilder,
            @Qualifier("externalDataCircuitBreaker") CircuitBreaker circuitBreaker,
            @Value("${resilience.timeouts.external-data-service.connect-ms:" + TIMEOUT_MILLIS + "}") int connectTimeoutMillis,
            @Value("${resilience.timeouts.external-data-service.read-ms:" + TIMEOUT_MILLIS + "}") int readTimeoutMillis) {
        this(configureRestTemplate(restTemplateBuilder, connectTimeoutMillis, readTimeoutMillis), circuitBreaker);
    }

    /**
     * Constructor para pruebas con un {@link RestTemplate} ya configurado.
     *
     * @param restTemplate cliente HTTP a utilizar
     * @param circuitBreaker componente de resiliencia compartido
     */
    public ExternalDataClient(RestTemplate restTemplate, CircuitBreaker circuitBreaker) {
        this.restTemplate = restTemplate;
        this.circuitBreaker = circuitBreaker;
    }

    /**
     * Obtiene el contexto externo (meteorología y paradas cercanas) de unas coordenadas.
     *
     * @param latitude      latitud consultada
     * @param longitude     longitud consultada
     * @param radiusMeters  radio de búsqueda de paradas en metros
     * @return contexto recibido o {@link Optional#empty()} si el servicio no está disponible
     */
    public Optional<ExternalContextResponse> fetchContext(double latitude, double longitude, int radiusMeters) {
        if (!circuitBreaker.allowExecution()) {
            log.warn("ExternalDataClient: Circuit breaker ABIERTO. Se omite la consulta de contexto externo.");
            return Optional.empty();
        }

        try {
            URI uri = UriComponentsBuilder.fromUriString(serviceUrl)
                    .path(CONTEXT_PATH)
                    .queryParam("latitude", latitude)
                    .queryParam("longitude", longitude)
                    .queryParam("radiusMeters", radiusMeters)
                    .build()
                    .toUri();

            HttpHeaders headers = new HttpHeaders();
            if (internalApiKey != null && !internalApiKey.isBlank()) {
                headers.set(INTERNAL_API_KEY_HEADER, internalApiKey);
            }

            ResponseEntity<ExternalContextResponse> response = restTemplate.exchange(
                    uri, HttpMethod.GET, new HttpEntity<>(headers), ExternalContextResponse.class);

            ExternalContextResponse body = response.getBody();
            if (body == null) {
                circuitBreaker.recordFailure();
                log.warn("ExternalDataClient: Respuesta vacía del servicio de datos externos en {}.", uri);
                return Optional.empty();
            }

            circuitBreaker.recordSuccess();
            return Optional.of(body);
        } catch (RestClientException ex) {
            circuitBreaker.recordFailure();
            log.warn("ExternalDataClient: Fallo al consultar el servicio de datos externos: {}. Degradación controlada.",
                    ex.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Configura el {@link RestTemplate} con timeouts estrictos de conexión y lectura.
     *
     * @param builder generador de clientes HTTP
     * @return instancia configurada
     */
    private static RestTemplate configureRestTemplate(
            RestTemplateBuilder builder,
            int connectTimeoutMillis,
            int readTimeoutMillis) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMillis);
        factory.setReadTimeout(readTimeoutMillis);

        return builder
                .requestFactory(() -> factory)
                .connectTimeout(Duration.ofMillis(connectTimeoutMillis))
                .readTimeout(Duration.ofMillis(readTimeoutMillis))
                .build();
    }

    /**
     * Establece la URL base del microservicio (usado en pruebas).
     *
     * @param serviceUrl URL base sin barra final
     */
    public void setServiceUrl(String serviceUrl) {
        this.serviceUrl = serviceUrl;
    }

    /**
     * Establece la clave interna enviada al microservicio (usado en pruebas).
     *
     * @param internalApiKey clave de autenticación entre servicios
     */
    public void setInternalApiKey(String internalApiKey) {
        this.internalApiKey = internalApiKey;
    }
}
