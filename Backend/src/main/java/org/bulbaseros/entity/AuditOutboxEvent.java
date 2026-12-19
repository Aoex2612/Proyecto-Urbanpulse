package org.bulbaseros.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * Entidad JPA que representa un evento de auditoría pendiente o ya publicado
 * en RabbitMQ siguiendo el patrón Transactional Outbox.
 */
@Entity
@Table(name = "audit_outbox")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditOutboxEvent {

    /** Identificador interno autoincremental de la fila outbox. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Identificador único del evento para garantizar idempotencia en el consumidor. */
    @Column(name = "event_id", nullable = false, unique = true)
    private UUID eventId;

    /** Identificador público (UUID) de la incidencia asociada al evento. */
    @Column(name = "incident_public_id", nullable = false)
    private UUID incidentPublicId;

    /** Tipo de evento de negocio (ej. INCIDENT_CREATED, STATUS_CHANGED). */
    @Column(name = "event_type", nullable = false, length = 64)
    private String eventType;

    /** Representación JSON explícita del payload de auditoría sin datos confidenciales. */
    @Column(name = "payload_json", nullable = false, columnDefinition = "TEXT")
    private String payloadJson;

    /** Estado actual de publicación del evento. */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AuditOutboxStatus status;

    /** Instante de creación del evento en la base de datos. */
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** Instante en que el evento fue publicado correctamente en RabbitMQ. */
    @Column(name = "sent_at")
    private Instant sentAt;
}
