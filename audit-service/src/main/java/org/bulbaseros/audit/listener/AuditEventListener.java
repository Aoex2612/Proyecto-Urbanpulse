package org.bulbaseros.audit.listener;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bulbaseros.audit.config.RabbitTopologyConfig;
import org.bulbaseros.audit.document.AuditEventDocument;
import org.bulbaseros.audit.dto.AuditEventMessage;
import org.bulbaseros.audit.repository.AuditEventRepository;
import org.slf4j.MDC;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Collections;

/**
 * Consumidor idempotente de eventos de auditoría desde RabbitMQ.
 * Valida campos obligatorios, descarta duplicados ({@link DuplicateKeyException})
 * y rechaza mensajes inválidos hacia la DLQ ({@link AmqpRejectAndDontRequeueException}).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AuditEventListener {

    private final AuditEventRepository auditEventRepository;

    /**
     * Procesa un evento de auditoría entrante de la cola principal.
     *
     * @param message mensaje deserializado desde RabbitMQ
     * @throws AmqpRejectAndDontRequeueException si el mensaje es nulo o carece de campos obligatorios
     */
    @RabbitListener(queues = RabbitTopologyConfig.AUDIT_QUEUE)
    public void onAuditEvent(AuditEventMessage message) {
        if (message == null
                || isBlank(message.getEventId())
                || isBlank(message.getIncidentPublicId())
                || isBlank(message.getEventType())
                || message.getOccurredAt() == null) {
            log.warn("Evento de auditoría inválido rechazado hacia DLQ: {}", message);
            throw new AmqpRejectAndDontRequeueException("Evento de auditoría malformado: faltan campos obligatorios");
        }

        MDC.put("eventId", message.getEventId());
        MDC.put("incidentPublicId", message.getIncidentPublicId());
        try {
            AuditEventDocument document = AuditEventDocument.builder()
                    .eventId(message.getEventId())
                    .incidentPublicId(message.getIncidentPublicId())
                    .eventType(message.getEventType())
                    .actorId(message.getActorId())
                    .actorEmail(message.getActorEmail())
                    .actorRole(message.getActorRole())
                    .occurredAt(message.getOccurredAt())
                    .receivedAt(Instant.now())
                    .details(message.getDetails() != null ? message.getDetails() : Collections.emptyMap())
                    .build();

            auditEventRepository.save(document);
            log.info("Evento de auditoría persistido correctamente: eventType={}", message.getEventType());
        } catch (DuplicateKeyException ex) {
            log.info("Evento duplicado ignorado de forma idempotente");
        } finally {
            MDC.remove("eventId");
            MDC.remove("incidentPublicId");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
