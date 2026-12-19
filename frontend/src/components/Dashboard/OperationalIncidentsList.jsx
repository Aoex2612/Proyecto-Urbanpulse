/**
 * @fileoverview Listado paginado de solo consulta de incidencias para el Dashboard Operativo (RF-28, RF-30, RF-31, RF-38).
 * Muestra las incidencias con estado y prioridad localizados, categoría, distrito y fecha de creación,
 * permitiendo seleccionar cualquiera mediante clic o teclado para inspeccionar su detalle en modo solo lectura.
 */

import { getStatusLabel, getPriorityLabel } from '../Map/mapConstants';
import { formatDate } from '../../utils/dateUtils';
import './OperationalIncidentsList.css';

/**
 * Obtiene la clase CSS correspondiente al estado técnico de una incidencia.
 *
 * @param {string} status - Código de estado de la incidencia.
 * @returns {string} Clase modificadora del badge de estado.
 */
const getStatusBadgeClass = (status) => {
  switch (status) {
    case 'RESOLVED':
    case 'CLOSED':
      return 'op-status-resolved';
    case 'IN_PROGRESS':
    case 'ASSIGNED':
      return 'op-status-progress';
    case 'VALIDATED':
      return 'op-status-validated';
    case 'REJECTED':
      return 'op-status-rejected';
    case 'REOPENED':
      return 'op-status-reopened';
    default:
      return 'op-status-reported';
  }
};

/**
 * Obtiene la clase CSS correspondiente a la prioridad técnica de una incidencia.
 *
 * @param {string} priority - Código de prioridad (`CRITICAL`, `HIGH`, `MEDIUM`, `LOW`).
 * @returns {string} Clase modificadora del badge de prioridad.
 */
const getPriorityBadgeClass = (priority) => {
  switch (priority) {
    case 'CRITICAL':
      return 'op-priority-critical';
    case 'HIGH':
      return 'op-priority-high';
    case 'MEDIUM':
      return 'op-priority-medium';
    case 'LOW':
      return 'op-priority-low';
    default:
      return 'op-priority-medium';
  }
};

/**
 * Listado paginado de solo consulta para las incidencias del Dashboard Operativo.
 *
 * @param {Object} props - Propiedades del componente.
 * @param {Array<Object>} [props.incidents=[]] - Lista de incidencias de la página actual.
 * @param {number} [props.page=0] - Índice de página actual (base 0).
 * @param {number} [props.totalPages=0] - Número total de páginas disponibles.
 * @param {number} [props.totalElements=0] - Número total de incidencias coincidentes.
 * @param {boolean} [props.loading=false] - Indica si el listado está cargando datos.
 * @param {Function} [props.onPageChange] - Callback invocado con el nuevo índice de página al paginar.
 * @param {Function} [props.onSelectIncident] - Callback invocado con la incidencia seleccionada.
 * @param {string} [props.emptyMessage='No hay incidencias que coincidan con los filtros activos.'] - Mensaje cuando no hay resultados.
 * @returns {import('react').JSX.Element} Bloque accesible con el listado paginado y controles de navegación.
 */
export default function OperationalIncidentsList({
  incidents = [],
  page = 0,
  totalPages = 0,
  totalElements = 0,
  loading = false,
  onPageChange,
  onSelectIncident,
  emptyMessage = 'No hay incidencias que coincidan con los filtros activos.',
}) {
  const safeIncidents = Array.isArray(incidents) ? incidents : [];
  const safeTotalPages = Math.max(Number(totalPages) || 0, 1);
  const currentPage = Math.max(Number(page) || 0, 0);
  const safeTotalElements = Math.max(Number(totalElements) || 0, 0);

  const isPrevDisabled = loading || currentPage <= 0;
  const isNextDisabled = loading || (Number(totalPages) || 0) === 0 || currentPage >= safeTotalPages - 1;

  const handlePreviousPage = () => {
    if (!isPrevDisabled && typeof onPageChange === 'function') {
      onPageChange(currentPage - 1);
    }
  };

  const handleNextPage = () => {
    if (!isNextDisabled && typeof onPageChange === 'function') {
      onPageChange(currentPage + 1);
    }
  };

  return (
    <section
      className={`operational-list-section${loading ? ' is-loading' : ''}`}
      aria-label="Listado operativo de incidencias"
      aria-busy={loading ? 'true' : 'false'}
    >
      <header className="operational-list-header">
        <h2 className="operational-list-title">Incidencias</h2>
        <span className="operational-list-count">
          {safeTotalElements} {safeTotalElements === 1 ? 'resultado' : 'resultados'}
        </span>
      </header>

      {safeIncidents.length === 0 && !loading ? (
        <div className="operational-list-empty" role="status">
          <p className="operational-list-empty-text">{emptyMessage}</p>
        </div>
      ) : safeIncidents.length === 0 && loading ? (
        <div className="operational-list-loading" role="status">
          <p>Cargando incidencias...</p>
        </div>
      ) : (
        <ul className="operational-incidents-list">
          {safeIncidents.map((incident, index) => {
            const key = incident.publicId ?? incident.id ?? `${incident.title ?? 'incident'}-${index}`;
            const title = incident.title || 'Incidencia sin título';
            const statusLabel = getStatusLabel(incident.status);
            const priorityLabel = getPriorityLabel(incident.priority);
            const category = incident.category || 'Sin categoría';
            const district = incident.district?.trim() ? incident.district : 'Sin distrito';
            const createdText = formatDate(incident.createdAt);

            return (
              <li key={key} className="operational-incident-item">
                <button
                  type="button"
                  className="operational-incident-btn"
                  onClick={() => onSelectIncident?.(incident)}
                  aria-label={`Ver detalle de ${title}`}
                >
                  <div className="operational-incident-top">
                    <span className="operational-incident-title">{title}</span>
                    <div className="operational-incident-badges">
                      <span className={`op-badge ${getStatusBadgeClass(incident.status)}`}>
                        {statusLabel}
                      </span>
                      <span className={`op-badge ${getPriorityBadgeClass(incident.priority)}`}>
                        {priorityLabel}
                      </span>
                    </div>
                  </div>
                  <div className="operational-incident-meta">
                    <span className="operational-meta-chip">{category}</span>
                    <span className="operational-meta-separator" aria-hidden="true">·</span>
                    <span>{district}</span>
                    <span className="operational-meta-separator" aria-hidden="true">·</span>
                    <time dateTime={incident.createdAt || undefined}>{createdText}</time>
                  </div>
                </button>
              </li>
            );
          })}
        </ul>
      )}

      <nav className="operational-list-pagination" aria-label="Paginación de incidencias">
        <button
          type="button"
          className="operational-pagination-btn"
          onClick={handlePreviousPage}
          disabled={isPrevDisabled}
          aria-label="Página anterior"
        >
          Anterior
        </button>

        <span className="operational-pagination-indicator" aria-live="polite">
          {`Página ${currentPage + 1} de ${safeTotalPages} (${safeTotalElements} incidencias)`}
        </span>

        <button
          type="button"
          className="operational-pagination-btn"
          onClick={handleNextPage}
          disabled={isNextDisabled}
          aria-label="Página siguiente"
        >
          Siguiente
        </button>
      </nav>
    </section>
  );
}
