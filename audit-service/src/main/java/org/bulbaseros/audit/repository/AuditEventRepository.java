package org.bulbaseros.audit.repository;

import org.bulbaseros.audit.document.AuditEventDocument;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repositorio MongoDB para consultar y almacenar documentos de auditoría.
 */
@Repository
public interface AuditEventRepository extends MongoRepository<AuditEventDocument, String> {

    /**
     * Obtiene la línea temporal cronológica de una incidencia.
     *
     * @param incidentPublicId UUID público de la incidencia
     * @return eventos ordenados ascendentemente por {@code occurredAt}
     */
    List<AuditEventDocument> findByIncidentPublicIdOrderByOccurredAtAsc(String incidentPublicId);

    /**
     * Cuenta el total de eventos de un tipo determinado.
     *
     * @param eventType tipo de evento
     * @return número de eventos
     */
    long countByEventType(String eventType);
}
