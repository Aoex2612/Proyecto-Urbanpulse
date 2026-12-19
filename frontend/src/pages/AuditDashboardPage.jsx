/**
 * @fileoverview Dashboard de auditoría de UrbanPulse (solo lectura).
 * Accesible únicamente para los roles AUDITOR y ADMIN. Muestra tarjetas resumen,
 * tabla paginada con filtros y un panel lateral con la línea temporal cronológica
 * de cada incidencia seleccionada.
 */

import { useEffect, useState } from 'react';
import {
  fetchAuditEvents,
  fetchAuditSummary,
  fetchIncidentTimeline,
} from '../services/auditService';

const EVENT_TYPE_LABELS = {
  INCIDENT_CREATED: 'Incidencia creada',
  STATUS_CHANGED: 'Cambio de estado',
  PRIORITY_CHANGED: 'Cambio de prioridad',
  ASSIGNMENT_CHANGED: 'Asignación / reasignación',
  INCIDENT_UNIFIED: 'Unificación de reportes',
};

const INITIAL_FILTERS = {
  incidentPublicId: '',
  actor: '',
  eventType: '',
  from: '',
  to: '',
};

/**
 * Formatea una fecha ISO-8601 para mostrarla en español.
 *
 * @param {string} isoString Cadena ISO-8601.
 * @returns {string} Fecha formateada o guion si está vacía.
 */
function formatDate(isoString) {
  if (!isoString) return '—';
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return isoString;
  return date.toLocaleString('es-ES');
}

/**
 * Página principal del dashboard de auditoría.
 *
 * @returns {import('react').JSX.Element} Vista de auditoría de solo lectura.
 */
export default function AuditDashboardPage() {
  const [summary, setSummary] = useState({ total: 0, byEventType: {} });
  const [eventsPage, setEventsPage] = useState({
    content: [],
    totalElements: 0,
    totalPages: 0,
    number: 0,
    size: 10,
  });
  const [filters, setFilters] = useState(INITIAL_FILTERS);
  const [appliedFilters, setAppliedFilters] = useState(INITIAL_FILTERS);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [selectedIncidentId, setSelectedIncidentId] = useState(null);
  const [timeline, setTimeline] = useState([]);
  const [timelineLoading, setTimelineLoading] = useState(false);

  useEffect(() => {
    let cancelled = false;

    const loadData = async () => {
      try {
        const [summaryData, eventsData] = await Promise.all([
          fetchAuditSummary(),
          fetchAuditEvents({
            ...appliedFilters,
            from: appliedFilters.from ? new Date(appliedFilters.from).toISOString() : '',
            to: appliedFilters.to ? new Date(appliedFilters.to).toISOString() : '',
            page,
            size: 10,
          }),
        ]);
        if (cancelled) return;
        setSummary(summaryData || { total: 0, byEventType: {} });
        setEventsPage(
          eventsData || { content: [], totalElements: 0, totalPages: 0, number: 0, size: 10 }
        );
        setError('');
      } catch (err) {
        if (cancelled) return;
        setError(err.message || 'No se pudieron cargar los datos de auditoría.');
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    };

    loadData();

    return () => {
      cancelled = true;
    };
  }, [page, appliedFilters]);

  const handleFilterChange = (event) => {
    const { name, value } = event.target;
    setFilters((prev) => ({ ...prev, [name]: value }));
  };

  const handleApplyFilters = (event) => {
    event.preventDefault();
    setPage(0);
    setAppliedFilters({ ...filters });
  };

  const handleClearFilters = () => {
    setFilters(INITIAL_FILTERS);
    setPage(0);
    setAppliedFilters(INITIAL_FILTERS);
  };

  const handleOpenTimeline = async (incidentPublicId) => {
    setSelectedIncidentId(incidentPublicId);
    setTimelineLoading(true);
    try {
      const data = await fetchIncidentTimeline(incidentPublicId);
      setTimeline(Array.isArray(data) ? data : []);
    } catch {
      setTimeline([]);
    } finally {
      setTimelineLoading(false);
    }
  };

  const handleCloseTimeline = () => {
    setSelectedIncidentId(null);
    setTimeline([]);
  };

  return (
    <main className="audit-dashboard" aria-labelledby="audit-title">
      <header>
        <h1 id="audit-title">Panel de Auditoría</h1>
        <p>Registro inmutable de eventos de incidencias (solo lectura).</p>
      </header>

      <section aria-label="Resumen de eventos" className="audit-summary-cards">
        <article>
          <h2>Total de eventos</h2>
          <p data-testid="audit-total">{summary.total ?? 0}</p>
        </article>
        {Object.entries(EVENT_TYPE_LABELS).map(([type, label]) => (
          <article key={type}>
            <h3>{label}</h3>
            <p>{summary.byEventType?.[type] ?? 0}</p>
          </article>
        ))}
      </section>

      <section aria-label="Filtros de auditoría">
        <form onSubmit={handleApplyFilters}>
          <label>
            UUID de incidencia
            <input
              type="text"
              name="incidentPublicId"
              value={filters.incidentPublicId}
              onChange={handleFilterChange}
              placeholder="Ej. 550e8400-e29b-41d4-a716-446655440000"
            />
          </label>
          <label>
            Actor (correo o ID)
            <input
              type="text"
              name="actor"
              value={filters.actor}
              onChange={handleFilterChange}
              placeholder="operador@urbanpulse.es"
            />
          </label>
          <label>
            Tipo de evento
            <select name="eventType" value={filters.eventType} onChange={handleFilterChange}>
              <option value="">Todos los tipos</option>
              {Object.entries(EVENT_TYPE_LABELS).map(([type, label]) => (
                <option key={type} value={type}>
                  {label}
                </option>
              ))}
            </select>
          </label>
          <label>
            Desde
            <input type="datetime-local" name="from" value={filters.from} onChange={handleFilterChange} />
          </label>
          <label>
            Hasta
            <input type="datetime-local" name="to" value={filters.to} onChange={handleFilterChange} />
          </label>
          <button type="submit">Filtrar</button>
          <button type="button" onClick={handleClearFilters}>
            Limpiar
          </button>
        </form>
      </section>

      {error && (
        <div role="alert" className="audit-error">
          {error}
        </div>
      )}

      <section aria-label="Eventos de auditoría">
        {loading ? (
          <p role="status">Cargando eventos de auditoría...</p>
        ) : eventsPage.content.length === 0 ? (
          <p data-testid="audit-empty">No hay eventos de auditoría para los filtros seleccionados.</p>
        ) : (
          <>
            <table>
              <thead>
                <tr>
                  <th>Fecha</th>
                  <th>Tipo de evento</th>
                  <th>UUID Incidencia</th>
                  <th>Actor</th>
                  <th>Rol</th>
                  <th>Timeline</th>
                </tr>
              </thead>
              <tbody>
                {eventsPage.content.map((item) => (
                  <tr key={item.eventId}>
                    <td>{formatDate(item.occurredAt)}</td>
                    <td>{EVENT_TYPE_LABELS[item.eventType] || item.eventType}</td>
                    <td>{item.incidentPublicId}</td>
                    <td>{item.actorEmail || item.actorId || '—'}</td>
                    <td>{item.actorRole || '—'}</td>
                    <td>
                      <button
                        type="button"
                        onClick={() => handleOpenTimeline(item.incidentPublicId)}
                      >
                        Ver timeline
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>

            <nav aria-label="Paginación de auditoría">
              <button
                type="button"
                disabled={page <= 0}
                onClick={() => setPage((p) => Math.max(p - 1, 0))}
              >
                Anterior
              </button>
              <span>
                Página {page + 1} de {Math.max(eventsPage.totalPages || 1, 1)}
              </span>
              <button
                type="button"
                disabled={page + 1 >= (eventsPage.totalPages || 1)}
                onClick={() => setPage((p) => p + 1)}
              >
                Siguiente
              </button>
            </nav>
          </>
        )}
      </section>

      {selectedIncidentId && (
        <aside aria-label="Línea temporal de la incidencia" className="audit-timeline-drawer">
          <header>
            <h2>Timeline de {selectedIncidentId}</h2>
            <button type="button" onClick={handleCloseTimeline}>
              Cerrar
            </button>
          </header>
          {timelineLoading ? (
            <p role="status">Cargando línea temporal...</p>
          ) : timeline.length === 0 ? (
            <p>Sin eventos registrados para esta incidencia.</p>
          ) : (
            <ol>
              {timeline.map((ev) => (
                <li key={ev.eventId}>
                  <strong>{EVENT_TYPE_LABELS[ev.eventType] || ev.eventType}</strong>
                  <span> — {formatDate(ev.occurredAt)}</span>
                  <div>Actor: {ev.actorEmail || ev.actorId || '—'} ({ev.actorRole || '—'})</div>
                </li>
              ))}
            </ol>
          )}
        </aside>
      )}
    </main>
  );
}
