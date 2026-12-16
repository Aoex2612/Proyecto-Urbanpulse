package org.bulbaseros.repository;

import org.bulbaseros.entity.Incidencia;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;

/**
 * Interfaz de repositorio personalizado para consultas agregadas de agrupacion geografica
 * de incidencias urbanas en el mapa.
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
public interface IncidenciaRepositoryCustom {

    /**
     * Agrupa en servidor las incidencias que satisfacen la especificacion indicada
     * en celdas de cuadricula geografica determinista.
     *
     * @param spec        Especificacion JPA con el area visible, estado activo y filtros aplicables (puede ser {@code null}).
     * @param cellLatSize Tamano vertical de cada celda en grados de latitud (debe ser finito y mayor que cero).
     * @param cellLngSize Tamano horizontal de cada celda en grados de longitud (debe ser finito y mayor que cero).
     * @return Lista de proyecciones {@link MapClusterCellProjection} agregadas por celda.
     * @throws IllegalArgumentException si {@code cellLatSize} o {@code cellLngSize} no son finitos y positivos.
     */
    List<MapClusterCellProjection> findMapClusters(
            Specification<Incidencia> spec,
            double cellLatSize,
            double cellLngSize
    );
}
