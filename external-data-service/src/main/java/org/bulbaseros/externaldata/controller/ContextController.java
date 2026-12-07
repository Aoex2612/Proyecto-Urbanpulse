package org.bulbaseros.externaldata.controller;

import java.util.List;
import org.bulbaseros.externaldata.dto.ContextResponse;
import org.bulbaseros.externaldata.dto.EmtArrivalResponse;
import org.bulbaseros.externaldata.dto.EmtStopResponse;
import org.bulbaseros.externaldata.dto.PageResponse;
import org.bulbaseros.externaldata.service.ContextService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API REST del contexto externo: meteorología de AEMET y paradas de EMT.
 *
 * <p>Las coordenadas inválidas o fuera de Málaga devuelven {@code 200} con los
 * bloques vacíos; los parámetros sintácticamente inválidos se rechazan con
 * {@code 400} por la conversión de tipos de Spring.</p>
 */
@RestController
@RequestMapping("/api/v1")
public class ContextController {

    private final ContextService contextService;

    /**
     * Construye el controlador con el servicio de contexto.
     *
     * @param contextService servicio de consulta del contexto externo
     */
    public ContextController(ContextService contextService) {
        this.contextService = contextService;
    }

    /**
     * Obtiene el contexto externo de unas coordenadas.
     *
     * @param latitude     latitud consultada; puede omitirse
     * @param longitude    longitud consultada; puede omitirse
     * @param radiusMeters radio de búsqueda en metros; por defecto 1 km
     * @return contexto con meteorología y paradas cercanas
     */
    @GetMapping("/context")
    public ContextResponse getContext(
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude,
            @RequestParam(required = false) Integer radiusMeters) {
        return contextService.getContext(latitude, longitude, radiusMeters);
    }

    /**
     * Lista de forma paginada las paradas de EMT cercanas a unas coordenadas.
     *
     * @param latitude     latitud consultada; puede omitirse
     * @param longitude    longitud consultada; puede omitirse
     * @param radiusMeters radio de búsqueda en metros; por defecto 1 km
     * @param page         número de página, comenzando en cero
     * @param size         tamaño de página (máximo 100)
     * @return página de paradas cercanas
     */
    @GetMapping("/emt/stops")
    public PageResponse<EmtStopResponse> getStops(
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude,
            @RequestParam(required = false) Integer radiusMeters,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return contextService.getStops(latitude, longitude, radiusMeters, page, size);
    }

    /**
     * Obtiene las llegadas vigentes de una parada de EMT.
     *
     * @param stopCode código oficial de la parada
     * @return llegadas frescas de la parada; vacío si no existen
     */
    @GetMapping("/emt/stops/{stopCode}/arrivals")
    public List<EmtArrivalResponse> getArrivals(@PathVariable String stopCode) {
        return contextService.getArrivals(stopCode);
    }
}
