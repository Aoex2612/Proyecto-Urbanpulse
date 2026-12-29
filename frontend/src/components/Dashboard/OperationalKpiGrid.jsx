/**
 * @fileoverview Cuadrícula de indicadores generales operativos (KPIs) para el Dashboard Operativo (RF-10 a RF-18).
 * Presenta 6 tarjetas estrictamente informativas y uniformes para todos los roles autorizados
 * (`OPERATOR`, `TECHNICIAN`, `ADMIN`), sin interacción clicable ni activación de filtros.
 */

import './OperationalKpiGrid.css';

/**
 * Formatea la tasa de cumplimiento de SLA en español con un decimal (`XX,X %`) o `—`
 * cuando no existen datos evaluables.
 *
 * @param {number|null|undefined} rate - Porcentaje de cumplimiento de SLA (0 a 100).
 * @param {number|undefined} evaluableCount - Total de incidencias evaluables para SLA.
 * @returns {string} Valor formateado para su visualización en la tarjeta de SLA.
 */
const formatSlaCompliance = (rate, evaluableCount) => {
  if (
    rate === null ||
    rate === undefined ||
    Number.isNaN(Number(rate)) ||
    (evaluableCount !== undefined && evaluableCount !== null && Number(evaluableCount) === 0)
  ) {
    return '—';
  }

  const formatted = new Intl.NumberFormat('es-ES', {
    minimumFractionDigits: 1,
    maximumFractionDigits: 1,
  }).format(Number(rate));

  return `${formatted} %`;
};

/**
 * Determina la clase semántica de la tarjeta de SLA según el porcentaje de cumplimiento.
 *
 * @param {number|null|undefined} rate - Porcentaje de cumplimiento de SLA.
 * @param {number|undefined} evaluableCount - Total de incidencias evaluables.
 * @returns {string} Clase CSS modificadora del estado de SLA.
 */
const getSlaVariantClass = (rate, evaluableCount) => {
  if (
    rate === null ||
    rate === undefined ||
    Number.isNaN(Number(rate)) ||
    (evaluableCount !== undefined && evaluableCount !== null && Number(evaluableCount) === 0)
  ) {
    return 'kpi-variant-neutral';
  }
  const numeric = Number(rate);
  if (numeric >= 80) return 'kpi-variant-good';
  if (numeric >= 50) return 'kpi-variant-warning';
  return 'kpi-variant-danger';
};

/**
 * Normaliza un contador numérico entero para su visualización segura.
 *
 * @param {number|null|undefined} value - Valor numérico recibido del servidor.
 * @returns {number} Entero no negativo o `0` si el valor es nulo o inválido.
 */
const normalizeCount = (value) => {
  if (value === null || value === undefined || Number.isNaN(Number(value))) {
    return 0;
  }
  return Number(value);
};

/**
 * Cuadrícula de 6 tarjetas informativas con los indicadores generales operativos.
 *
 * @param {Object} props - Propiedades del componente.
 * @param {Object|null} [props.kpis=null] - Objeto con las métricas devueltas por el backend operativo.
 * @param {number} [props.kpis.activeIncidents] - Total de incidencias en estados activos.
 * @param {number} [props.kpis.pendingValidation] - Incidencias pendientes de validar (`REPORTED`).
 * @param {number} [props.kpis.assignedOrInProgress] - Incidencias asignadas o en progreso.
 * @param {number} [props.kpis.criticalOrSlaAtRisk] - Incidencias críticas, vencidas o con < 20 % de SLA restante.
 * @param {number} [props.kpis.recentlyResolved] - Incidencias resueltas recientes o en el periodo filtrado.
 * @param {number|null} [props.kpis.slaComplianceRate] - Porcentaje de cumplimiento de SLA o `null`.
 * @param {number} [props.kpis.evaluableSlaCount] - Total de incidencias evaluables para SLA.
 * @param {boolean} [props.loading=false] - Indica si los indicadores están cargando actualmente.
 * @param {boolean} [props.hasDateFilter=false] - Indica si existe un rango de fechas aplicado en los filtros.
 * @returns {import('react').JSX.Element} Sección accesible con las 6 tarjetas KPI informativas.
 */
export default function OperationalKpiGrid({
  kpis = null,
  loading = false,
  hasDateFilter = false,
}) {
  const data = kpis || {};
  const activeIncidents = normalizeCount(data.activeIncidents);
  const pendingValidation = normalizeCount(data.pendingValidation);
  const assignedOrInProgress = normalizeCount(data.assignedOrInProgress);
  const criticalOrSlaAtRisk = normalizeCount(data.criticalOrSlaAtRisk);
  const recentlyResolved = normalizeCount(data.recentlyResolved);
  const slaValue = formatSlaCompliance(data.slaComplianceRate, data.evaluableSlaCount);
  const slaVariantClass = getSlaVariantClass(data.slaComplianceRate, data.evaluableSlaCount);

  const cards = [
    {
      id: 'active',
      title: 'Incidencias activas',
      value: activeIncidents,
      subtitle: 'REPORTED, VALIDATED, ASSIGNED, IN_PROGRESS o REOPENED',
      variant: 'kpi-variant-primary',
      icon: (
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
          <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
          <polyline points="14 2 14 8 20 8" />
          <line x1="16" y1="13" x2="8" y2="13" />
          <line x1="16" y1="17" x2="8" y2="17" />
        </svg>
      ),
    },
    {
      id: 'pending-validation',
      title: 'Pendientes de validar',
      value: pendingValidation,
      subtitle: 'Incidencias en estado reportado',
      variant: 'kpi-variant-warning',
      icon: (
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
          <circle cx="12" cy="12" r="10" />
          <polyline points="12 6 12 12 16 14" />
        </svg>
      ),
    },
    {
      id: 'assigned-in-progress',
      title: 'Asignadas / en progreso',
      value: assignedOrInProgress,
      subtitle: 'Con intervención técnica activa',
      variant: 'kpi-variant-info',
      icon: (
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
          <path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76z" />
        </svg>
      ),
    },
    {
      id: 'critical-sla-risk',
      title: 'Críticas o en riesgo de SLA',
      value: criticalOrSlaAtRisk,
      subtitle: 'CRITICAL, vencidas o < 20% restante',
      variant: 'kpi-variant-danger',
      icon: (
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
          <path d="M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z" />
          <line x1="12" y1="9" x2="12" y2="13" />
          <line x1="12" y1="17" x2="12.01" y2="17" />
        </svg>
      ),
    },
    {
      id: 'recently-resolved',
      title: 'Resueltas recientes',
      value: recentlyResolved,
      subtitle: hasDateFilter ? 'En el periodo filtrado' : 'Últimos 7 días',
      variant: 'kpi-variant-good',
      icon: (
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
          <path d="M22 11.08V12a10 10 0 1 1-5.93-9.14" />
          <polyline points="22 4 12 14.01 9 11.01" />
        </svg>
      ),
    },
    {
      id: 'sla-compliance',
      title: 'Cumplimiento de SLA',
      value: slaValue,
      subtitle: 'Excluye incidencias rechazadas',
      variant: slaVariantClass,
      icon: (
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
          <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z" />
          <polyline points="9 12 11 14 15 10" />
        </svg>
      ),
    },
  ];

  return (
    <section
      className={`operational-kpi-section${loading ? ' is-loading' : ''}`}
      aria-label="Indicadores generales operativos"
      aria-busy={loading ? 'true' : 'false'}
    >
      <div className="operational-kpi-grid">
        {cards.map((card) => (
          <article
            key={card.id}
            className={`operational-kpi-card ${card.variant}`}
            data-testid={`operational-kpi-${card.id}`}
          >
            <header className="operational-kpi-header">
              <span className="operational-kpi-icon-wrap" aria-hidden="true">
                {card.icon}
              </span>
              <h3 className="operational-kpi-title">{card.title}</h3>
            </header>
            <div className="operational-kpi-value">{card.value}</div>
            <p className="operational-kpi-subtitle">{card.subtitle}</p>
          </article>
        ))}
      </div>
    </section>
  );
}
