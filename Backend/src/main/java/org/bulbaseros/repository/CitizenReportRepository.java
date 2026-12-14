package org.bulbaseros.repository;

import org.bulbaseros.entity.CitizenReport;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.Usuario;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repositorio Spring Data JPA para la gestion de persistencia de {@link CitizenReport}.
 * <p>
 * Ofrece consultas paginadas por incidencia y por reportante, recuperacion de reportes
 * vinculados para la vista de operador y de los autores distintos para las notificaciones,
 * ademas del listado de incidencias consolidadas de "Mis incidencias".
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Repository
public interface CitizenReportRepository extends JpaRepository<CitizenReport, Long> {

    /**
     * Recupera los reportes de una incidencia de forma paginada.
     *
     * @param incidentId Identificador interno de la incidencia.
     * @param pageable   Paginacion y ordenacion.
     * @return Pagina de reportes vinculados.
     */
    Page<CitizenReport> findByIncidentId(Long incidentId, Pageable pageable);

    /**
     * Recupera todos los reportes de una incidencia.
     *
     * @param incidentId Identificador interno de la incidencia.
     * @return Lista de reportes vinculados.
     */
    List<CitizenReport> findByIncidentId(Long incidentId);

    /**
     * Recupera el reporte de un ciudadano concreto dentro de una incidencia.
     *
     * @param incidentId Identificador interno de la incidencia.
     * @param reporterId Identificador interno del reportante.
     * @return Lista de reportes del ciudadano en esa incidencia.
     */
    List<CitizenReport> findByIncidentIdAndReporterId(Long incidentId, Long reporterId);

    /**
     * Cuenta los reportes vinculados a una incidencia.
     *
     * @param incidentId Identificador interno de la incidencia.
     * @return Numero de reportes.
     */
    long countByIncidentId(Long incidentId);

    /**
     * Recupera un reporte por su identificador publico universal.
     *
     * @param publicId UUID publico del reporte.
     * @return Contenedor con el reporte o vacio si no existe.
     */
    Optional<CitizenReport> findByPublicId(UUID publicId);

    /**
     * Recupera de forma paginada los reportes enviados por un ciudadano.
     *
     * @param reporterId Identificador interno del reportante.
     * @param pageable   Paginacion y ordenacion.
     * @return Pagina de reportes del ciudadano.
     */
    Page<CitizenReport> findByReporterId(Long reporterId, Pageable pageable);

    /**
     * Recupera los autores distintos de los reportes vinculados a una incidencia.
     *
     * @param incidentId Identificador interno de la incidencia.
     * @return Lista de usuarios reportantes sin duplicados.
     */
    @Query("SELECT DISTINCT r.reporter FROM CitizenReport r WHERE r.incident.id = :incidentId")
    List<Usuario> findDistinctReportersByIncidentId(@Param("incidentId") Long incidentId);

    /**
     * Obtiene las incidencias consolidadas en las que un ciudadano tiene al menos un reporte.
     *
     * @param reporterId Identificador interno del reportante.
     * @param pageable   Paginacion.
     * @return Pagina de incidencias consolidadas.
     */
    @Query(value = "SELECT i FROM Incidencia i WHERE i.id IN "
            + "(SELECT r.incident.id FROM CitizenReport r WHERE r.reporter.id = :reporterId) "
            + "ORDER BY i.createdAt DESC",
            countQuery = "SELECT COUNT(i) FROM Incidencia i WHERE i.id IN "
                    + "(SELECT r.incident.id FROM CitizenReport r WHERE r.reporter.id = :reporterId)")
    Page<Incidencia> findDistinctIncidentsByReporterId(@Param("reporterId") Long reporterId, Pageable pageable);

    /**
     * Obtiene las incidencias consolidadas de un ciudadano filtradas por estado.
     *
     * @param reporterId Identificador interno del reportante.
     * @param status     Estado del ciclo de vida.
     * @param pageable   Paginacion.
     * @return Pagina de incidencias consolidadas con el estado indicado.
     */
    @Query(value = "SELECT i FROM Incidencia i WHERE i.id IN "
            + "(SELECT r.incident.id FROM CitizenReport r WHERE r.reporter.id = :reporterId) "
            + "AND i.status = :status ORDER BY i.createdAt DESC",
            countQuery = "SELECT COUNT(i) FROM Incidencia i WHERE i.id IN "
                    + "(SELECT r.incident.id FROM CitizenReport r WHERE r.reporter.id = :reporterId) "
                    + "AND i.status = :status")
    Page<Incidencia> findDistinctIncidentsByReporterIdAndStatus(@Param("reporterId") Long reporterId,
                                                               @Param("status") EstadoIncidencia status,
                                                               Pageable pageable);

    /**
     * Adquiere un advisory lock transaccional de PostgreSQL sobre una clave de normalizacion.
     * <p>
     * El bloqueo se libera automaticamente al confirmar o revertir la transaccion en curso y
     * afecta a todas las replicas del backend conectadas a la misma base de datos, evitando
     * que dos reportes concurrentes creen dos incidencias normalizadas del mismo suceso.
     * </p>
     *
     * @param key Clave logica de exclusion mutua (por categoria).
     */
    @Query(value = "SELECT pg_advisory_xact_lock(hashtext(:key))", nativeQuery = true)
    void acquireUnificationLock(@Param("key") String key);
}
