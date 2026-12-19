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

  it('pagina el listado de reportes vinculados', async () => {
    incidentService.getIncidentReports
      .mockResolvedValueOnce({
        content: [pendingReport],
        totalElements: 6,
        totalPages: 2,
        page: 0,
        size: 5,
      })
      .mockResolvedValueOnce({
        content: [{ ...pendingReport, id: 'report-6', reporterName: 'Ciudadano Seis' }],
        totalElements: 6,
        totalPages: 2,
        page: 1,
        size: 5,
      });

    render(<IncidentReportsSection incidentId="incident-1" />);

    await waitFor(() => {
      expect(screen.getByText('Ciudadano Uno')).toBeInTheDocument();
    });
    expect(screen.getByText('Pagina 1 de 2')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Siguiente/i }));

    await waitFor(() => {
      expect(incidentService.getIncidentReports).toHaveBeenLastCalledWith('incident-1', {
        page: 1,
        size: 5,
      });
    });
    expect(await screen.findByText('Ciudadano Seis')).toBeInTheDocument();
    expect(screen.getByText('Pagina 2 de 2')).toBeInTheDocument();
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

  it('retrocede a la pagina anterior al desvincular el ultimo reporte de la ultima pagina', async () => {
    incidentService.getIncidentReports
      .mockResolvedValueOnce({
        content: [pendingReport],
        totalElements: 6,
        totalPages: 2,
        page: 0,
        size: 5,
      })
      .mockResolvedValueOnce({
        content: [{ ...pendingReport, id: 'report-6', reporterName: 'Ciudadano Seis' }],
        totalElements: 6,
        totalPages: 2,
        page: 1,
        size: 5,
      })
      .mockResolvedValueOnce({
        content: [pendingReport],
        totalElements: 5,
        totalPages: 1,
        page: 0,
        size: 5,
      });
    incidentService.unlinkIncidentReport.mockResolvedValueOnce({ id: 'incident-2' });

    render(<IncidentReportsSection incidentId="incident-1" />);

    await waitFor(() => {
      expect(screen.getByText('Ciudadano Uno')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Siguiente/i }));

    expect(await screen.findByText('Ciudadano Seis')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Desvincular' }));

    await waitFor(() => {
      expect(incidentService.unlinkIncidentReport).toHaveBeenCalledWith('incident-1', 'report-6');
    });

    await waitFor(() => {
      expect(incidentService.getIncidentReports).toHaveBeenLastCalledWith('incident-1', {
        page: 0,
        size: 5,
      });
    });
    expect(await screen.findByText('Ciudadano Uno')).toBeInTheDocument();
  });

  it('en modo readOnly oculta los botones de confirmar y desvincular manteniendo el listado paginado visible', async () => {
    incidentService.getIncidentReports.mockResolvedValueOnce({
      content: [
        {
          ...pendingReport,
          attachments: [
            { id: 'att-1', fileName: 'evidencia.jpg', fileUrl: '/files/evidencia.jpg' },
          ],
        },
      ],
      totalElements: 6,
      totalPages: 2,
      page: 0,
      size: 5,
    });

    render(<IncidentReportsSection incidentId="incident-1" readOnly={true} />);

    await waitFor(() => {
      expect(screen.getByText('Ciudadano Uno')).toBeInTheDocument();
    });

    expect(screen.getByText('Contenedor desbordado junto al parque.')).toBeInTheDocument();
    expect(screen.getByAltText('evidencia.jpg')).toBeInTheDocument();
    expect(screen.getByText('Pagina 1 de 2')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Confirmar/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Desvincular/i })).not.toBeInTheDocument();
  });
});
