package org.bulbaseros.audit.mappers;

import org.bulbaseros.audit.document.AuditEventDocument;
import org.bulbaseros.audit.dto.AuditEventDto;
import org.springframework.stereotype.Component;

/**
 * Mapper entre {@link AuditEventDocument} y {@link AuditEventDto}.
 */
@Component
public class AuditEventMapper {

    /**
     * Convierte un documento MongoDB de auditoría a su representación DTO.
     *
     * @param doc documento fuente
     * @return DTO de salida
     */
    public AuditEventDto toDto(AuditEventDocument doc) {
        if (doc == null) {
            return null;
        }
        return AuditEventDto.builder()
                .eventId(doc.getEventId())
                .incidentPublicId(doc.getIncidentPublicId())
                .eventType(doc.getEventType())
                .actorId(doc.getActorId())
                .actorEmail(doc.getActorEmail())
                .actorRole(doc.getActorRole())
                .occurredAt(doc.getOccurredAt())
                .receivedAt(doc.getReceivedAt())
                .details(doc.getDetails())
                .build();
    }
}
