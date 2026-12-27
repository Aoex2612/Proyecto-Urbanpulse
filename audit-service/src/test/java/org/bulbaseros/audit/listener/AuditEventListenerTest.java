package org.bulbaseros.audit.listener;

import org.bulbaseros.audit.document.AuditEventDocument;
import org.bulbaseros.audit.dto.AuditEventMessage;
import org.bulbaseros.audit.repository.AuditEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.dao.DuplicateKeyException;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Pruebas unitarias de {@link AuditEventListener}.
 */
@ExtendWith(MockitoExtension.class)
class AuditEventListenerTest {

    @Mock
    private AuditEventRepository auditEventRepository;

    @InjectMocks
    private AuditEventListener auditEventListener;

    @Test
    void onAuditEvent_persisteEventoValido() {
        AuditEventMessage message = AuditEventMessage.builder()
                .eventId(UUID.randomUUID().toString())
                .incidentPublicId(UUID.randomUUID().toString())
                .eventType("INCIDENT_CREATED")
                .actorId(1L)
                .actorEmail("admin@urbanpulse.es")
                .actorRole("ADMIN")
                .occurredAt(Instant.now())
                .details(Map.of("category", "Alumbrado"))
                .build();

        auditEventListener.onAuditEvent(message);

        verify(auditEventRepository).save(any(AuditEventDocument.class));
    }

    @Test
    void onAuditEvent_ignoraDuplicadoDeFormaIdempotente() {
        AuditEventMessage message = AuditEventMessage.builder()
                .eventId(UUID.randomUUID().toString())
                .incidentPublicId(UUID.randomUUID().toString())
                .eventType("STATUS_CHANGED")
                .occurredAt(Instant.now())
                .build();

        doThrow(new DuplicateKeyException("duplicado"))
                .when(auditEventRepository).save(any(AuditEventDocument.class));

        assertDoesNotThrow(() -> auditEventListener.onAuditEvent(message));
    }

    @Test
    void onAuditEvent_rechazaEventoInvalidoHaciaDLQ() {
        AuditEventMessage invalid = AuditEventMessage.builder()
                .eventType("STATUS_CHANGED")
                .build();

        assertThrows(AmqpRejectAndDontRequeueException.class,
                () -> auditEventListener.onAuditEvent(invalid));
        verify(auditEventRepository, never()).save(any());
    }
}
