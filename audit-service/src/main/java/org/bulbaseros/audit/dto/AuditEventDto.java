package org.bulbaseros.audit.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

/**
 * DTO de salida de un evento de auditoría expuesto por la API REST de solo lectura.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditEventDto {

    /** Identificador único del evento. */
    private String eventId;

    /** Identificador público (UUID) de la incidencia. */
    private String incidentPublicId;

    /** Tipo de evento de negocio. */
    private String eventType;

    /** Identificador interno del actor en el Core. */
    private Long actorId;

    /** Correo electrónico básico del actor. */
    private String actorEmail;

    /** Rol del actor. */
    private String actorRole;

    /** Instante exacto en que ocurrió el evento (UTC). */
    private Instant occurredAt;

    /** Instante en que fue recibido y almacenado por {@code audit-service}. */
    private Instant receivedAt;

    /** Detalles específicos seguros del evento. */
    private Map<String, Object> details;
}
