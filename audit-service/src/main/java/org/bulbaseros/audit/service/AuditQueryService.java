package org.bulbaseros.audit.service;

import lombok.RequiredArgsConstructor;
import org.bulbaseros.audit.document.AuditEventDocument;
import org.bulbaseros.audit.dto.AuditEventDto;
import org.bulbaseros.audit.dto.AuditSummaryDto;
import org.bulbaseros.audit.mappers.AuditEventMapper;
import org.bulbaseros.audit.repository.AuditEventRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Servicio de consulta de solo lectura sobre la colección MongoDB de auditoría.
 */
@Service
@RequiredArgsConstructor
public class AuditQueryService {

    private static final List<String> KNOWN_EVENT_TYPES = List.of(
            "INCIDENT_CREATED",
            "STATUS_CHANGED",
            "PRIORITY_CHANGED",
            "ASSIGNMENT_CHANGED",
            "INCIDENT_UNIFIED"
    );

    private final AuditEventRepository auditEventRepository;
    private final MongoTemplate mongoTemplate;
    private final AuditEventMapper auditEventMapper;

    /**
     * Lista eventos de auditoría paginados con filtros opcionales.
     *
     * @param incidentPublicId filtro por UUID de incidencia
     * @param actor filtro por correo electrónico o identificador del actor
     * @param eventType filtro por tipo de evento
     * @param from fecha inicial (inclusive)
     * @param to fecha final (inclusive)
     * @param pageable configuración de paginación
     * @return página de {@link AuditEventDto}
     */
    public Page<AuditEventDto> findEvents(String incidentPublicId,
                                          String actor,
                                          String eventType,
                                          Instant from,
                                          Instant to,
                                          Pageable pageable) {
        List<Criteria> criteriaList = new ArrayList<>();

        if (incidentPublicId != null && !incidentPublicId.isBlank()) {
            criteriaList.add(Criteria.where("incidentPublicId").is(incidentPublicId.trim()));
        }
        if (actor != null && !actor.isBlank()) {
            String trimmed = actor.trim();
            try {
                Long actorId = Long.parseLong(trimmed);
                criteriaList.add(Criteria.where("actorId").is(actorId));
            } catch (NumberFormatException ignored) {
                criteriaList.add(Criteria.where("actorEmail").regex(trimmed, "i"));
            }
        }
        if (eventType != null && !eventType.isBlank()) {
            criteriaList.add(Criteria.where("eventType").is(eventType.trim()));
        }
        if (from != null && to != null) {
            criteriaList.add(Criteria.where("occurredAt").gte(from).lte(to));
        } else if (from != null) {
            criteriaList.add(Criteria.where("occurredAt").gte(from));
        } else if (to != null) {
            criteriaList.add(Criteria.where("occurredAt").lte(to));
        }

        Query query = new Query();
        if (!criteriaList.isEmpty()) {
            query.addCriteria(new Criteria().andOperator(criteriaList.toArray(new Criteria[0])));
        }

        long total = mongoTemplate.count(query, AuditEventDocument.class);
        query.with(pageable);
        if (pageable.getSort().isUnsorted()) {
            query.with(Sort.by(Sort.Direction.DESC, "occurredAt"));
        }

        List<AuditEventDto> content = mongoTemplate.find(query, AuditEventDocument.class)
                .stream()
                .map(auditEventMapper::toDto)
                .toList();

        return new PageImpl<>(content, pageable, total);
    }

    /**
     * Devuelve la línea temporal cronológica de eventos de una incidencia.
     *
     * @param incidentPublicId UUID público de la incidencia
     * @return lista ordenada ascendentemente por {@code occurredAt}
     */
    public List<AuditEventDto> getTimeline(String incidentPublicId) {
        return auditEventRepository.findByIncidentPublicIdOrderByOccurredAtAsc(incidentPublicId)
                .stream()
                .map(auditEventMapper::toDto)
                .toList();
    }

    /**
     * Calcula el resumen total de eventos y su desglose por tipo.
     *
     * @return DTO {@link AuditSummaryDto}
     */
    public AuditSummaryDto getSummary() {
        long total = auditEventRepository.count();
        Map<String, Long> byType = new LinkedHashMap<>();
        for (String type : KNOWN_EVENT_TYPES) {
            byType.put(type, auditEventRepository.countByEventType(type));
        }
        return AuditSummaryDto.builder()
                .total(total)
                .byEventType(byType)
                .build();
    }
}
