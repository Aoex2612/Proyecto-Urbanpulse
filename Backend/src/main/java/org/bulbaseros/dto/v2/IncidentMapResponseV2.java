package org.bulbaseros.dto.v2;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.PrioridadIncidencia;

import java.time.OffsetDateTime;

/**
 * DTO ligero para la representacion de una incidencia en la respuesta del mapa de la API v2.
 * <p>
 * Expone unicamente los datos imprescindibles para pintar un marcador: identificador publico,
 * coordenadas, estado, prioridad, categoria, fecha de creacion y un titulo corto. No incluye
 * datos personales del ciudadano ni colecciones derivadas (activos urbanos, contexto urbano,
 * asignaciones activas), de modo que la respuesta del mapa no resuelve informacion adicional.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IncidentMapResponseV2 {

    /**
     * Identificador publico universal (UUID v4) de la incidencia serializado como String.
     */
    private String id;

    /**
     * Coordenada geografica de latitud del marcador, en grados decimales.
     */
    private Double latitude;

    /**
     * Coordenada geografica de longitud del marcador, en grados decimales.
     */
    private Double longitude;

    /**
     * Estado consolidado actual de la incidencia en su ciclo de vida.
     */
    private EstadoIncidencia status;

    /**
     * Nivel de prioridad asignado a la incidencia.
     */
    private PrioridadIncidencia priority;

    /**
     * Categoria tematica de clasificacion de la incidencia.
     */
    private String category;

    /**
     * Marca temporal de alta de la incidencia en la plataforma.
     */
    private OffsetDateTime createdAt;

    /**
     * Titulo corto de la incidencia, truncado a 80 caracteres con elipsis si procede.
     */
    private String title;
}
