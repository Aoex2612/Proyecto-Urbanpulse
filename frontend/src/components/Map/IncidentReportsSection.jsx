/**
 * @fileoverview Seccion de reportes ciudadanos vinculados a una incidencia normalizada.
 * Permite al operador consultar de forma paginada los reportes consolidados, ver sus
 * evidencias y confirmar o desvincular unificaciones automaticas.
 */

import { useState, useEffect, useCallback } from 'react';
import incidentService from '../../services/incidentService';
import { formatDate } from '../../utils/dateUtils';
import logger from '../../utils/logger';
import { getApiUrl } from '../../config/runtimeConfig';
import './IncidentReportsSection.css';

/** Tamano de pagina del listado de reportes. @type {number} */
const PAGE_SIZE = 5;

/**
 * Componente de listado paginado y revision de reportes ciudadanos.
 *
 * @param {Object} props - Propiedades del componente.
 * @param {number|string} props.incidentId - Identificador publico de la incidencia.
 * @param {boolean} [props.readOnly=false] - Modo solo lectura: oculta los botones de confirmar y desvincular manteniendo el listado paginado visible.
 * @returns {import('react').JSX.Element} Seccion de reportes vinculados.
 */
export default function IncidentReportsSection({ incidentId, readOnly = false }) {
  const [reports, setReports] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [busyReportId, setBusyReportId] = useState(null);

  const baseUrl = getApiUrl();

  /**
   * Carga la pagina de reportes vinculados.
   *
   * @param {number} targetPage - Pagina a consultar.
   * @returns {Promise<void>}
   */
  const fetchReports = useCallback(async (targetPage) => {
    setLoading(true);
    setError(null);
    try {
      const response = await incidentService.getIncidentReports(incidentId, {
        page: targetPage,
        size: PAGE_SIZE,
      });
      setReports(Array.isArray(response?.content) ? response.content : []);
      setTotalPages(typeof response?.totalPages === 'number' ? response.totalPages : 1);
      setTotalElements(typeof response?.totalElements === 'number' ? response.totalElements : 0);
    } catch (err) {
      logger.error('Error al recuperar reportes vinculados', {
        operation: 'getIncidentReports',
        incidentId,
        error: err,
      });
      setError('No se pudieron cargar los reportes vinculados.');
    } finally {
      setLoading(false);
    }
  }, [incidentId]);

  useEffect(() => {
    Promise.resolve().then(() => fetchReports(page));
  }, [fetchReports, page]);

  /**
   * Confirma la unificacion de un reporte.
   *
   * @param {Object} report - Reporte a confirmar.
   * @returns {Promise<void>}
   */
  const handleConfirm = async (report) => {
    setBusyReportId(report.id);
    try {
      const updated = await incidentService.confirmIncidentReport(incidentId, report.id);
      setReports((prev) => prev.map((item) => (item.id === report.id ? updated : item)));
    } catch (err) {
      logger.error('Error al confirmar reporte', { operation: 'confirmIncidentReport', error: err });
      setError('No se pudo confirmar el reporte.');
    } finally {
      setBusyReportId(null);
    }
  };

  /**
   * Desvincula un reporte creando una nueva incidencia independiente.
   *
   * @param {Object} report - Reporte a desvincular.
   * @returns {Promise<void>}
   */
  const handleUnlink = async (report) => {
    setBusyReportId(report.id);
    try {
      await incidentService.unlinkIncidentReport(incidentId, report.id);
      const nextPage = reports.length === 1 && page > 0 ? page - 1 : page;
      if (nextPage !== page) {
        setPage(nextPage);
      } else {
        await fetchReports(page);
      }
    } catch (err) {
      logger.error('Error al desvincular reporte', { operation: 'unlinkIncidentReport', error: err });
      setError(
        err?.response?.data?.message ||
          'No se pudo desvincular el reporte. No se puede dejar la incidencia sin reportes.'
      );
    } finally {
      setBusyReportId(null);
    }
  };

  return (
    <section className="incident-reports-section" aria-labelledby="incident-reports-heading">
      <h4 id="incident-reports-heading" className="detail-section-heading">
        Reportes Ciudadanos Vinculados ({totalElements})
      </h4>

      {loading && (
        <p className="incident-reports-status" role="status" aria-live="polite">
          Cargando reportes...
        </p>
      )}

      {!loading && error && (
        <p className="incident-reports-error" role="alert">
          {error}
        </p>
      )}

      {!loading && !error && reports.length === 0 && (
        <p className="incident-reports-status">No hay reportes vinculados.</p>
      )}

      {!loading && reports.length > 0 && (
        <ul className="incident-reports-list">
          {reports.map((report) => (
            <li key={report.id} className="incident-report-item">
              <div className="incident-report-header">
                <strong>{report.reporterName || 'Ciudadano'}</strong>
                <span
                  className={`report-review-badge review-${(report.reviewStatus || 'PENDING').toLowerCase()}`}
                >
                  {report.reviewStatus === 'CONFIRMED' ? 'Confirmado' : 'Pendiente'}
                </span>
                <time dateTime={report.createdAt}>{formatDate(report.createdAt)}</time>
              </div>

              <p className="incident-report-description">{report.description}</p>

              <div className="incident-report-meta">
                <span>
                  Lat: {Number(report.latitude).toFixed(6)} | Long: {Number(report.longitude).toFixed(6)}
                </span>
                {report.address && <span>{report.address}</span>}
              </div>

              {Array.isArray(report.attachments) && report.attachments.length > 0 && (
                <div className="incident-report-attachments">
                  {report.attachments.map((attachment) => {
                    const url = attachment.fileUrl?.startsWith('http')
                      ? attachment.fileUrl
                      : `${baseUrl}${attachment.fileUrl}`;
                    return (
                      <a
                        key={attachment.id}
                        href={url}
                        target="_blank"
                        rel="noopener noreferrer"
                        title={attachment.fileName}
                      >
                        <img src={url} alt={attachment.fileName || 'Evidencia del reporte'} />
                      </a>
                    );
                  })}
                </div>
              )}

              {!readOnly && (
                <div className="incident-report-actions">
                  {report.reviewStatus !== 'CONFIRMED' && (
                    <button
                      type="button"
                      className="btn-report-confirm"
                      onClick={() => handleConfirm(report)}
                      disabled={busyReportId === report.id}
                    >
                      Confirmar
                    </button>
                  )}
                  <button
                    type="button"
                    className="btn-report-unlink"
                    onClick={() => handleUnlink(report)}
                    disabled={busyReportId === report.id}
                  >
                    Desvincular
                  </button>
                </div>
              )}
            </li>
          ))}
        </ul>
      )}

      {totalPages > 1 && (
        <nav className="incident-reports-pagination" aria-label="Paginacion de reportes">
          <button type="button" onClick={() => setPage((prev) => Math.max(0, prev - 1))} disabled={page === 0}>
            &larr; Anterior
          </button>
          <span>{`Pagina ${page + 1} de ${totalPages}`}</span>
          <button
            type="button"
            onClick={() => setPage((prev) => prev + 1)}
            disabled={page >= totalPages - 1}
          >
            Siguiente &rarr;
          </button>
        </nav>
      )}
    </section>
  );
}
