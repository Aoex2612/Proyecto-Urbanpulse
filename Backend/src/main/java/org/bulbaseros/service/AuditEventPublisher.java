package org.bulbaseros.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bulbaseros.config.RabbitConfig;
import org.bulbaseros.dto.AuditEventPayloadDto;
import org.bulbaseros.entity.AuditOutboxEvent;
import org.bulbaseros.entity.AuditOutboxStatus;
import org.bulbaseros.repository.AuditOutboxRepository;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/**
 * Publicador programado que envía los eventos {@code PENDING} de {@code audit_outbox}
 * hacia RabbitMQ ({@link RabbitConfig#AUDIT_EXCHANGE}) y los marca como {@code SENT}.
 * Si RabbitMQ no está disponible, el evento permanece {@code PENDING} para reintento posterior.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AuditEventPublisher {

    private final AuditOutboxRepository auditOutboxRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    /**
     * Procesa periódicamente el lote de eventos pendientes de publicación.
     */
    @Scheduled(fixedDelayString = "${audit.outbox.publish-delay-ms:5000}")
    public void publishPendingEvents() {
        List<AuditOutboxEvent> pending = auditOutboxRepository
                .findTop50ByStatusOrderByCreatedAtAsc(AuditOutboxStatus.PENDING);

        for (AuditOutboxEvent event : pending) {
            try {
                AuditEventPayloadDto payload = objectMapper.readValue(
                        event.getPayloadJson(), AuditEventPayloadDto.class);
                String routingKey = RabbitConfig.AUDIT_ROUTING_KEY_PREFIX
                        + event.getEventType().toLowerCase();

                rabbitTemplate.convertAndSend(RabbitConfig.AUDIT_EXCHANGE, routingKey, payload);

                event.setStatus(AuditOutboxStatus.SENT);
                event.setSentAt(Instant.now());
                auditOutboxRepository.save(event);
            } catch (Exception ex) {
                log.warn("No se pudo publicar el evento de auditoría eventId={} en RabbitMQ; permanecerá PENDING: {}",
                        event.getEventId(), ex.getMessage());
            }
        }
    }
}
