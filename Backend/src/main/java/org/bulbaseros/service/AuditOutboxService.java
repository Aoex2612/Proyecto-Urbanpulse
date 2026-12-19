package org.bulbaseros.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bulbaseros.dto.AuditEventPayloadDto;
import org.bulbaseros.entity.AuditOutboxEvent;
import org.bulbaseros.entity.AuditOutboxStatus;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.repository.AuditOutboxRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;

/**
 * Servicio encargado de registrar eventos de auditoría en la tabla {@code audit_outbox}
 * dentro de la transacción de negocio, garantizando que solo se serialice la lista blanca
 * de campos seguros.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuditOutboxService {

    /** Tipo de evento: creación de incidencia. */
    public static final String EVENT_INCIDENT_CREATED = "INCIDENT_CREATED";
    /** Tipo de evento: cambio de estado de incidencia. */
    public static final String EVENT_STATUS_CHANGED = "STATUS_CHANGED";
    /** Tipo de evento: cambio de prioridad de incidencia. */
    public static final String EVENT_PRIORITY_CHANGED = "PRIORITY_CHANGED";
    /** Tipo de evento: asignación o reasignación de incidencia. */
    public static final String EVENT_ASSIGNMENT_CHANGED = "ASSIGNMENT_CHANGED";
    /** Tipo de evento: unificación de reportes ciudadanos en una incidencia. */
    public static final String EVENT_INCIDENT_UNIFIED = "INCIDENT_UNIFIED";

    private final AuditOutboxRepository auditOutboxRepository;
    private final ObjectMapper objectMapper;

    /**
     * Registra un evento de auditoría en estado {@link AuditOutboxStatus#PENDING}.
     *
     * @param incidentPublicId UUID público de la incidencia afectada
     * @param eventType tipo de evento auditable
     * @param actor usuario actor que ejecutó la acción (solo se extraen id, email y rol)
     * @param details mapa con detalles específicos seguros del evento
     * @return evento outbox persistido
     */
    @Transactional
    public AuditOutboxEvent recordEvent(UUID incidentPublicId, String eventType, Usuario actor, Map<String, Object> details) {
        UUID eventId = UUID.randomUUID();
        Instant now = Instant.now();

        AuditEventPayloadDto payload = AuditEventPayloadDto.builder()
                .eventId(eventId)
                .incidentPublicId(incidentPublicId)
                .eventType(eventType)
                .actorId(actor != null ? actor.getId() : null)
                .actorEmail(actor != null ? actor.getEmail() : null)
                .actorRole(actor != null && actor.getRole() != null ? actor.getRole().name() : null)
                .occurredAt(now)
                .details(details != null ? details : Collections.emptyMap())
                .build();

        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("No se pudo serializar el evento de auditoría " + eventType, ex);
        }

        AuditOutboxEvent outboxEvent = AuditOutboxEvent.builder()
                .eventId(eventId)
                .incidentPublicId(incidentPublicId)
                .eventType(eventType)
                .payloadJson(payloadJson)
                .status(AuditOutboxStatus.PENDING)
                .createdAt(now)
                .build();

        AuditOutboxEvent saved = auditOutboxRepository.save(outboxEvent);
        log.debug("Evento outbox registrado: eventId={}, incidentPublicId={}, eventType={}",
                eventId, incidentPublicId, eventType);
        return saved;
    }
}
