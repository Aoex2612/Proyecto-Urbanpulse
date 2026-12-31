package org.bulbaseros.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.bulbaseros.config.RabbitConfig;
import org.bulbaseros.dto.AuditEventPayloadDto;
import org.bulbaseros.entity.AuditOutboxEvent;
import org.bulbaseros.entity.AuditOutboxStatus;
import org.bulbaseros.entity.RolUsuario;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.repository.AuditOutboxRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias de {@link AuditOutboxService} y {@link AuditEventPublisher}.
 */
@ExtendWith(MockitoExtension.class)
class AuditOutboxAndPublisherTest {

    @Mock
    private AuditOutboxRepository auditOutboxRepository;

    @Mock
    private RabbitTemplate rabbitTemplate;

    private ObjectMapper objectMapper;
    private AuditOutboxService auditOutboxService;
    private AuditEventPublisher auditEventPublisher;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        auditOutboxService = new AuditOutboxService(auditOutboxRepository, objectMapper);
        auditEventPublisher = new AuditEventPublisher(auditOutboxRepository, rabbitTemplate, objectMapper);
    }

    @Test
    void recordEvent_guardaOutboxPendingSinDatosConfidenciales() throws Exception {
        UUID incidentPublicId = UUID.randomUUID();
        Usuario actor = new Usuario();
        actor.setId(42L);
        actor.setEmail("operador@urbanpulse.es");
        actor.setPasswordHash("secret-bcrypt-hash");
        actor.setRole(RolUsuario.OPERATOR);

        when(auditOutboxRepository.save(any(AuditOutboxEvent.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        AuditOutboxEvent saved = auditOutboxService.recordEvent(
                incidentPublicId,
                AuditOutboxService.EVENT_STATUS_CHANGED,
                actor,
                Map.of("fromStatus", "REPORTED", "toStatus", "VALIDATED")
        );

        assertNotNull(saved.getEventId());
        assertEquals(incidentPublicId, saved.getIncidentPublicId());
        assertEquals(AuditOutboxStatus.PENDING, saved.getStatus());
        assertFalse(saved.getPayloadJson().contains("secret-bcrypt-hash"));
        assertFalse(saved.getPayloadJson().contains("password"));

        AuditEventPayloadDto payload = objectMapper.readValue(saved.getPayloadJson(), AuditEventPayloadDto.class);
        assertEquals(42L, payload.getActorId());
        assertEquals("operador@urbanpulse.es", payload.getActorEmail());
        assertEquals("OPERATOR", payload.getActorRole());
    }

    @Test
    void publishPendingEvents_enviaAMQPYMarcaComoSent() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID incidentPublicId = UUID.randomUUID();
        AuditEventPayloadDto payload = AuditEventPayloadDto.builder()
                .eventId(eventId)
                .incidentPublicId(incidentPublicId)
                .eventType(AuditOutboxService.EVENT_INCIDENT_CREATED)
                .actorId(1L)
                .actorEmail("admin@urbanpulse.es")
                .actorRole("ADMIN")
                .occurredAt(Instant.now())
                .details(Map.of("category", "Alumbrado"))
                .build();

        AuditOutboxEvent event = AuditOutboxEvent.builder()
                .id(1L)
                .eventId(eventId)
                .incidentPublicId(incidentPublicId)
                .eventType(AuditOutboxService.EVENT_INCIDENT_CREATED)
                .payloadJson(objectMapper.writeValueAsString(payload))
                .status(AuditOutboxStatus.PENDING)
                .createdAt(Instant.now())
                .build();

        when(auditOutboxRepository.findTop50ByStatusOrderByCreatedAtAsc(AuditOutboxStatus.PENDING))
                .thenReturn(List.of(event));
        doAnswer(invocation -> {
            CorrelationData correlationData = invocation.getArgument(3);
            correlationData.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).convertAndSend(
                eq(RabbitConfig.AUDIT_EXCHANGE),
                eq("audit.incident.incident_created"),
                any(AuditEventPayloadDto.class),
                any(CorrelationData.class));

        auditEventPublisher.publishPendingEvents();

        ArgumentCaptor<AuditEventPayloadDto> captor = ArgumentCaptor.forClass(AuditEventPayloadDto.class);
        verify(rabbitTemplate).convertAndSend(
                eq(RabbitConfig.AUDIT_EXCHANGE),
                eq("audit.incident.incident_created"),
                captor.capture(),
                any(CorrelationData.class)
        );
        assertEquals(eventId, captor.getValue().getEventId());
        assertEquals(AuditOutboxStatus.SENT, event.getStatus());
        assertNotNull(event.getSentAt());
        verify(auditOutboxRepository).save(event);
    }

    @Test
    void publishPendingEvents_mantienePendingSiElBrokerRechazaConNack() throws Exception {
        AuditOutboxEvent event = buildOutboxEvent(
                AuditOutboxService.EVENT_INCIDENT_CREATED,
                AuditOutboxStatus.PENDING,
                3L);
        when(auditOutboxRepository.findTop50ByStatusOrderByCreatedAtAsc(AuditOutboxStatus.PENDING))
                .thenReturn(List.of(event));
        doAnswer(invocation -> {
            CorrelationData correlationData = invocation.getArgument(3);
            correlationData.getFuture().complete(new CorrelationData.Confirm(false, "rechazado"));
            return null;
        }).when(rabbitTemplate).convertAndSend(
                eq(RabbitConfig.AUDIT_EXCHANGE),
                any(String.class),
                any(AuditEventPayloadDto.class),
                any(CorrelationData.class));

        auditEventPublisher.publishPendingEvents();

        assertEquals(AuditOutboxStatus.PENDING, event.getStatus());
        assertNull(event.getSentAt());
        verify(auditOutboxRepository, never()).save(event);
    }

    @Test
    void publishPendingEvents_mantienePendingSiElMensajeEsNoEnrutable() throws Exception {
        AuditOutboxHolder holder = new AuditOutboxHolder();
        AuditOutboxEvent event = buildOutboxEvent(
                AuditOutboxService.EVENT_STATUS_CHANGED,
                AuditOutboxStatus.PENDING,
                4L);
        when(auditOutboxRepository.findTop50ByStatusOrderByCreatedAtAsc(AuditOutboxStatus.PENDING))
                .thenReturn(List.of(event));
        doAnswer(invocation -> {
            CorrelationData correlationData = invocation.getArgument(3);
            String routingKey = invocation.getArgument(1);
            holder.routingKey = routingKey;
            correlationData.setReturned(new ReturnedMessage(
                    new Message("payload".getBytes(StandardCharsets.UTF_8)),
                    312,
                    "NO_ROUTE",
                    RabbitConfig.AUDIT_EXCHANGE,
                    routingKey));
            correlationData.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).convertAndSend(
                eq(RabbitConfig.AUDIT_EXCHANGE),
                any(String.class),
                any(AuditEventPayloadDto.class),
                any(CorrelationData.class));

        auditEventPublisher.publishPendingEvents();

        assertNotNull(holder.routingKey);
        assertTrue(holder.routingKey.startsWith(RabbitConfig.AUDIT_ROUTING_KEY_PREFIX));
        assertEquals(AuditOutboxStatus.PENDING, event.getStatus());
        assertNull(event.getSentAt());
        verify(auditOutboxRepository, never()).save(event);
    }

    @Test
    void publishPendingEvents_mantienePendingSiRabbitMQFalla() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID incidentPublicId = UUID.randomUUID();
        AuditEventPayloadDto payload = AuditEventPayloadDto.builder()
                .eventId(eventId)
                .incidentPublicId(incidentPublicId)
                .eventType(AuditOutboxService.EVENT_PRIORITY_CHANGED)
                .occurredAt(Instant.now())
                .build();

        AuditOutboxEvent event = AuditOutboxEvent.builder()
                .id(2L)
                .eventId(eventId)
                .incidentPublicId(incidentPublicId)
                .eventType(AuditOutboxService.EVENT_PRIORITY_CHANGED)
                .payloadJson(objectMapper.writeValueAsString(payload))
                .status(AuditOutboxStatus.PENDING)
                .createdAt(Instant.now())
                .build();

        when(auditOutboxRepository.findTop50ByStatusOrderByCreatedAtAsc(AuditOutboxStatus.PENDING))
                .thenReturn(List.of(event));
        doThrow(new AmqpException("Broker caído"))
                .when(rabbitTemplate)
                .convertAndSend(eq(RabbitConfig.AUDIT_EXCHANGE), any(String.class), any(Object.class), any(CorrelationData.class));

        auditEventPublisher.publishPendingEvents();

        assertEquals(AuditOutboxStatus.PENDING, event.getStatus());
        assertNull(event.getSentAt());
        verify(auditOutboxRepository, never()).save(event);
    }

    private AuditOutboxEvent buildOutboxEvent(String eventType, AuditOutboxStatus status, Long id) throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID incidentPublicId = UUID.randomUUID();
        AuditEventPayloadDto payload = AuditEventPayloadDto.builder()
                .eventId(eventId)
                .incidentPublicId(incidentPublicId)
                .eventType(eventType)
                .occurredAt(Instant.now())
                .build();
        return AuditOutboxEvent.builder()
                .id(id)
                .eventId(eventId)
                .incidentPublicId(incidentPublicId)
                .eventType(eventType)
                .payloadJson(objectMapper.writeValueAsString(payload))
                .status(status)
                .createdAt(Instant.now())
                .build();
    }

    private static final class AuditOutboxHolder {
        private String routingKey;
    }
}
