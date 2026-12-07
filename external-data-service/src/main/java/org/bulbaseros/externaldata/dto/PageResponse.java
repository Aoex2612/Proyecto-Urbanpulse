package org.bulbaseros.externaldata.dto;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Respuesta paginada genérica del microservicio.
 *
 * <p>Evita exponer directamente los tipos {@code Page} de Spring Data y permite
 * estabilizar el contrato REST del listado de paradas (RF-7).</p>
 *
 * @param <T> tipo de los elementos de la página
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PageResponse<T> {

    /** Elementos de la página solicitada. */
    private List<T> content;

    /** Número de página, comenzando en cero. */
    private int page;

    /** Tamaño de página aplicado. */
    private int size;

    /** Número total de elementos disponibles. */
    private long totalElements;

    /** Número total de páginas disponibles. */
    private int totalPages;
}
