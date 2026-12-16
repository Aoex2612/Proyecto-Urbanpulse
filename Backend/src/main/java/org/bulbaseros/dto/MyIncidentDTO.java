package org.bulbaseros.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.PrioridadIncidencia;

import java.time.OffsetDateTime;

/**
 * DTO de seguimiento ciudadano de una incidencia normalizada ("Mis incidencias").
 * <p>
 * Expone el estado consolidado de la incidencia y unicamente el reporte propio del ciudadano
 * autenticado, sin datos ni evidencias de otros reportantes.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MyIncidentDTO {

    /** Identificador publico (UUID) de la incidencia normalizada. */
    private String id;

    /** Titulo consolidado de la incidencia. */
    private String title;

    /** Descripcion consolidada de la incidencia. */
    private String description;

    /** Categoria tematica de la incidencia. */
    private String category;

    /** Estado actual del ciclo de vida consolidado. */
    private EstadoIncidencia status;

    /** Prioridad asignada a la incidencia. */
    private PrioridadIncidencia priority;

    /** Latitud consolidada de la incidencia. */
    private Double latitude;

    /** Longitud consolidada de la incidencia. */
    private Double longitude;

    /** Direccion postal consolidada. */
    private String address;

    /** Distrito municipal consolidado. */
    private String district;

    /** Barrio consolidado. */
    private String neighborhood;

    /** Fecha de alta de la incidencia. */
    private OffsetDateTime createdAt;

    /** Fecha de ultima actualizacion de la incidencia. */
    private OffsetDateTime updatedAt;

    /** Numero total de reportes ciudadanos consolidados. */
    private Integer reportCount;

    /** Reporte propio del ciudadano autenticado. */
    private CitizenReportDTO myReport;
}
