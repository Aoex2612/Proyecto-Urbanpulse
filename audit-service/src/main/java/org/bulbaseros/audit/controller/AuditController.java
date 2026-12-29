package org.bulbaseros.audit.controller;

import lombok.RequiredArgsConstructor;
import org.bulbaseros.audit.dto.AuditEventDto;
import org.bulbaseros.audit.dto.AuditSummaryDto;
import org.bulbaseros.audit.service.AuditQueryService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Controlador REST de solo lectura para consultar los eventos de auditoría.
 * No expone endpoints de creación, edición ni borrado.
 */
@RestController
@RequestMapping("/api/v2/audit")
@RequiredArgsConstructor
public class AuditController {

    private final AuditQueryService auditQueryService;

    /**
     * Obtiene una página de eventos de auditoría con filtros opcionales.
     *
     * @param incidentPublicId filtro por UUID de incidencia
     * @param actor filtro por actor (correo o id)
     * @param eventType filtro por tipo de evento
     * @param from fecha inicial (ISO-8601)
     * @param to fecha final (ISO-8601)
     * @param page número de página (base 0)
     * @param size tamaño de página
     * @return página de {@link AuditEventDto}
     */
    @GetMapping("/events")
    public ResponseEntity<Page<AuditEventDto>> getEvents(
            @RequestParam(required = false) String incidentPublicId,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(Math.max(page, 0), safeSize);
        return ResponseEntity.ok(auditQueryService.findEvents(incidentPublicId, actor, eventType, from, to, pageable));
    }

    /**
     * Devuelve el timeline cronológico de una incidencia concreta.
     *
     * @param publicId UUID público de la incidencia
     * @return lista ordenada de eventos
     */
    @GetMapping("/incidents/{publicId}/timeline")
    public ResponseEntity<List<AuditEventDto>> getIncidentTimeline(@PathVariable String publicId) {
        return ResponseEntity.ok(auditQueryService.getTimeline(publicId));
    }

    /**
     * Devuelve el resumen total de eventos y su desglose por tipo.
     *
     * @return DTO resumen
     */
    @GetMapping("/summary")
    public ResponseEntity<AuditSummaryDto> getSummary() {
        return ResponseEntity.ok(auditQueryService.getSummary());
    }
}
