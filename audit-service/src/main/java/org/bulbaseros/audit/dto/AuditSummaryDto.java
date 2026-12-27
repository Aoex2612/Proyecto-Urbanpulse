package org.bulbaseros.audit.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * DTO resumen de eventos de auditoría con el total y el desglose por tipo.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditSummaryDto {

    /** Número total de eventos registrados. */
    private long total;

    /** Mapa de conteo agrupado por {@code eventType}. */
    private Map<String, Long> byEventType;
}
