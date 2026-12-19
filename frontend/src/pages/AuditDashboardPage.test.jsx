import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import AuditDashboardPage from './AuditDashboardPage';
import * as auditService from '../services/auditService';

vi.mock('../services/auditService');

describe('AuditDashboardPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('muestra estado vacío cuando total es 0', async () => {
    auditService.fetchAuditSummary.mockResolvedValue({ total: 0, byEventType: {} });
    auditService.fetchAuditEvents.mockResolvedValue({
      content: [],
      totalElements: 0,
      totalPages: 0,
      number: 0,
      size: 10,
    });

    render(<AuditDashboardPage />);

    expect(await screen.findByTestId('audit-empty')).toBeInTheDocument();
    expect(screen.getByTestId('audit-total')).toHaveTextContent('0');
  });

  it('renderiza resumen, tabla de eventos y abre el timeline de una incidencia', async () => {
    const incidentUuid = '550e8400-e29b-41d4-a716-446655440000';
    auditService.fetchAuditSummary.mockResolvedValue({
      total: 2,
      byEventType: { INCIDENT_CREATED: 1, STATUS_CHANGED: 1 },
    });
    auditService.fetchAuditEvents.mockResolvedValue({
      content: [
        {
          eventId: 'evt-1',
          incidentPublicId: incidentUuid,
          eventType: 'INCIDENT_CREATED',
          actorEmail: 'admin@urbanpulse.es',
          actorRole: 'ADMIN',
          occurredAt: '2026-12-18T10:00:00Z',
        },
      ],
      totalElements: 1,
      totalPages: 1,
      number: 0,
      size: 10,
    });
    auditService.fetchIncidentTimeline.mockResolvedValue([
      {
        eventId: 'evt-1',
        incidentPublicId: incidentUuid,
        eventType: 'INCIDENT_CREATED',
        actorEmail: 'admin@urbanpulse.es',
        actorRole: 'ADMIN',
        occurredAt: '2026-12-18T10:00:00Z',
      },
    ]);

    render(<AuditDashboardPage />);

    expect(await screen.findByText(incidentUuid)).toBeInTheDocument();
    expect(screen.getByTestId('audit-total')).toHaveTextContent('2');

    fireEvent.click(screen.getByRole('button', { name: /Ver timeline/i }));

    await waitFor(() => {
      expect(auditService.fetchIncidentTimeline).toHaveBeenCalledWith(incidentUuid);
    });
    expect(screen.getByText(`Timeline de ${incidentUuid}`)).toBeInTheDocument();
  });
});
