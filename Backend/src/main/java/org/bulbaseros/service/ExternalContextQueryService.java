package org.bulbaseros.service;

import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.bulbaseros.client.ExternalDataClient;
import org.bulbaseros.dto.ReverseGeocodeResponse;
import org.bulbaseros.dto.external.ExternalContextResponse;
import org.bulbaseros.dto.external.IncidentExternalContextResponse;
import org.bulbaseros.dto.v2.IncidentResponseV2;
import org.bulbaseros.mappers.ExternalContextMapper;
import org.springframework.stereotype.Service;

/**
 * Servicio de consulta del contexto externo enriquecido de una incidencia.
 *
 * <p>Reutiliza la carga de la incidencia de {@link IncidentService} (mismas
 * comprobaciones de acceso y existencia que el detalle), consulta el
 * microservicio de datos externos con un radio de 1 km y resuelve el
 * barrio/distrito bajo demanda con {@link MalagaOpenDataService}. Ante fallos
 * de las fuentes externas degrada a bloques vacios o nulos (RF-4 a RF-6, RF-9,
 * RF-10).</p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Service
@Slf4j
public class ExternalContextQueryService {

    /** Radio por defecto de busqueda de paradas de EMT en metros (RF-5). */
    public static final int DEFAULT_RADIUS_METERS = 1000;

    private final IncidentService incidentService;
    private final ExternalDataClient externalDataClient;
    private final MalagaOpenDataService malagaOpenDataService;
    private final ExternalContextMapper externalContextMapper;

    /**
     * Constructor con inyeccion de dependencias.
     *
     * @param incidentService        Servicio de incidencias para reutilizar el acceso y la existencia.
     * @param externalDataClient     Cliente del microservicio de datos externos.
     * @param malagaOpenDataService  Resolucion territorial bajo demanda.
     * @param externalContextMapper  Mapeador de contexto externo.
     */
    public ExternalContextQueryService(IncidentService incidentService,
                                       ExternalDataClient externalDataClient,
                                       MalagaOpenDataService malagaOpenDataService,
                                       ExternalContextMapper externalContextMapper) {
        this.incidentService = incidentService;
        this.externalDataClient = externalDataClient;
        this.malagaOpenDataService = malagaOpenDataService;
        this.externalContextMapper = externalContextMapper;
    }

    /**
     * Obtiene el contexto externo de una incidencia a partir de su UUID publico.
     *
     * @param publicId Identificador publico de la incidencia.
     * @return Contexto externo compuesto; degradado a bloques vacios o nulos ante fallo.
     * @throws org.bulbaseros.exception.IncidentNotFoundException si la incidencia no existe.
     */
    public IncidentExternalContextResponse getExternalContext(UUID publicId) {
        IncidentResponseV2 incident = incidentService.getIncidentByPublicId(publicId);
        Double latitude = incident.getLatitude();
        Double longitude = incident.getLongitude();

        if (latitude == null || longitude == null
                || !malagaOpenDataService.isWithinMalagaBounds(latitude, longitude)) {
            log.info("ExternalContextQueryService: Coordenadas no disponibles o fuera de Malaga para incidencia {}. "
                    + "Se devuelve contexto externo vacio.", publicId);
            return externalContextMapper.toResponse(null, null);
        }

        ExternalContextResponse external = externalDataClient
                .fetchContext(latitude, longitude, DEFAULT_RADIUS_METERS)
                .orElse(null);

        ReverseGeocodeResponse location = malagaOpenDataService.resolveLocation(latitude, longitude);

        return externalContextMapper.toResponse(external, location);
    }
}
