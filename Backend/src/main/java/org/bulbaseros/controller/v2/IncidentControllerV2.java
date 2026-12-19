package org.bulbaseros.controller.v2;

import jakarta.validation.Valid;
import org.bulbaseros.dto.CreateIncidentRequest;
import org.bulbaseros.dto.MyIncidentDTO;
import org.bulbaseros.dto.PageResponse;
import org.bulbaseros.dto.ReverseGeocodeResponse;
import org.bulbaseros.dto.UnlinkReportRequest;
import org.bulbaseros.dto.CitizenReportDTO;
import org.bulbaseros.dto.UpdateIncidentStatusRequest;
import org.bulbaseros.dto.external.IncidentExternalContextResponse;
import org.bulbaseros.dto.v2.AttachmentResponseV2;
import org.bulbaseros.dto.v2.IncidentAssetResponseV2;
import org.bulbaseros.dto.v2.IncidentMapClustersResponseV2;
import org.bulbaseros.dto.v2.IncidentMapResponseV2;
import org.bulbaseros.dto.v2.IncidentResponseV2;
import org.bulbaseros.dto.v2.IncidentStatusResponseV2;
import org.bulbaseros.dto.v2.StatusChangeResponseV2;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.repository.UserRepository;
import org.bulbaseros.service.AttachmentService;
import org.bulbaseros.service.CitizenReportService;
import org.bulbaseros.service.ExternalContextQueryService;
import org.bulbaseros.service.IncidentService;
import org.bulbaseros.service.MalagaOpenDataService;
import org.bulbaseros.service.UrbanAssetService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Controlador REST para la gestion de incidencias en la API v2 de UrbanPulse.
 * Opera exclusivamente con identificadores publicos universales (UUID v4),
 * protegiendo la identidad y metadatos internos de persistencia.
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
@RestController
@RequestMapping("/api/v2/incidents")
public class IncidentControllerV2 {

    private final IncidentService incidentService;
    private final AttachmentService attachmentService;
    private final UrbanAssetService urbanAssetService;
    private final MalagaOpenDataService malagaOpenDataService;
    private final ExternalContextQueryService externalContextQueryService;
    private final UserRepository userRepository;
    private final CitizenReportService citizenReportService;

    @Autowired
    public IncidentControllerV2(IncidentService incidentService,
                                @Autowired(required = false) AttachmentService attachmentService,
                                @Autowired(required = false) UrbanAssetService urbanAssetService,
                                @Autowired(required = false) MalagaOpenDataService malagaOpenDataService,
                                ExternalContextQueryService externalContextQueryService,
                                @Autowired(required = false) UserRepository userRepository,
                                @Autowired(required = false) CitizenReportService citizenReportService) {
        this.incidentService = incidentService;
        this.attachmentService = attachmentService;
        this.urbanAssetService = urbanAssetService;
        this.malagaOpenDataService = malagaOpenDataService;
        this.externalContextQueryService = externalContextQueryService;
        this.userRepository = userRepository;
        this.citizenReportService = citizenReportService;
    }

    /**
     * Devuelve el listado de incidencias activas, en forma completa o paginada segun los parametros recibidos.
     * <p>
     * Sin {@code page} ni {@code size} se conserva el contrato historico (lista completa y sin limite,
     * ADR-12). Si se envia alguno de los dos, se devuelve un {@link PageResponse} con base 0, tamano
     * entre 1 y 100 y orden estable por fecha de creacion descendente con identificador como desempate.
     * Los valores invalidos se rechazan con HTTP 400 y un {@code ErrorResponse} estructurado.
     * </p>
     *
     * @param page Numero de pagina basado en 0 (opcional).
     * @param size Cantidad de elementos por pagina, entre 1 y 100 (opcional).
     * @return Lista completa o respuesta paginada segun corresponda.
     */
    @GetMapping
    public ResponseEntity<PageResponse<IncidentResponseV2>> getActiveIncidents(
            @RequestParam(name = "page", required = false) Integer page,
            @RequestParam(name = "size", required = false) Integer size) {
        return ResponseEntity.ok(incidentService.getActiveIncidentsV2(page, size));
    }

    @GetMapping("/my-incidents")
    public ResponseEntity<PageResponse<MyIncidentDTO>> getMyIncidents(
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size,
            @RequestParam(name = "status", required = false) String status,
            Authentication authentication
    ) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no autenticado");
        }
        return ResponseEntity.ok(incidentService.getMyIncidentsV2(page, size, status, authentication.getName()));
    }

    /**
     * Recupera el listado paginado de reportes ciudadanos vinculados a una incidencia normalizada.
     *
     * @param id       Identificador publico (UUID) de la incidencia.
     * @param page     Numero de pagina base 0.
     * @param size     Tamano de pagina (1-100).
     * @return Pagina de reportes con autor, descripcion, coordenadas y evidencias.
     */
    @GetMapping("/{id}/reports")
    @PreAuthorize("hasAnyRole('OPERATOR', 'ADMIN')")
    public ResponseEntity<PageResponse<CitizenReportDTO>> getIncidentReports(
            @PathVariable("id") UUID id,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size) {
        if (citizenReportService == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Servicio de reportes no disponible");
        }
        return ResponseEntity.ok(citizenReportService.getReportsByIncident(id, page, size));
    }

    /**
     * Confirma la unificacion de un reporte ciudadano con su incidencia normalizada.
     *
     * @param id             Identificador publico (UUID) de la incidencia.
     * @param reportId       Identificador publico (UUID) del reporte.
     * @param authentication Contexto del operador autenticado.
     * @return Reporte actualizado.
     */
    @PostMapping("/{id}/reports/{reportId}/confirm")
    @PreAuthorize("hasAnyRole('OPERATOR', 'ADMIN')")
    public ResponseEntity<CitizenReportDTO> confirmReport(
            @PathVariable("id") UUID id,
            @PathVariable("reportId") UUID reportId,
            Authentication authentication) {
        if (citizenReportService == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Servicio de reportes no disponible");
        }
        return ResponseEntity.ok(citizenReportService.confirmReport(id, reportId, authentication.getName()));
    }

    /**
     * Desvincula un reporte de su incidencia, creando una nueva o moviendolo a otra activa.
     *
     * @param id             Identificador publico (UUID) de la incidencia actual.
     * @param reportId       Identificador publico (UUID) del reporte.
     * @param request        Incidencia destino opcional.
     * @param authentication Contexto del operador autenticado.
     * @return Reporte desvinculado.
     */
    @PostMapping("/{id}/reports/{reportId}/unlink")
    @PreAuthorize("hasAnyRole('OPERATOR', 'ADMIN')")
    public ResponseEntity<CitizenReportDTO> unlinkReport(
            @PathVariable("id") UUID id,
            @PathVariable("reportId") UUID reportId,
            @RequestBody(required = false) UnlinkReportRequest request,
            Authentication authentication) {
        if (citizenReportService == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Servicio de reportes no disponible");
        }
        UUID target = request != null ? request.getTargetIncidentId() : null;
        return ResponseEntity.ok(citizenReportService.unlinkReport(id, reportId, target, authentication.getName()));
    }

    @GetMapping("/geocode/reverse")
    public ResponseEntity<ReverseGeocodeResponse> reverseGeocode(
            @RequestParam(name = "lat") Double latitude,
            @RequestParam(name = "lon") Double longitude
    ) {
        if (malagaOpenDataService == null) {
            return ResponseEntity.ok(new ReverseGeocodeResponse(null, null, null));
        }
        return ResponseEntity.ok(malagaOpenDataService.resolveLocation(latitude, longitude));
    }

    /**
     * Recupera las incidencias activas en un formato ligero destinado a la representacion cartografica.
     * <p>
     * Excluye los estados finales del ciclo de vida ({@link EstadoIncidencia#CLOSED} y
     * {@link EstadoIncidencia#REJECTED}) y devuelve unicamente los campos imprescindibles para pintar
     * un marcador: identificador publico, coordenadas, estado, prioridad, categoria, fecha de creacion
     * y titulo corto. No incluye datos personales del ciudadano ni colecciones derivadas (activos
     * urbanos, contexto urbano o asignaciones activas), y las incidencias sin coordenadas validas se
     * omiten de la respuesta. La ficha completa sigue disponible mediante la consulta de detalle (RF-1 a RF-5).
     * </p>
     *
     * <p>
     * Con filtros opcionales ({@code text}, {@code category}, {@code start}, {@code end},
     * {@code status}, {@code district}, {@code priority}, {@code departmentId} y
     * {@code unassignedDepartment}) el servidor aplica los mismos criterios y reglas RBAC de
     * {@code /search}, pero siempre serializa el DTO ligero: la ruta filtrada del mapa nunca
     * devuelve descripcion, correo del ciudadano ni colecciones derivadas (RF-2, RNF-3, ADR-14).
     * </p>
     *
     * @param text                 Texto libre sobre titulo o descripcion (opcional).
     * @param category             Categoria tematica de la incidencia (opcional).
     * @param start                Fecha inicial del rango de creacion (opcional).
     * @param end                  Fecha final del rango de creacion (opcional).
     * @param statusStr            Estado de triaje como texto (opcional, ignorado sin acceso interno).
     * @param district             Distrito municipal de la incidencia (opcional).
     * @param priority             Prioridad tecnica de la incidencia (opcional, ignorada sin acceso interno).
     * @param departmentId         Identificador publico UUID del departamento (opcional, ignorado sin acceso interno).
     * @param unassignedDepartment {@code true} para incidencias sin departamento activo (opcional).
     * @param authentication       Contexto de autenticacion del usuario.
     * @return {@link ResponseEntity} con la lista de DTOs {@link IncidentMapResponseV2} de las incidencias activas.
     * @throws ResponseStatusException con HTTP 400 si el estado indicado no es un valor valido.
     */
    @GetMapping("/map")
    public ResponseEntity<PageResponse<IncidentMapResponseV2>> getActiveIncidentsMap(
            @RequestParam(value = "minLat", required = false) Double minLat,
            @RequestParam(value = "maxLat", required = false) Double maxLat,
            @RequestParam(value = "minLng", required = false) Double minLng,
            @RequestParam(value = "maxLng", required = false) Double maxLng,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size,
            @RequestParam(value = "text", required = false) String text,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "start", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime start,
            @RequestParam(value = "end", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime end,
            @RequestParam(value = "status", required = false) String statusStr,
            @RequestParam(value = "district", required = false) String district,
            @RequestParam(value = "priority", required = false) PrioridadIncidencia priority,
            @RequestParam(value = "departmentId", required = false) UUID departmentId,
            @RequestParam(value = "unassignedDepartment", defaultValue = "false") boolean unassignedDepartment,
            Authentication authentication) {
        EstadoIncidencia status = parseStatusParam(statusStr);

        String userEmail = authentication != null ? authentication.getName() : null;
        return ResponseEntity.ok(incidentService.getActiveIncidentsMapV2(
                minLat, maxLat, minLng, maxLng, page, size,
                text, category, start, end, status, district, priority, departmentId, unassignedDepartment, userEmail));
    }

    /**
     * Recupera en una unica peticion acotada las agrupaciones geograficas ({@code CLUSTERS})
     * o los marcadores individuales ligeros ({@code MARKERS}) del mapa v2 dentro del area visible
     * y del nivel de zoom indicados.
     * <p>
     * Mantiene intacto el contrato paginado de {@code GET /api/v2/incidents/map} y aplica los mismos
     * filtros opcionales y reglas RBAC sobre el usuario autenticado. Cuando existen mas de 50 incidencias
     * con {@code zoom < 19}, agrupa en servidor en un maximo de 144 celdas y devuelve las incidencias
     * aisladas ({@code count == 1}) como marcadores individuales; con {@code <= 50} o {@code zoom >= 19}
     * responde en modo {@code MARKERS} (acotado a 100 elementos en zoom maximo). Nunca incluye PII ni
     * colecciones pesadas.
     * </p>
     *
     * @param minLat               Latitud minima del area visible (obligatoria, {@code [-90, 90]}).
     * @param maxLat               Latitud maxima del area visible (obligatoria, {@code [-90, 90]}).
     * @param minLng               Longitud minima del area visible (obligatoria, {@code [-180, 180]}).
     * @param maxLng               Longitud maxima del area visible (obligatoria, {@code [-180, 180]}).
     * @param zoom                 Nivel de zoom del mapa en {@code [0, 22]} (opcional, por defecto {@code 13}).
     * @param text                 Texto libre sobre titulo o descripcion (opcional).
     * @param category             Categoria tematica de la incidencia (opcional).
     * @param start                Fecha inicial del rango de creacion (opcional).
     * @param end                  Fecha final del rango de creacion (opcional).
     * @param statusStr            Estado de triaje como texto (opcional, ignorado sin acceso interno).
     * @param district             Distrito municipal de la incidencia (opcional).
     * @param priority             Prioridad tecnica de la incidencia (opcional, ignorada sin acceso interno).
     * @param departmentId         Identificador publico UUID del departamento (opcional, ignorado sin acceso interno).
     * @param unassignedDepartment {@code true} para incidencias sin departamento activo (opcional).
     * @param authentication       Contexto de autenticacion del usuario.
     * @return {@link ResponseEntity} con {@link IncidentMapClustersResponseV2} agrupado o individual.
     * @throws ResponseStatusException con HTTP 400 si el Bounding Box, el zoom o el estado son invalidos.
     */
    @GetMapping("/map/clusters")
    public ResponseEntity<IncidentMapClustersResponseV2> getMapClusters(
            @RequestParam(value = "minLat", required = false) Double minLat,
            @RequestParam(value = "maxLat", required = false) Double maxLat,
            @RequestParam(value = "minLng", required = false) Double minLng,
            @RequestParam(value = "maxLng", required = false) Double maxLng,
            @RequestParam(value = "zoom", required = false) Integer zoom,
            @RequestParam(value = "text", required = false) String text,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "start", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime start,
            @RequestParam(value = "end", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime end,
            @RequestParam(value = "status", required = false) String statusStr,
            @RequestParam(value = "district", required = false) String district,
            @RequestParam(value = "priority", required = false) PrioridadIncidencia priority,
            @RequestParam(value = "departmentId", required = false) UUID departmentId,
            @RequestParam(value = "unassignedDepartment", defaultValue = "false") boolean unassignedDepartment,
            Authentication authentication) {
        EstadoIncidencia status = parseStatusParam(statusStr);
        String userEmail = authentication != null ? authentication.getName() : null;
        return ResponseEntity.ok(incidentService.getMapClustersV2(
                minLat, maxLat, minLng, maxLng, zoom,
                text, category, start, end, status, district, priority, departmentId, unassignedDepartment, userEmail));
    }

    /**
     * Convierte el parametro de texto {@code status} al enum {@link EstadoIncidencia}.
     *
     * @param statusStr Texto recibido en la peticion (puede ser nulo o en blanco).
     * @return Estado resuelto o {@code null} si no se indico ninguno.
     * @throws ResponseStatusException con HTTP 400 si el valor no corresponde a ningun estado valido.
     */
    private EstadoIncidencia parseStatusParam(String statusStr) {
        if (statusStr == null || statusStr.isBlank()) {
            return null;
        }
        try {
            return EstadoIncidencia.valueOf(statusStr.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Estado de incidencia no valido: " + statusStr);
        }
    }

    /**
     * Indica si la peticion del mapa incluye algun criterio que requiera consulta filtrada.
     *
     * @param text                 Texto libre (opcional).
     * @param category             Categoria (opcional).
     * @param start                Fecha inicial (opcional).
     * @param end                  Fecha final (opcional).
     * @param status               Estado ya resuelto (opcional).
     * @param district             Distrito (opcional).
     * @param priority             Prioridad (opcional).
     * @param departmentId         Identificador publico del departamento (opcional).
     * @param unassignedDepartment {@code true} si se pide solo sin departamento.
     * @return {@code true} si hay al menos un filtro activo.
     */
    private boolean hasMapFilters(String text, String category, OffsetDateTime start, OffsetDateTime end,
                                  EstadoIncidencia status, String district, PrioridadIncidencia priority,
                                  UUID departmentId, boolean unassignedDepartment) {
        return (text != null && !text.isBlank())
                || (category != null && !category.isBlank())
                || start != null
                || end != null
                || status != null
                || (district != null && !district.isBlank())
                || priority != null
                || departmentId != null
                || unassignedDepartment;
    }

    @GetMapping("/{id}")
    public ResponseEntity<IncidentResponseV2> getIncidentById(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(incidentService.getIncidentByPublicId(id));
    }

    /**
     * Devuelve el contexto externo enriquecido de una incidencia: meteorologia de AEMET,
     * paradas de EMT cercanas y barrio/distrito resueltos bajo demanda.
     * <p>
     * Reutiliza las mismas comprobaciones de acceso y existencia que el detalle de la
     * incidencia; ante fallos de las fuentes externas la respuesta degrada a bloques
     * vacios o nulos sin impedir la consulta (RF-4 a RF-6, RF-9, RF-10).
     * </p>
     *
     * @param id Identificador publico (UUID) de la incidencia.
     * @return Contexto externo compuesto de la incidencia.
     */
    @GetMapping("/{id}/external-context")
    public ResponseEntity<IncidentExternalContextResponse> getIncidentExternalContext(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(externalContextQueryService.getExternalContext(id));
    }

    @PostMapping
    public ResponseEntity<IncidentResponseV2> createIncident(
            @Valid @RequestBody CreateIncidentRequest request,
            Authentication authentication
    ) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no autenticado");
        }
        IncidentResponseV2 created = incidentService.createIncidentV2(request, authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('OPERATOR', 'ADMIN')")
    public ResponseEntity<IncidentStatusResponseV2> updateIncidentStatus(
            @PathVariable("id") UUID id,
            @Valid @RequestBody UpdateIncidentStatusRequest request,
            Authentication authentication
    ) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no autenticado");
        }
        return ResponseEntity.ok(incidentService.updateIncidentStatusV2(id, request, authentication.getName()));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<StatusChangeResponseV2>> getIncidentStatusHistory(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(incidentService.getIncidentStatusHistoryV2(id));
    }

    @PostMapping(value = "/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AttachmentResponseV2> uploadAttachment(
            @PathVariable("id") UUID id,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "reportId", required = false) UUID reportId,
            Authentication authentication
    ) {
        if (attachmentService == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Servicio de archivos no disponible");
        }
        String userEmail = authentication != null ? authentication.getName() : null;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(attachmentService.saveAttachmentV2(id, reportId, file, userEmail));
    }

    @GetMapping("/{id}/attachments")
    public ResponseEntity<List<AttachmentResponseV2>> getAttachments(@PathVariable("id") UUID id) {
        if (attachmentService == null) {
            return ResponseEntity.ok(List.of());
        }
        return ResponseEntity.ok(attachmentService.getAttachmentsByIncidentPublicId(id));
    }

    /**
     * Elimina un archivo adjunto de una incidencia en API v2 (autor, operador o administrador).
     *
     * @param id             UUID público de la incidencia.
     * @param attachmentId   UUID público del adjunto.
     * @param authentication Objeto de autenticación de Spring Security.
     * @return {@link ResponseEntity} con código HTTP 204 No Content.
     */
    @DeleteMapping("/{id}/attachments/{attachmentId}")
    public ResponseEntity<Void> deleteAttachment(
            @PathVariable("id") UUID id,
            @PathVariable("attachmentId") UUID attachmentId,
            Authentication authentication
    ) {
        if (attachmentService == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Servicio de archivos no disponible");
        }
        String userEmail = authentication != null ? authentication.getName() : null;
        attachmentService.deleteAttachmentByPublicId(id, attachmentId, userEmail);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{incidentId}/assets/{assetId}/confirm")
    @PreAuthorize("hasAnyRole('OPERATOR', 'ADMIN')")
    public ResponseEntity<IncidentAssetResponseV2> confirmAsset(
            @PathVariable("incidentId") UUID incidentId,
            @PathVariable("assetId") UUID assetId
    ) {
        if (urbanAssetService == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Servicio de activos no disponible");
        }
        return ResponseEntity.ok(urbanAssetService.confirmAssetAssociationV2(incidentId, assetId));
    }

    @DeleteMapping("/{incidentId}/assets/{assetId}")
    @PreAuthorize("hasAnyRole('OPERATOR', 'ADMIN')")
    public ResponseEntity<Void> removeAsset(
            @PathVariable("incidentId") UUID incidentId,
            @PathVariable("assetId") UUID assetId
    ) {
        if (urbanAssetService == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Servicio de activos no disponible");
        }
        urbanAssetService.removeAssetAssociationV2(incidentId, assetId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Busca incidencias aplicando filtros multicriterio: texto libre, categoría, rango de fechas,
     * distrito, estado, prioridad y departamento (HU-19, RF-1, RF-4, RF-8, RF-9, RF-11, RF-12).
     * <p>
     * El departamento se recibe como identificador público (UUID). Los filtros internos
     * ({@code status}, {@code priority}, {@code departmentId} y {@code unassignedDepartment}) son
     * ignorados silenciosamente por el servicio para ciudadanos o usuarios anónimos (RNF-1).
     * Si el UUID de departamento no existe, la respuesta es HTTP 200 con lista vacía (C-4).
     * </p>
     *
     * @param text                 Texto libre en título o descripción (opcional).
     * @param category             Categoría temática de la incidencia (opcional).
     * @param start                Fecha inicial del rango de creación (opcional).
     * @param end                  Fecha final del rango de creación (opcional).
     * @param statusStr            Estado de triaje como texto (opcional, ignorado sin acceso interno).
     * @param district             Distrito municipal de la incidencia (opcional).
     * @param priority             Prioridad técnica de la incidencia (opcional, ignorada sin acceso interno).
     * @param departmentId         Identificador público UUID del departamento (opcional, ignorado sin acceso interno).
     * @param unassignedDepartment {@code true} para incidencias sin departamento activo (opcional, ignorado sin acceso interno).
     * @param page                 Numero de pagina basado en 0 (opcional).
     * @param size                 Cantidad de elementos por pagina, entre 1 y 100 (opcional).
     * @param authentication       Contexto de autenticación del usuario.
     * @return Lista completa o respuesta paginada segun corresponda.
     */
    @GetMapping("/search")
    public ResponseEntity<?> search(
            @RequestParam(value = "text", required = false) String text,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "start", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime start,
            @RequestParam(value = "end", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime end,
            @RequestParam(value = "status", required = false) String statusStr,
            @RequestParam(value = "district", required = false) String district,
            @RequestParam(value = "priority", required = false) PrioridadIncidencia priority,
            @RequestParam(value = "departmentId", required = false) UUID departmentId,
            @RequestParam(value = "unassignedDepartment", defaultValue = "false") boolean unassignedDepartment,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size,
            Authentication authentication
    ) {
        EstadoIncidencia status = null;
        if (statusStr != null && !statusStr.isBlank()) {
            try {
                status = EstadoIncidencia.valueOf(statusStr.toUpperCase());
            } catch (IllegalArgumentException e) {
                return ResponseEntity.badRequest().build();
            }
        }

        String userEmail = authentication != null ? authentication.getName() : null;
        return ResponseEntity.ok(incidentService.searchIncidentsV2(text, category, start, end, status, district,
                priority, departmentId, unassignedDepartment, userEmail, page, size));
    }
}
