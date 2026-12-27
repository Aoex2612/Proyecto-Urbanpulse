package org.bulbaseros.repository;

import org.bulbaseros.entity.AuditOutboxEvent;
import org.bulbaseros.entity.AuditOutboxStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Repositorio JPA para gestionar los eventos de la tabla {@code audit_outbox}.
 */
@Repository
public interface AuditOutboxRepository extends JpaRepository<AuditOutboxEvent, Long> {

    /**
     * Obtiene los eventos en un estado concreto ordenados por fecha de creación ascendente.
     *
     * @param status estado de publicación a filtrar
     * @return lista ordenada de eventos (máximo 50 por lote)
     */
    List<AuditOutboxEvent> findTop50ByStatusOrderByCreatedAtAsc(AuditOutboxStatus status);

    /**
     * Comprueba si ya existe un evento outbox con el identificador único indicado.
     *
     * @param eventId identificador único del evento
     * @return {@code true} si existe, {@code false} en caso contrario
     */
    boolean existsByEventId(UUID eventId);
}
