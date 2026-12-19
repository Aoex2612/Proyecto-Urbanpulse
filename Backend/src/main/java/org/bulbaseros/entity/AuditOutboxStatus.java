package org.bulbaseros.entity;

/**
 * Estados posibles de un evento en la tabla outbox de auditoría.
 */
public enum AuditOutboxStatus {
    /** Evento pendiente de publicación en RabbitMQ. */
    PENDING,
    /** Evento publicado correctamente en RabbitMQ. */
    SENT
}
