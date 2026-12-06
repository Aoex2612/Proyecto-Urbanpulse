package org.bulbaseros.externaldata.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.bulbaseros.externaldata.document.EmtArrival;
import org.bulbaseros.externaldata.document.EmtStop;
import org.bulbaseros.externaldata.exception.EmtClientException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Cliente de EMT Málaga para el catálogo de paradas y los tiempos de llegada.
 *
 * <p>El catálogo se descarga como GeoJSON desde Datos Abiertos de Málaga y se
 * normaliza a {@link EmtStop}. Los tiempos de llegada se solicitan a una URL
 * plantilla configurable que recibe el código de parada; como el contrato real
 * de llegadas de EMT no está documentado públicamente, el parseo acepta varias
 * formas habituales de JSON y devuelve una lista vacía si no reconoce ninguna.
 * La plantilla debe validarse con el contrato real antes de usarla en
 * producción.</p>
 */
@Slf4j
@Component
public class EmtClient {

    /** Latitud mínima de la cobertura de Málaga. */
    private static final double MALAGA_MIN_LAT = 36.5;

    /** Latitud máxima de la cobertura de Málaga. */
    private static final double MALAGA_MAX_LAT = 36.9;

    /** Longitud mínima de la cobertura de Málaga. */
    private static final double MALAGA_MIN_LON = -4.7;

    /** Longitud máxima de la cobertura de Málaga. */
    private static final double MALAGA_MAX_LON = -4.2;

    private static final Pattern MINUTES = Pattern.compile("(\\d+)");

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final Executor executor;
    private final String catalogUrl;
    private final String arrivalsUrl;

    /**
     * Construye el cliente con sus dependencias y configuración.
     *
     * @param restTemplate cliente HTTP dedicado a EMT
     * @param objectMapper lector de JSON
     * @param clock        reloj en UTC para las marcas temporales
     * @param executor     ejecutor acotado para las descargas concurrentes
     * @param catalogUrl   URL del catálogo de paradas en GeoJSON
     * @param arrivalsUrl  URL plantilla de llegadas; debe contener {@code {stopCode}}
     */
    public EmtClient(
            @Qualifier("emtRestTemplate") RestTemplate restTemplate,
            ObjectMapper objectMapper,
            Clock clock,
            @Qualifier("emtExecutor") Executor executor,
            @Value("${external-data.emt.catalog-url}") String catalogUrl,
            @Value("${external-data.emt.arrivals-url}") String arrivalsUrl) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.executor = executor;
        this.catalogUrl = catalogUrl;
        this.arrivalsUrl = arrivalsUrl;
    }

    /**
     * Descarga el catálogo de paradas y lo normaliza.
     *
     * @return paradas válidas deduplicadas por código; vacío si el formato no es
     *         reconocible o no queda ningún registro válido
     * @throws EmtClientException si falla la comunicación, la respuesta HTTP o el
     *         JSON no es válido
     */
    public List<EmtStop> fetchStops() {
        String body = get(catalogUrl);
        JsonNode root = readTree(body);
        Map<String, EmtStop> stopsByCode = new LinkedHashMap<>();
        JsonNode features = root.path("features");
        if (features.isArray()) {
            for (JsonNode feature : features) {
                EmtStop stop = toStop(feature);
                if (stop != null) {
                    stopsByCode.merge(stop.getStopCode(), stop, EmtClient::mergeLines);
                }
            }
        } else if (root.isArray()) {
            addLineStops(stopsByCode, root);
        } else {
            log.warn("Catalogo de EMT con formato inesperado: se ignora");
            return List.of();
        }
        return new ArrayList<>(stopsByCode.values());
    }

    /**
     * Descarga y normaliza los tiempos de llegada de una parada.
     *
     * @param stopCode código de la parada
     * @return llegadas válidas; lista vacía si el formato no se reconoce
     * @throws EmtClientException si falla la comunicación, la respuesta HTTP o el
     *         JSON no es válido
     */
    public List<EmtArrival> fetchArrivals(String stopCode) {
        if (stopCode == null || stopCode.isBlank()) {
            return List.of();
        }
        String url = UriComponentsBuilder.fromUriString(arrivalsUrl)
                .buildAndExpand(Map.of("stopCode", stopCode))
                .encode()
                .toUriString();
        String body = get(url);
        return normalizeArrivals(readTree(body), stopCode);
    }

    /**
     * Descarga las llegadas de varias paradas con concurrencia acotada por el
     * ejecutor configurado.
     *
     * @param stopCodes códigos de parada; se ignoran los duplicados
     * @return llegadas de todas las paradas que respondieron correctamente
     * @throws EmtClientException si falla alguna descarga
     */
    public List<EmtArrival> fetchArrivals(Collection<String> stopCodes) {
        if (stopCodes == null || stopCodes.isEmpty()) {
            return List.of();
        }
        List<CompletableFuture<List<EmtArrival>>> futures = stopCodes.stream()
                .distinct()
                .map(code -> CompletableFuture.supplyAsync(() -> fetchArrivals(code), executor))
                .toList();
        return futures.stream()
                .flatMap(future -> future.join().stream())
                .toList();
    }

    /**
     * Descarga las llegadas de varias paradas de forma independiente.
     *
     * <p>A diferencia de {@link #fetchArrivals(Collection)}, el fallo de una
     * parada no aborta las demás: las paradas erróneas se omiten del resultado
     * para que la ingesta conserve sus llegadas anteriores (RF-3).</p>
     *
     * @param stopCodes códigos de parada; se ignoran los duplicados
     * @return llegadas indexadas por código de parada solo para las descargas correctas
     */
    public Map<String, List<EmtArrival>> fetchArrivalsByStop(Collection<String> stopCodes) {
        if (stopCodes == null || stopCodes.isEmpty()) {
            return Map.of();
        }
        Map<String, CompletableFuture<List<EmtArrival>>> futures = new LinkedHashMap<>();
        stopCodes.stream().distinct().forEach(code ->
                futures.put(code, CompletableFuture.supplyAsync(() -> fetchArrivals(code), executor)));

        Map<String, List<EmtArrival>> result = new LinkedHashMap<>();
        futures.forEach((code, future) -> {
            try {
                result.put(code, future.join());
            } catch (CompletionException | CancellationException e) {
                Throwable cause = e.getCause() != null ? e.getCause() : e;
                log.warn("Fallo al descargar llegadas de la parada {}: se conservan las anteriores",
                        code, cause);
            }
        });
        return result;
    }

    /**
     * Convierte una feature GeoJSON en una parada, descartando los registros
     * incompletos o con coordenadas fuera de Málaga.
     */
    private EmtStop toStop(JsonNode feature) {
        JsonNode properties = feature.path("properties");
        String stopCode = text(properties, "codParada", "codigo", "stopCode", "id");
        String name = text(properties, "nombreParada", "nombre", "name");
        Double latitude = number(properties, "lat", "latitude", "y");
        Double longitude = number(properties, "lon", "lng", "longitude", "x");
        if (latitude == null || longitude == null) {
            JsonNode coordinates = feature.path("geometry").path("coordinates");
            if (coordinates.isArray() && coordinates.size() >= 2) {
                longitude = number(coordinates.get(0));
                latitude = number(coordinates.get(1));
            }
        }
        if (stopCode == null || name == null || !insideMalaga(latitude, longitude)) {
            return null;
        }
        return EmtStop.builder()
                .stopCode(stopCode)
                .name(name)
                .location(new GeoJsonPoint(longitude, latitude))
                .lines(lines(properties))
                .fetchedAt(clock.instant())
                .build();
    }

    /**
     * Añade las paradas del catálogo real de EMT, que llega como array de líneas
     * con un objeto {@code paradas} anidado, deduplicando por código y acumulando
     * las líneas que pasan por cada parada.
     */
    private void addLineStops(Map<String, EmtStop> target, JsonNode lines) {
        for (JsonNode line : lines) {
            String lineCode = text(line, "codLineaStr", "codLinea", "nombreLinea");
            JsonNode paradas = line.path("paradas");
            if (lineCode == null || !paradas.isArray()) {
                continue;
            }
            for (JsonNode entry : paradas) {
                JsonNode parada = entry.path("parada");
                String stopCode = text(parada, "codParada");
                String name = text(parada, "nombreParada");
                Double latitude = number(parada, "latitud", "lat", "latitude");
                Double longitude = number(parada, "longitud", "lon", "longitude");
                if (stopCode == null || name == null || !insideMalaga(latitude, longitude)) {
                    continue;
                }
                EmtStop stop = EmtStop.builder()
                        .stopCode(stopCode)
                        .name(name)
                        .location(new GeoJsonPoint(longitude, latitude))
                        .lines(List.of(lineCode))
                        .fetchedAt(clock.instant())
                        .build();
                target.merge(stop.getStopCode(), stop, EmtClient::mergeLines);
            }
        }
    }

    private static EmtStop mergeLines(EmtStop first, EmtStop second) {        Set<String> lines = new LinkedHashSet<>(first.getLines());
        lines.addAll(second.getLines());
        return EmtStop.builder()
                .id(first.getId())
                .stopCode(first.getStopCode())
                .name(first.getName())
                .location(first.getLocation())
                .lines(new ArrayList<>(lines))
                .fetchedAt(first.getFetchedAt())
                .build();
    }

    /**
     * Extrae las llegadas de las formas JSON habituales.
     */
    private List<EmtArrival> normalizeArrivals(JsonNode root, String stopCode) {
        JsonNode arrivals = findArray(root);
        if (arrivals == null) {
            log.warn("Respuesta de llegadas de EMT con formato inesperado: se ignora");
            return List.of();
        }
        java.time.Instant now = clock.instant();
        List<EmtArrival> result = new ArrayList<>();
        for (JsonNode item : arrivals) {
            String line = text(item, "linea", "codLinea", "line");
            String destination = text(item, "destino", "destination");
            Integer minutes = minutes(item);
            if (line == null || minutes == null) {
                continue;
            }
            result.add(EmtArrival.builder()
                    .stopCode(stopCode)
                    .line(line)
                    .destination(destination)
                    .minutes(minutes)
                    .observedAt(now)
                    .build());
        }
        return result;
    }

    /**
     * Localiza el array de llegadas: la raíz o el primer array de un envoltorio
     * habitual ({@code arrivals}, {@code llegadas}, {@code data}, ...).
     */
    private static JsonNode findArray(JsonNode root) {
        if (root.isArray()) {
            return root;
        }
        if (!root.isObject()) {
            return null;
        }
        String[] wrappers = {"arrivals", "llegadas", "estimaciones", "data", "datos", "items", "results"};
        for (String wrapper : wrappers) {
            JsonNode value = root.path(wrapper);
            if (value.isArray()) {
                return value;
            }
        }
        for (JsonNode value : root) {
            if (value.isArray()) {
                return value;
            }
        }
        return null;
    }

    private static Integer minutes(JsonNode item) {
        for (String field : new String[] {"minutos", "tiempo", "espera", "minutes"}) {
            JsonNode value = item.path(field);
            if (value.isNumber()) {
                return value.asInt();
            }
            if (value.isTextual()) {
                Matcher matcher = MINUTES.matcher(value.asText());
                if (matcher.find()) {
                    return Integer.parseInt(matcher.group(1));
                }
            }
        }
        return null;
    }

    private static List<String> lines(JsonNode properties) {
        Set<String> lines = new LinkedHashSet<>();
        addLines(lines, properties.path("lineas"));
        addLines(lines, properties.path("nombreLinea"));
        addLines(lines, properties.path("codLinea"));
        return new ArrayList<>(lines);
    }

    private static void addLines(Set<String> target, JsonNode node) {
        if (node.isArray()) {
            for (JsonNode value : node) {
                addLine(target, value);
            }
        } else {
            addLine(target, node);
        }
    }

    private static void addLine(Set<String> target, JsonNode node) {
        if (node.isNumber()) {
            target.add(node.asText());
            return;
        }
        if (!node.isTextual()) {
            return;
        }
        for (String part : node.asText().split("[,;]")) {
            if (!part.isBlank()) {
                target.add(part.trim());
            }
        }
    }

    private static boolean insideMalaga(Double latitude, Double longitude) {
        return latitude != null && longitude != null
                && latitude >= MALAGA_MIN_LAT && latitude <= MALAGA_MAX_LAT
                && longitude >= MALAGA_MIN_LON && longitude <= MALAGA_MAX_LON;
    }

    private static String text(JsonNode node, String... fields) {
        for (String field : fields) {
            JsonNode value = node.path(field);
            if (value.isTextual() && !value.asText().isBlank()) {
                return value.asText().trim();
            }
            if (value.isNumber()) {
                return value.asText();
            }
        }
        return null;
    }

    private static Double number(JsonNode node, String... fields) {
        for (String field : fields) {
            Double value = number(node.path(field));
            if (value != null) {
                return value;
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

    private String get(String url) {
        try {
            String body = restTemplate.getForObject(url, String.class);
            if (body == null || body.isBlank()) {
                throw new EmtClientException("EMT devolvio una respuesta vacia");
            }
            return body;
        } catch (RestClientException e) {
            throw new EmtClientException("Fallo al llamar a EMT: " + url, e);
        }
    }

    private JsonNode readTree(String body) {
        try {
            return objectMapper.readTree(body);
        } catch (JsonProcessingException e) {
            throw new EmtClientException("Respuesta de EMT no es JSON valido", e);
        }
    }
}
