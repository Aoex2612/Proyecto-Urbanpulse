package org.bulbaseros.controller.v2;

import lombok.RequiredArgsConstructor;
import org.bulbaseros.dto.PageResponse;
import org.bulbaseros.dto.v2.IncidentMapClustersResponseV2;
import org.bulbaseros.dto.v2.IncidentResponseV2;
import org.bulbaseros.dto.v2.OperationalDashboardKpisResponseV2;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.service.OperationalDashboardService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Controlador REST v2 dedicado al Dashboard Operativo unificado para operadores,
 * técnicos de mantenimiento y administradores.
 * <p>
 * Expone cuatro endpoints cohesionados bajo {@code /api/v2/dashboard/operational}
 * protegidos mediante RBAC en doble capa ({@code SecurityConfig} y {@code @PreAuthorize})
 * exclusivamente para los roles {@code OPERATOR}, {@code TECHNICIAN} y {@code ADMIN}.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
@RestController
@RequestMapping("/api/v2/dashboard/operational")
@PreAuthorize("hasAnyRole('OPERATOR', 'TECHNICIAN', 'ADMIN')")
@RequiredArgsConstructor
public class OperationalDashboardControllerV2 {

    private final OperationalDashboardService operationalDashboardService;

    /**
     * Obtiene los seis indicadores clave de rendimiento (KPIs) del Dashboard Operativo
     * aplicando los filtros multicriterio y el aislamiento obligatorio del rol del usuario.
     *
     * @param text                 Texto libre de búsqueda sobre título o descripción (opcional).
     * @param category             Categoría temática de la incidencia (opcional).
     * @param start                Fecha y hora de inicio del rango de creación (opcional, ISO-8601).
     * @param end                  Fecha y hora de fin del rango de creación (opcional, ISO-8601).
     * @param statusStr            Estado de la incidencia como texto (opcional).
     * @param district             Distrito municipal de la incidencia (opcional).
     * @param priority             Prioridad técnica de la incidencia (opcional).
     * @param departmentId         Identificador público UUID del departamento (opcional, ignorado para {@code TECHNICIAN}).
     * @param unassignedDepartment {@code true} para filtrar incidencias sin departamento activo (ignorado para {@code TECHNICIAN}).
     * @param authentication       Contexto de autenticación del usuario solicitante.
     * @return {@link ResponseEntity} con {@link OperationalDashboardKpisResponseV2}.
     * @throws ResponseStatusException con HTTP 400 si el parámetro {@code status} o el rango de fechas son inválidos.
     */
    @GetMapping("/kpis")
    public ResponseEntity<OperationalDashboardKpisResponseV2> getOperationalKpis(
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
        return ResponseEntity.ok(operationalDashboardService.getOperationalKpis(
                text, category, start, end, status, district, priority, departmentId, unassignedDepartment, userEmail));
    }

    /**
     * Recupera las agrupaciones geográficas ({@code CLUSTERS}) o marcadores individuales ligeros
     * ({@code MARKERS}) del mapa operativo dentro del área visible y nivel de zoom indicados.
     *
     * @param minLat               Latitud mínima del área visible (obligatoria, {@code [-90, 90]}).
     * @param maxLat               Latitud máxima del área visible (obligatoria, {@code [-90, 90]}).
     * @param minLng               Longitud mínima del área visible (obligatoria, {@code [-180, 180]}).
     * @param maxLng               Longitud máxima del área visible (obligatoria, {@code [-180, 180]}).
     * @param zoom                 Nivel de zoom del mapa en {@code [0, 22]} (opcional, por defecto {@code 13}).
     * @param text                 Texto libre de búsqueda sobre título o descripción (opcional).
     * @param category             Categoría temática de la incidencia (opcional).
     * @param start                Fecha y hora de inicio del rango de creación (opcional, ISO-8601).
     * @param end                  Fecha y hora de fin del rango de creación (opcional, ISO-8601).
     * @param statusStr            Estado de la incidencia como texto (opcional).
     * @param district             Distrito municipal de la incidencia (opcional).
     * @param priority             Prioridad técnica de la incidencia (opcional).
     * @param departmentId         Identificador público UUID del departamento (opcional, ignorado para {@code TECHNICIAN}).
     * @param unassignedDepartment {@code true} para filtrar incidencias sin departamento activo (ignorado para {@code TECHNICIAN}).
     * @param authentication       Contexto de autenticación del usuario solicitante.
     * @return {@link ResponseEntity} con {@link IncidentMapClustersResponseV2}.
     * @throws ResponseStatusException con HTTP 400 si el Bounding Box, el zoom, el estado o las fechas son inválidos.
     */
    @GetMapping("/map/clusters")
    public ResponseEntity<IncidentMapClustersResponseV2> getOperationalMapClusters(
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
        return ResponseEntity.ok(operationalDashboardService.getOperationalMapClusters(
                minLat, maxLat, minLng, maxLng, zoom,
                text, category, start, end, status, district, priority, departmentId, unassignedDepartment, userEmail));
    }

    /**
     * Recupera una página de incidencias operativas ordenadas por fecha de creación descendente,
     * aplicando los filtros multicriterio y el aislamiento obligatorio del rol del usuario.
     *
     * @param page                 Número de página basado en 0 (opcional, por defecto {@code 0}).
     * @param size                 Tamaño de página entre {@code 1} y {@code 100} (opcional, por defecto {@code 10}).
     * @param text                 Texto libre de búsqueda sobre título o descripción (opcional).
     * @param category             Categoría temática de la incidencia (opcional).
     * @param start                Fecha y hora de inicio del rango de creación (opcional, ISO-8601).
     * @param end                  Fecha y hora de fin del rango de creación (opcional, ISO-8601).
     * @param statusStr            Estado de la incidencia como texto (opcional).
     * @param district             Distrito municipal de la incidencia (opcional).
     * @param priority             Prioridad técnica de la incidencia (opcional).
     * @param departmentId         Identificador público UUID del departamento (opcional, ignorado para {@code TECHNICIAN}).
     * @param unassignedDepartment {@code true} para filtrar incidencias sin departamento activo (ignorado para {@code TECHNICIAN}).
     * @param authentication       Contexto de autenticación del usuario solicitante.
     * @return {@link ResponseEntity} con {@link PageResponse} de {@link IncidentResponseV2}.
     * @throws ResponseStatusException con HTTP 400 si la paginación, el estado o las fechas son inválidos.
     */
    @GetMapping("/incidents")
    public ResponseEntity<PageResponse<IncidentResponseV2>> getOperationalIncidents(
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
        return ResponseEntity.ok(operationalDashboardService.getOperationalIncidentsPage(
                text, category, start, end, status, district, priority,
                departmentId, unassignedDepartment, userEmail, page, size));
    }

    /**
     * Recupera el detalle completo de una incidencia operativa en modo solo lectura.
     * <p>
     * Para usuarios con rol {@code TECHNICIAN}, el servicio verifica que exista una asignación
     * activa sobre la incidencia solicitada y rechaza con HTTP 403 en caso contrario.
     * </p>
     *
     * @param id             Identificador público UUID de la incidencia.
     * @param authentication Contexto de autenticación del usuario solicitante.
     * @return {@link ResponseEntity} con el DTO {@link IncidentResponseV2}.
     * @throws ResponseStatusException con HTTP 404 si no existe o HTTP 403 si es ajena al técnico.
     */
    @GetMapping("/incidents/{id}")
    public ResponseEntity<IncidentResponseV2> getOperationalIncidentById(
            @PathVariable("id") UUID id,
            Authentication authentication) {
        String userEmail = authentication != null ? authentication.getName() : null;
        return ResponseEntity.ok(operationalDashboardService.getOperationalIncidentDetail(id, userEmail));
    }

    /**
     * Convierte el parámetro textual {@code status} al enumerado {@link EstadoIncidencia}.
     *
     * @param statusStr Texto recibido en la petición (puede ser nulo o en blanco).
     * @return Valor de {@link EstadoIncidencia} o {@code null} si no se indicó ninguno.
     * @throws ResponseStatusException con HTTP 400 si el texto no corresponde a un estado válido.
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
}
