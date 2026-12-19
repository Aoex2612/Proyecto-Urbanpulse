package org.bulbaseros.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * DTO explícito de evento de auditoría publicado en RabbitMQ.
 * Solo incluye una lista blanca de campos seguros (sin contraseñas, tokens ni datos de otros ciudadanos).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditEventPayloadDto {

    /** Identificador único del evento para idempotencia. */
    private UUID eventId;

    /** Identificador público (UUID) de la incidencia auditada. */
    private UUID incidentPublicId;

    /** Tipo de evento (INCIDENT_CREATED, STATUS_CHANGED, PRIORITY_CHANGED, ASSIGNMENT_CHANGED, INCIDENT_UNIFIED). */
    private String eventType;

    /** Identificador interno del usuario actor que originó el evento. */
    private Long actorId;

    /** Correo electrónico básico del actor. */
    private String actorEmail;

    /** Rol del actor en el momento del evento. */
    private String actorRole;

    /** Instante exacto en que ocurrió el evento de negocio (UTC). */
    private Instant occurredAt;

    /** Detalles específicos del evento (estado anterior/nuevo, prioridad, operador asignado, etc.). */
    private Map<String, Object> details;
}
