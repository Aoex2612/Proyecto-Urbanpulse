import { describe, it, expect } from 'vitest';
import { render, screen, within } from '@testing-library/react';
import OperationalKpiGrid from './OperationalKpiGrid';

describe('OperationalKpiGrid', () => {
  const sampleKpis = {
    activeIncidents: 24,
    pendingValidation: 5,
    assignedOrInProgress: 14,
    criticalOrSlaAtRisk: 3,
    recentlyResolved: 9,
    slaComplianceRate: 87.5,
    evaluableSlaCount: 16,
  };

  it('renderiza la sección accesible con las 6 tarjetas KPI informativas y sus valores', () => {
    render(<OperationalKpiGrid kpis={sampleKpis} />);

    const section = screen.getByRole('region', { name: 'Indicadores generales operativos' });
    expect(section).toBeInTheDocument();
    expect(section).toHaveAttribute('aria-busy', 'false');

    const activeCard = screen.getByTestId('operational-kpi-active');
    expect(within(activeCard).getByText('Incidencias activas')).toBeInTheDocument();
    expect(within(activeCard).getByText('24')).toBeInTheDocument();

    const pendingCard = screen.getByTestId('operational-kpi-pending-validation');
    expect(within(pendingCard).getByText('Pendientes de validar')).toBeInTheDocument();
    expect(within(pendingCard).getByText('5')).toBeInTheDocument();

    const assignedCard = screen.getByTestId('operational-kpi-assigned-in-progress');
    expect(within(assignedCard).getByText('Asignadas / en progreso')).toBeInTheDocument();
    expect(within(assignedCard).getByText('14')).toBeInTheDocument();

    const criticalCard = screen.getByTestId('operational-kpi-critical-sla-risk');
    expect(within(criticalCard).getByText('Críticas o en riesgo de SLA')).toBeInTheDocument();
    expect(within(criticalCard).getByText('3')).toBeInTheDocument();
    expect(
      within(criticalCard).getByText('CRITICAL, vencidas o < 20% restante')
    ).toBeInTheDocument();

    const resolvedCard = screen.getByTestId('operational-kpi-recently-resolved');
    expect(within(resolvedCard).getByText('Resueltas recientes')).toBeInTheDocument();
    expect(within(resolvedCard).getByText('9')).toBeInTheDocument();
    expect(within(resolvedCard).getByText('Últimos 7 días')).toBeInTheDocument();

    const slaCard = screen.getByTestId('operational-kpi-sla-compliance');
    expect(within(slaCard).getByText('Cumplimiento de SLA')).toBeInTheDocument();
    expect(within(slaCard).getByText('87,5 %')).toBeInTheDocument();
  });

  it('muestra el subtítulo dinámico "En el periodo filtrado" cuando hasDateFilter es true', () => {
    render(<OperationalKpiGrid kpis={sampleKpis} hasDateFilter={true} />);

    const resolvedCard = screen.getByTestId('operational-kpi-recently-resolved');
    expect(within(resolvedCard).getByText('En el periodo filtrado')).toBeInTheDocument();
    expect(within(resolvedCard).queryByText('Últimos 7 días')).not.toBeInTheDocument();
  });

  it('muestra "—" en Cumplimiento de SLA cuando slaComplianceRate es null o no hay datos evaluables', () => {
    const { rerender } = render(
      <OperationalKpiGrid
        kpis={{ ...sampleKpis, slaComplianceRate: null, evaluableSlaCount: 0 }}
      />
    );

    const slaCard = screen.getByTestId('operational-kpi-sla-compliance');
    expect(within(slaCard).getByText('—')).toBeInTheDocument();

    rerender(
      <OperationalKpiGrid
        kpis={{ ...sampleKpis, slaComplianceRate: 100, evaluableSlaCount: 0 }}
      />
    );
    expect(within(slaCard).getByText('—')).toBeInTheDocument();
  });

  it('resiste kpis nulos mostrando ceros y "—" sin errores', () => {
    render(<OperationalKpiGrid kpis={null} />);

    expect(screen.getAllByText('0')).toHaveLength(5);
    expect(
      within(screen.getByTestId('operational-kpi-sla-compliance')).getByText('—')
    ).toBeInTheDocument();
  });

  it('refleja el estado de carga mediante aria-busy="true"', () => {
    render(<OperationalKpiGrid kpis={sampleKpis} loading={true} />);

    const section = screen.getByRole('region', { name: 'Indicadores generales operativos' });
    expect(section).toHaveAttribute('aria-busy', 'true');
  });

  it('mantiene las tarjetas estrictamente informativas sin botones, enlaces ni elementos interactivos (RF-18)', () => {
    const { container } = render(<OperationalKpiGrid kpis={sampleKpis} />);

    expect(container.querySelectorAll('button')).toHaveLength(0);
    expect(container.querySelectorAll('a')).toHaveLength(0);
    expect(container.querySelectorAll('[role="button"]')).toHaveLength(0);
    expect(container.querySelectorAll('article')).toHaveLength(6);
  });
});
