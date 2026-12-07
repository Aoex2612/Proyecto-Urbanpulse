package org.bulbaseros.externaldata.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.bulbaseros.externaldata.document.AemetWeather;
import org.bulbaseros.externaldata.document.EmtArrival;
import org.bulbaseros.externaldata.document.EmtStop;
import org.bulbaseros.externaldata.dto.ContextResponse;
import org.bulbaseros.externaldata.dto.EmtArrivalResponse;
import org.bulbaseros.externaldata.dto.EmtStopResponse;
import org.bulbaseros.externaldata.dto.PageResponse;
import org.bulbaseros.externaldata.mapper.ContextMapper;
import org.bulbaseros.externaldata.repository.AemetWeatherRepository;
import org.bulbaseros.externaldata.repository.EmtArrivalRepository;
import org.bulbaseros.externaldata.repository.EmtStopRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.stereotype.Service;

/**
 * Servicio de contexto geoespacial: meteorología de AEMET y paradas de EMT
 * cercanas a unas coordenadas.
 *
 * <p>AEMET se sirve siempre que exista almacenado, sin caducidad (RF-9). Las
 * paradas se filtran por radio (1 km por defecto o el indicado, RF-5/RF-6), se
 * ordenan por distancia ascendente y solo se incluyen sus llegadas frescas
 * (RF-8). Las coordenadas inválidas o fuera de Málaga devuelven bloques vacíos
 * sin error.</p>
 */
@Service
public class ContextService {

    /** Latitud mínima de la cobertura de Málaga. */
    private static final double MALAGA_MIN_LAT = 36.5;

    /** Latitud máxima de la cobertura de Málaga. */
    private static final double MALAGA_MAX_LAT = 36.9;

    /** Longitud mínima de la cobertura de Málaga. */
    private static final double MALAGA_MIN_LON = -4.7;

    /** Longitud máxima de la cobertura de Málaga. */
    private static final double MALAGA_MAX_LON = -4.2;

    /** Radio terrestre medio en metros para la fórmula de Haversine. */
    private static final double EARTH_RADIUS_METERS = 6_371_000.0;

    /** Tamaño máximo permitido para una página del listado de paradas. */
    private static final int MAX_PAGE_SIZE = 100;

    private final AemetWeatherRepository weatherRepository;
    private final EmtStopRepository stopRepository;
    private final EmtArrivalRepository arrivalRepository;
    private final EmtFreshnessPolicy freshnessPolicy;
    private final ContextMapper mapper;
    private final Clock clock;
    private final String municipalityCode;
    private final int defaultRadiusMeters;

    /**
     * Construye el servicio con sus repositorios y configuración.
     *
     * @param weatherRepository    repositorio de predicciones de AEMET
     * @param stopRepository       repositorio de paradas de EMT
     * @param arrivalRepository    repositorio de llegadas de EMT
     * @param freshnessPolicy      política de frescura de EMT
     * @param mapper               mapper de documentos a DTOs
     * @param clock                reloj en UTC
     * @param municipalityCode     código INE del municipio configurado
     * @param defaultRadiusMeters  radio de búsqueda por defecto en metros
     */
    public ContextService(
            AemetWeatherRepository weatherRepository,
            EmtStopRepository stopRepository,
            EmtArrivalRepository arrivalRepository,
            EmtFreshnessPolicy freshnessPolicy,
            ContextMapper mapper,
            Clock clock,
            @Value("${external-data.aemet.municipio:29067}") String municipalityCode,
            @Value("${external-data.context.default-radius-meters:1000}") int defaultRadiusMeters) {
        this.weatherRepository = weatherRepository;
        this.stopRepository = stopRepository;
        this.arrivalRepository = arrivalRepository;
        this.freshnessPolicy = freshnessPolicy;
        this.mapper = mapper;
        this.clock = clock;
        this.municipalityCode = municipalityCode;
        this.defaultRadiusMeters = defaultRadiusMeters;
    }

    /**
     * Obtiene el contexto externo para unas coordenadas.
     *
     * @param latitude      latitud consultada; puede ser {@code null}
     * @param longitude     longitud consultada; puede ser {@code null}
     * @param radiusMeters  radio de búsqueda en metros; {@code null} o no positivo
     *                      usa el radio por defecto (1 km)
     * @return contexto con la última predicción de AEMET y las paradas de EMT con
     *         llegadas frescas, ordenadas por distancia ascendente
     */
    public ContextResponse getContext(Double latitude, Double longitude, Integer radiusMeters) {
        AemetWeather weather = weatherRepository.findByMunicipalityCode(municipalityCode)
                .orElse(null);
        if (!insideMalaga(latitude, longitude)) {
            return mapper.toContext(weather, List.of());
        }

        int radius = radiusMeters == null || radiusMeters <= 0
                ? defaultRadiusMeters
                : radiusMeters;
        Point point = new Point(longitude, latitude);
        Distance distance = new Distance(radius / 1000.0, Metrics.KILOMETERS);

        List<EmtStopResponse> stops = stopRepository.findByLocationNear(point, distance).stream()
                .filter(stop -> stop.getLocation() != null)
                .map(stop -> toStop(stop, latitude, longitude))
                .filter(stop -> !stop.getArrivals().isEmpty())
                .sorted(Comparator.comparingDouble(EmtStopResponse::getDistanceMeters))
                .toList();
        return mapper.toContext(weather, stops);
    }

    /**
     * Lista de forma paginada las paradas de EMT cercanas a unas coordenadas.
     *
     * <p>Las coordenadas inválidas o fuera de Málaga devuelven una página vacía
     * sin error. El tamaño de página se limita a {@value #MAX_PAGE_SIZE}.</p>
     *
     * @param latitude     latitud consultada; puede ser {@code null}
     * @param longitude    longitud consultada; puede ser {@code null}
     * @param radiusMeters radio de búsqueda en metros; {@code null} o no positivo
     *                     usa el radio por defecto
     * @param page         número de página, comenzando en cero
     * @param size         tamaño de página solicitado
     * @return página de paradas con sus llegadas frescas
     */
    public PageResponse<EmtStopResponse> getStops(
            Double latitude, Double longitude, Integer radiusMeters, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        if (!insideMalaga(latitude, longitude)) {
            return emptyPage(safePage, safeSize);
        }

        int radius = radiusMeters == null || radiusMeters <= 0
                ? defaultRadiusMeters
                : radiusMeters;
        Pageable pageable = PageRequest.of(safePage, safeSize);
        Page<EmtStop> stops = stopRepository.findByLocationNear(
                new Point(longitude, latitude),
                new Distance(radius / 1000.0, Metrics.KILOMETERS),
                pageable);

        List<EmtStopResponse> content = stops.getContent().stream()
                .filter(stop -> stop.getLocation() != null)
                .map(stop -> toStop(stop, latitude, longitude))
                .toList();
        return PageResponse.<EmtStopResponse>builder()
                .content(content)
                .page(stops.getNumber())
                .size(stops.getSize())
                .totalElements(stops.getTotalElements())
                .totalPages(stops.getTotalPages())
                .build();
    }

    /**
     * Obtiene las llegadas frescas de una parada de EMT.
     *
     * @param stopCode código oficial de la parada
     * @return llegadas vigentes ordenadas de la más reciente a la más antigua;
     *         vacío si la parada no existe o no tiene datos frescos
     */
    public List<EmtArrivalResponse> getArrivals(String stopCode) {
        Instant now = clock.instant();
        return arrivalRepository.findByStopCodeOrderByObservedAtDesc(stopCode).stream()
                .filter(arrival -> freshnessPolicy.isFresh(arrival.getObservedAt(), now))
                .map(mapper::toArrival)
                .toList();
    }

    /**
     * Compone una página vacía para coordenadas inválidas o fuera de Málaga.
     */
    private static PageResponse<EmtStopResponse> emptyPage(int page, int size) {
        return PageResponse.<EmtStopResponse>builder()
                .content(List.of())
                .page(page)
                .size(size)
                .totalElements(0)
                .totalPages(0)
                .build();
    }

    /**
     * Convierte una parada con sus llegadas frescas en su DTO.
     */
    private EmtStopResponse toStop(EmtStop stop, double latitude, double longitude) {
        List<EmtArrival> freshArrivals = arrivalRepository
                .findByStopCodeOrderByObservedAtDesc(stop.getStopCode()).stream()
                .filter(arrival -> freshnessPolicy.isFresh(arrival.getObservedAt(), clock.instant()))
                .toList();
        double distanceMeters = haversine(
                latitude, longitude,
                stop.getLocation().getY(), stop.getLocation().getX());
        return mapper.toStop(stop, distanceMeters, freshArrivals);
    }

    /**
     * Calcula la distancia en metros entre dos coordenadas mediante Haversine.
     *
     * @param lat1 latitud del primer punto en grados
     * @param lon1 longitud del primer punto en grados
     * @param lat2 latitud del segundo punto en grados
     * @param lon2 longitud del segundo punto en grados
     * @return distancia en metros
     */
    static double haversine(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * EARTH_RADIUS_METERS * Math.asin(Math.sqrt(a));
    }

    private static boolean insideMalaga(Double latitude, Double longitude) {
        return latitude != null && longitude != null
                && Double.isFinite(latitude) && Double.isFinite(longitude)
                && latitude >= MALAGA_MIN_LAT && latitude <= MALAGA_MAX_LAT
                && longitude >= MALAGA_MIN_LON && longitude <= MALAGA_MAX_LON;
    }
}
