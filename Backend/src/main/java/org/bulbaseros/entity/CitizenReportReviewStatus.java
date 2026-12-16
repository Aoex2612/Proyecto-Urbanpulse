package org.bulbaseros.entity;

/**
 * Estado de revision de la unificacion de un reporte ciudadano con su incidencia normalizada.
 * <p>
 * {@link #PENDING} indica que el reporte fue vinculado automaticamente y esta pendiente de
 * revision por un operador; {@link #CONFIRMED} indica que la vinculacion ha sido validada o
 * que el reporte es el origen canonico de la incidencia.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
public enum CitizenReportReviewStatus {

    /** Vinculacion automatica pendiente de revision por un operador. */
    PENDING,

    /** Vinculacion confirmada o reporte origen de la incidencia. */
    CONFIRMED
}
