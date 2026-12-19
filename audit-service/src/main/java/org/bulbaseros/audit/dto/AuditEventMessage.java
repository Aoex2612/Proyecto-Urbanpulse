package org.bulbaseros.audit.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

/**
 * Mensaje JSON recibido desde RabbitMQ con los campos auditables de una incidencia.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditEventMessage {

    /** Identificador único del evento (UUID). */
    private String eventId;

    /** Identificador público de la incidencia (UUID). */
    private String incidentPublicId;

    /** Tipo de evento de negocio. */
    private String eventType;

    /** Identificador interno del actor en el Core. */
    private Long actorId;

    /** Correo electrónico básico del actor. */
    private String actorEmail;

    /** Rol del actor. */
    private String actorRole;

    /** Instante en que ocurrió el evento (UTC). */
    private Instant occurredAt;

    /** Detalles específicos seguros del evento. */
    private Map<String, Object> details;
}
