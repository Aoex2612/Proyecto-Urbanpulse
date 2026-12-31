package org.bulbaseros.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bulbaseros.config.RabbitConfig;
import org.bulbaseros.dto.AuditEventPayloadDto;
import org.bulbaseros.entity.AuditOutboxEvent;
import org.bulbaseros.entity.AuditOutboxStatus;
import org.bulbaseros.repository.AuditOutboxRepository;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Publicador programado que envía los eventos {@code PENDING} de {@code audit_outbox}
 * hacia RabbitMQ ({@link RabbitConfig#AUDIT_EXCHANGE}) y los marca como {@code SENT}
 * únicamente cuando el broker confirma la publicación y el mensaje ha sido enrutable.
 * Si RabbitMQ no está disponible o rechaza/devuelve el evento, permanece {@code PENDING}
 * para reintento posterior.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AuditEventPublisher {

    private final AuditOutboxRepository auditOutboxRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    /** Tiempo máximo de espera (ms) de la confirmación del broker para cada evento. */
    @Value("${audit.outbox.confirm-timeout-ms:5000}")
    private long confirmTimeoutMs = 5000L;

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

                CorrelationData correlationData = new CorrelationData(event.getEventId().toString());
                rabbitTemplate.convertAndSend(RabbitConfig.AUDIT_EXCHANGE, routingKey, payload, correlationData);

                CorrelationData.Confirm confirm = correlationData.getFuture()
                        .get(confirmTimeoutMs, TimeUnit.MILLISECONDS);
                if (!confirm.isAck()) {
                    throw new AmqpException("RabbitMQ rechazó la publicación (nack): " + confirm.getReason());
                }
                if (correlationData.getReturned() != null) {
                    throw new AmqpException("El mensaje no pudo enrutarse a la cola de auditoría: "
                            + correlationData.getReturned());
                }

                event.setStatus(AuditOutboxStatus.SENT);
                event.setSentAt(Instant.now());
                auditOutboxRepository.save(event);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                log.warn("Publicación de auditoría interrumpida para eventId={}; permanecerá PENDING",
                        event.getEventId());
            } catch (Exception ex) {
                log.warn("No se pudo publicar el evento de auditoría eventId={} en RabbitMQ; permanecerá PENDING: {}",
                        event.getEventId(), ex.getMessage());
            }
        }
    }
}
