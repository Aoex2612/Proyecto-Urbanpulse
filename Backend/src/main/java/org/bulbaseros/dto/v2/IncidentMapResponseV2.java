package org.bulbaseros.dto.v2;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO ligero para la representacion de una incidencia en la respuesta del mapa de la API v2.
 * <p>
 * Expone unicamente los datos imprescindibles para pintar un marcador: identificador compacto,
 * coordenadas redondeadas, estado, prioridad, categoria, fecha de creacion y un titulo corto. No
 * incluye datos personales del ciudadano ni colecciones derivadas (activos urbanos, contexto
 * urbano, asignaciones activas), de modo que la respuesta del mapa no resuelve informacion
 * adicional. Estado, prioridad y categoria viajan como codigos cortos y la fecha como dia UTC;
 * el adaptador del frontend restaura los valores de negocio (ADR-13).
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
     * Identificador publico de la incidencia codificado en Base64url sin relleno (22 caracteres).
     */
    private String id;

    /**
     * Coordenada geografica de latitud del marcador, redondeada a cuatro decimales.
     */
    private Double latitude;

    /**
     * Coordenada geografica de longitud del marcador, redondeada a cuatro decimales.
     */
    private Double longitude;

    /**
     * Codigo de una letra del estado consolidado actual de la incidencia.
     */
    private String status;

    /**
     * Codigo de una letra del nivel de prioridad asignado a la incidencia.
     */
    private String priority;

    /**
     * Codigo de dos letras de la categoria tematica, o el texto original si no esta en el diccionario.
     */
    private String category;

    /**
     * Dia de alta de la incidencia en UTC con formato {@code yyyy-MM-dd}.
     */
    private String createdAt;

    /**
     * Titulo corto de la incidencia, truncado a 80 caracteres con elipsis si procede.
     */
    private String title;
}
