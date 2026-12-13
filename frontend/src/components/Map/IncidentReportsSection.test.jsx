import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import IncidentReportsSection from './IncidentReportsSection';
import incidentService from '../../services/incidentService';

vi.mock('../../services/incidentService', () => ({
  default: {
    getIncidentReports: vi.fn(),
    confirmIncidentReport: vi.fn(),
    unlinkIncidentReport: vi.fn(),
  },
}));

describe('IncidentReportsSection', () => {
  const pendingReport = {
    id: 'report-1',
    reporterName: 'Ciudadano Uno',
    reviewStatus: 'PENDING',
    description: 'Contenedor desbordado junto al parque.',
    latitude: 36.72,
    longitude: -4.42,
    address: 'Calle Larios 1',
    createdAt: '2026-10-15T10:00:00Z',
    attachments: [],
  };

  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('lista los reportes vinculados y confirma una unificacion pendiente', async () => {
    incidentService.getIncidentReports.mockResolvedValueOnce({
      content: [pendingReport],
      totalElements: 1,
      totalPages: 1,
      page: 0,
      size: 5,
    });
    incidentService.confirmIncidentReport.mockResolvedValueOnce({
      ...pendingReport,
      reviewStatus: 'CONFIRMED',
    });

    render(<IncidentReportsSection incidentId="incident-1" />);

    await waitFor(() => {
      expect(screen.getByText('Ciudadano Uno')).toBeInTheDocument();
    });
    expect(screen.getByText(/Reportes Ciudadanos Vinculados \(1\)/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Confirmar/i }));

    await waitFor(() => {
      expect(incidentService.confirmIncidentReport).toHaveBeenCalledWith('incident-1', 'report-1');
      expect(screen.getByText('Confirmado')).toBeInTheDocument();
    });
  });

  it('desvincula un reporte y recarga el listado', async () => {
    incidentService.getIncidentReports.mockResolvedValue({
      content: [pendingReport],
      totalElements: 1,
      totalPages: 1,
      page: 0,
      size: 5,
    });
    incidentService.unlinkIncidentReport.mockResolvedValueOnce({});

    render(<IncidentReportsSection incidentId="incident-1" />);

    await waitFor(() => {
      expect(screen.getByText('Ciudadano Uno')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Desvincular/i }));

    await waitFor(() => {
      expect(incidentService.unlinkIncidentReport).toHaveBeenCalledWith('incident-1', 'report-1');
    });
    expect(incidentService.getIncidentReports).toHaveBeenCalledTimes(2);
  });

  it('muestra un error accesible si falla la carga de reportes', async () => {
    incidentService.getIncidentReports.mockRejectedValueOnce(new Error('403'));

    render(<IncidentReportsSection incidentId="incident-1" />);

    await waitFor(() => {
      expect(
        screen.getByText('No se pudieron cargar los reportes vinculados.')
      ).toBeInTheDocument();
    });
  });
});
