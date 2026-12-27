package org.bulbaseros.audit.document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;

/**
 * Documento MongoDB inmutable (append-only) que almacena un evento de auditoría.
 * Incluye índice único en {@code eventId} para garantizar idempotencia e índice compuesto
 * {@code (incidentPublicId, occurredAt)} para consultas de timeline.
 */
@Document(collection = "audit_events")
@CompoundIndex(name = "idx_incident_occurred", def = "{'incidentPublicId': 1, 'occurredAt': 1}")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditEventDocument {

    /** Identificador interno de MongoDB. */
    @Id
    private String id;

    /** Identificador único del evento (UUID como cadena) para idempotencia. */
    @Indexed(unique = true)
    private String eventId;

    /** Identificador público (UUID) de la incidencia auditada. */
    private String incidentPublicId;

    /** Tipo de evento de negocio. */
    private String eventType;

    /** Identificador interno del actor en el Core. */
    private Long actorId;

    /** Correo electrónico básico del actor. */
    private String actorEmail;

    /** Rol del actor en el momento del evento. */
    private String actorRole;

    /** Instante exacto en que ocurrió el evento (UTC). */
    private Instant occurredAt;

    /** Instante en que {@code audit-service} persistió el documento. */
    private Instant receivedAt;

    /** Detalles específicos seguros del evento. */
    private Map<String, Object> details;
}
