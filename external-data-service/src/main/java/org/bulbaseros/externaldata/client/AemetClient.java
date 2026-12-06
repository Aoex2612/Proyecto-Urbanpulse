package org.bulbaseros.externaldata.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import org.bulbaseros.externaldata.document.AemetWeather;
import org.bulbaseros.externaldata.exception.AemetClientException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Cliente de AEMET OpenData para la predicción municipal horaria.
 *
 * <p>Sigue el flujo de dos pasos exigido por AEMET: primero solicita la URL de
 * descarga y después recupera la predicción desde la URL devuelta en el campo
 * {@code datos}. La respuesta se normaliza a un {@link AemetWeather} con la hora
 * más cercana al instante actual.</p>
 */
@Component
public class AemetClient {

    private static final String PREDICTION_PATH =
            "/api/prediccion/especifica/municipio/horaria/{municipio}";

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final String baseUrl;
    private final String municipalityCode;
    private final String apiKey;

    /**
     * Construye el cliente con sus dependencias y configuración.
     *
     * @param restTemplate     cliente HTTP dedicado a AEMET
     * @param objectMapper     lector de JSON
     * @param clock            reloj en UTC para seleccionar la hora vigente
     * @param baseUrl          URL base de la API de AEMET OpenData
     * @param municipalityCode código INE del municipio (Málaga: 29067)
     * @param apiKey           clave de acceso a AEMET
     */
    public AemetClient(
            @Qualifier("aemetRestTemplate") RestTemplate restTemplate,
            ObjectMapper objectMapper,
            Clock clock,
            @Value("${external-data.aemet.base-url:https://opendata.aemet.es/opendata}") String baseUrl,
            @Value("${external-data.aemet.municipio:29067}") String municipalityCode,
            @Value("${external-data.aemet.api-key:}") String apiKey) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.baseUrl = baseUrl;
        this.municipalityCode = municipalityCode;
        this.apiKey = apiKey;
    }

    /**
     * Descarga la predicción horaria del municipio configurado y la normaliza.
     *
     * @return la predicción de la hora más cercana o {@link Optional#empty()} si la
     *         respuesta es válida pero no contiene registros utilizables
     * @throws AemetClientException si falla la comunicación, la respuesta HTTP o el parseo
     */
    public Optional<AemetWeather> fetchCurrentWeather() {
        String dataUrl = requestPredictionUrl();
        String body = download(dataUrl);
        return normalize(body);
    }

    /**
     * Ejecuta el primer paso: obtiene la URL de descarga del campo {@code datos}.
     */
    private String requestPredictionUrl() {
        String url = UriComponentsBuilder.fromUriString(baseUrl)
                .path(PREDICTION_PATH)
                .queryParam("api_key", apiKey)
                .buildAndExpand(municipalityCode)
                .encode()
                .toUriString();
        String body = get(url);
        try {
            JsonNode datos = objectMapper.readTree(body).path("datos");
            if (!datos.isTextual() || datos.asText().isBlank()) {
                throw new AemetClientException("AEMET no devolvio la URL de descarga en 'datos'");
            }
            return datos.asText();
        } catch (JsonProcessingException e) {
            throw new AemetClientException("Respuesta inicial de AEMET no es JSON valido", e);
        }
    }

    /**
     * Ejecuta el segundo paso: descarga el JSON de la predicción.
     */
    private String download(String dataUrl) {
        return get(dataUrl);
    }

    private String get(String url) {
        try {
            String body = restTemplate.getForObject(url, String.class);
            if (body == null || body.isBlank()) {
                throw new AemetClientException("AEMET devolvio una respuesta vacia");
            }
            return body;
        } catch (RestClientException e) {
            throw new AemetClientException("Fallo al llamar a AEMET: " + url, e);
        }
    }

    /**
     * Normaliza la predicción eligiendo la hora más cercana al instante actual y
     * descartando los registros incompletos.
     */
    private Optional<AemetWeather> normalize(String body) {
        JsonNode root;
        try {
            root = objectMapper.readTree(body);
        } catch (JsonProcessingException e) {
            throw new AemetClientException("Prediccion de AEMET no es JSON valido", e);
        }

        if (!root.isArray() || root.isEmpty()) {
            return Optional.empty();
        }

        Instant now = clock.instant();
        Instant bestInstant = null;
        JsonNode bestDay = null;
        String bestPeriod = null;

        for (JsonNode day : root.get(0).path("prediccion").path("dia")) {
            String fecha = day.path("fecha").asText(null);
            if (fecha == null || fecha.length() < 10) {
                continue;
            }
            LocalDate date;
            try {
                date = LocalDate.parse(fecha.substring(0, 10));
            } catch (DateTimeParseException e) {
                continue;
            }
            for (JsonNode temperature : day.path("temperatura")) {
                String periodo = temperature.path("periodo").asText(null);
                Integer hourOfDay = hourOfDay(periodo);
                if (hourOfDay == null) {
                    continue;
                }
                Instant instant = date.atTime(LocalTime.of(hourOfDay, 0)).toInstant(ZoneOffset.UTC);
                Duration distance = Duration.between(now, instant).abs();
                if (bestInstant == null
                        || distance.compareTo(Duration.between(now, bestInstant).abs()) < 0) {
                    bestInstant = instant;
                    bestDay = day;
                    bestPeriod = periodo;
                }
            }
        }

        if (bestDay == null) {
            return Optional.empty();
        }

        Double temperature = valueForPeriod(bestDay.path("temperatura"), bestPeriod);
        Double precipitation = valueForPeriod(bestDay.path("precipitacion"), bestPeriod);
        String skyState = descriptionForPeriod(bestDay.path("estadoCielo"), bestPeriod);
        if (temperature == null || precipitation == null || skyState == null || skyState.isBlank()) {
            return Optional.empty();
        }

        return Optional.of(AemetWeather.builder()
                .municipalityCode(municipalityCode)
                .temperature(temperature)
                .precipitation(precipitation)
                .windSpeed(windForPeriod(bestDay.path("vientoAndRachaMax"), bestPeriod))
                .skyState(skyState)
                .observedAt(bestInstant)
                .build());
    }

    private static Integer hourOfDay(String periodo) {
        if (periodo == null || periodo.isBlank()) {
            return null;
        }
        try {
            int value = Integer.parseInt(periodo.trim());
            return value >= 0 && value <= 23 ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Double valueForPeriod(JsonNode series, String periodo) {
        if (periodo == null) {
            return null;
        }
        for (JsonNode item : series) {
            if (periodo.equals(item.path("periodo").asText())) {
                return number(item.path("value"));
            }
        }
        return null;
    }

    private static String descriptionForPeriod(JsonNode series, String periodo) {
        if (periodo == null) {
            return null;
        }
        for (JsonNode item : series) {
            if (periodo.equals(item.path("periodo").asText())) {
                return item.path("descripcion").asText(null);
            }
        }
        return null;
    }

    private static Double windForPeriod(JsonNode series, String periodo) {
        if (periodo == null) {
            return null;
        }
        for (JsonNode item : series) {
            JsonNode periodos = item.path("periodo");
            JsonNode velocidad = item.path("velocidad");
            if (periodos.isArray()) {
                for (int i = 0; i < periodos.size(); i++) {
                    if (!periodo.equals(periodos.get(i).asText())) {
                        continue;
                    }
                    if (velocidad.isArray() && i < velocidad.size()) {
                        Double value = number(velocidad.get(i));
                        if (value != null) {
                            return value;
                        }
                    }
                }
            } else if (periodo.equals(periodos.asText())) {
                Double value = velocidad.isArray() && !velocidad.isEmpty()
                        ? number(velocidad.get(0))
                        : number(item.path("value"));
                if (value != null) {
                    return value;
                }
            }
        }
        return null;
    }

    private static Double number(JsonNode node) {
        if (node.isNumber()) {
            return node.asDouble();
        }
        if (node.isTextual() && !node.asText().isBlank()) {
            try {
                return Double.parseDouble(node.asText().trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }
}
