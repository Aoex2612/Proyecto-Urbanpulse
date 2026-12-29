/**
 * @fileoverview Pruebas de integración de la vista OperationalDashboardPage (Feature 016, RF-1 a RF-39).
 * Verifica los flujos completos para OPERATOR, ADMIN y TECHNICIAN, la sincronización entre KPIs,
 * mapa y listado paginado, debounce de 300 ms en texto y mapa, validación de fechas, descarte
 * silencioso de cancelaciones (AbortError/ERR_CANCELED), estados vacíos diferenciados, detalle
 * en modo solo lectura con degradación de contexto externo AEMET/EMT, fallos locales vs. error
 * global con reintento manual y ausencia de refresco automático (setInterval).
 */

import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, fireEvent, waitFor, act, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import OperationalDashboardPage from './OperationalDashboardPage';
import operationalDashboardService from '../services/operationalDashboardService';
import triageService from '../services/triageService';
import incidentService from '../services/incidentService';
import authService from '../services/authService';

vi.mock('../components/Navbar', () => ({
  default: () => <nav data-testid="navbar">Navbar</nav>,
}));

vi.mock('../components/Map', async () => {
  const actual = await vi.importActual('../components/Map');
  return {
    ...actual,
    IncidentsMap: ({
      clusters = [],
      incidents = [],
      emptyMessage,
      onViewportChange,
      onSelectIncident,
    }) => (
      <div data-testid="incidents-map">
        <span data-testid="map-empty-message">
          {clusters.length === 0 && incidents.length === 0 ? emptyMessage : ''}
        </span>
        <button
          type="button"
          data-testid="simulate-viewport-change"
          onClick={() =>
            onViewportChange?.({
              minLat: 36.71,
              maxLat: 36.76,
              minLng: -4.46,
              maxLng: -4.39,
              zoom: 15,
            })
          }
        >
          Mover mapa
        </button>
        {incidents.map((inc) => (
          <button
            key={inc.publicId ?? inc.id}
            type="button"
            data-testid={`map-marker-${inc.publicId ?? inc.id}`}
            onClick={() => onSelectIncident?.(inc)}
          >
            {inc.title}
          </button>
        ))}
      </div>
    ),
  };
});

vi.mock('../services/operationalDashboardService', () => ({
  default: {
    getOperationalKpis: vi.fn(),
    getOperationalMapClusters: vi.fn(),
    getOperationalIncidentsPage: vi.fn(),
    getOperationalIncidentById: vi.fn(),
  },
}));

vi.mock('../services/triageService', () => ({
  default: {
    getDepartments: vi.fn(),
    getComments: vi.fn(),
  },
}));

vi.mock('../services/incidentService', () => ({
  default: {
    getIncidentAttachments: vi.fn(),
    getIncidentExternalContext: vi.fn(),
    getIncidentHistory: vi.fn(),
    getIncidentReports: vi.fn(),
  },
}));

vi.mock('../services/authService', () => ({
  default: {
    getUser: vi.fn(),
    getCurrentUser: vi.fn(),
    hasAnyRole: vi.fn(),
  },
}));

const MOCK_KPIS = {
  activeIncidents: 14,
  pendingValidation: 4,
  assignedOrInProgress: 7,
  criticalOrSlaAtRisk: 3,
  recentlyResolved: 5,
  slaComplianceRate: 86.4,
  evaluableSlaCount: 12,
  totalFilteredIncidents: 14,
};

const MOCK_INCIDENT_1 = {
  id: 101,
  publicId: 'inc-101',
  title: 'Farola fundida en Calle Larios',
  description: 'Luminaria apagada desde hace dos noches',
  category: 'ALUMBRADO',
  status: 'ASSIGNED',
  priority: 'HIGH',
  district: 'Centro',
  latitude: 36.7201,
  longitude: -4.4216,
  createdAt: '2026-03-10T09:15:00Z',
};

const MOCK_MAP_RESPONSE = {
  mode: 'MARKERS',
  totalElements: 1,
  clusters: [],
  incidents: [MOCK_INCIDENT_1],
  truncated: false,
};

const MOCK_PAGE_RESPONSE = {
  content: [MOCK_INCIDENT_1],
  page: 0,
  size: 10,
  totalElements: 1,
  totalPages: 2,
};

const MOCK_DEPARTMENTS = [
  { id: 'dept-1', publicId: 'dept-1', name: 'Alumbrado Público' },
  { id: 'dept-2', publicId: 'dept-2', name: 'Vías y Obras' },
];

const renderPage = () =>
  render(
    <MemoryRouter>
      <OperationalDashboardPage />
    </MemoryRouter>
  );

describe('OperationalDashboardPage — Integración de vista', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.useRealTimers();

    authService.getUser.mockReturnValue({ id: 1, role: 'OPERATOR', fullName: 'Operador' });
    authService.getCurrentUser.mockReturnValue({ id: 1, role: 'OPERATOR', fullName: 'Operador' });
    authService.hasAnyRole.mockReturnValue(true);

    triageService.getDepartments.mockResolvedValue(MOCK_DEPARTMENTS);
    triageService.getComments.mockResolvedValue([]);

    incidentService.getIncidentAttachments.mockResolvedValue([]);
    incidentService.getIncidentExternalContext.mockResolvedValue(null);
    incidentService.getIncidentHistory.mockResolvedValue([]);
    incidentService.getIncidentReports.mockResolvedValue({ content: [], totalElements: 0, totalPages: 0 });

    operationalDashboardService.getOperationalKpis.mockResolvedValue(MOCK_KPIS);
    operationalDashboardService.getOperationalMapClusters.mockResolvedValue(MOCK_MAP_RESPONSE);
    operationalDashboardService.getOperationalIncidentsPage.mockResolvedValue(MOCK_PAGE_RESPONSE);
    operationalDashboardService.getOperationalIncidentById.mockResolvedValue(MOCK_INCIDENT_1);
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  it('completa el flujo de OPERATOR: carga inicial, departamentos, 6 KPIs, sin "Mis asignadas" y paginación independiente', async () => {
    renderPage();

    expect(screen.getByRole('heading', { name: 'Dashboard Operativo' })).toBeInTheDocument();
    expect(screen.getByText('Supervisión global de la ciudad')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Ir al Panel de Operador' })).toHaveAttribute(
      'href',
      '/operator-panel'
    );

    await waitFor(() => {
      expect(operationalDashboardService.getOperationalKpis).toHaveBeenCalledTimes(1);
      expect(operationalDashboardService.getOperationalMapClusters).toHaveBeenCalledTimes(1);
      expect(operationalDashboardService.getOperationalIncidentsPage).toHaveBeenCalledTimes(1);
    });

    expect(triageService.getDepartments).toHaveBeenCalledTimes(1);
    expect(screen.getByLabelText(/Departamento:/i)).toBeInTheDocument();
    expect(screen.queryByText('Mis asignadas')).not.toBeInTheDocument();

    // 6 tarjetas KPI informativas
    expect(screen.getByText('Incidencias activas')).toBeInTheDocument();
    expect(screen.getByText('Pendientes de validar')).toBeInTheDocument();
    expect(screen.getByText('Asignadas / en progreso')).toBeInTheDocument();
    expect(screen.getByText('Críticas o en riesgo de SLA')).toBeInTheDocument();
    expect(screen.getByText('Resueltas recientes')).toBeInTheDocument();
    expect(screen.getByText('Cumplimiento de SLA')).toBeInTheDocument();
    expect(screen.getByText('86,4 %')).toBeInTheDocument();

    // Paginación recarga únicamente el listado
    const nextPageBtn = screen.getByRole('button', { name: 'Página siguiente' });
    fireEvent.click(nextPageBtn);

    await waitFor(() => {
      expect(operationalDashboardService.getOperationalIncidentsPage).toHaveBeenCalledTimes(2);
    });
    expect(operationalDashboardService.getOperationalIncidentsPage).toHaveBeenLastCalledWith(
      expect.any(Object),
      1,
      10,
      expect.objectContaining({ signal: expect.any(AbortSignal) })
    );
    expect(operationalDashboardService.getOperationalKpis).toHaveBeenCalledTimes(1);
    expect(operationalDashboardService.getOperationalMapClusters).toHaveBeenCalledTimes(1);
  });

  it('completa el flujo de ADMIN con supervisión global y acceso a departamentos', async () => {
    authService.getUser.mockReturnValue({ id: 2, role: 'ADMIN', fullName: 'Admin' });
    authService.getCurrentUser.mockReturnValue({ id: 2, role: 'ADMIN', fullName: 'Admin' });

    renderPage();

    expect(screen.getByText('Supervisión global de la ciudad')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Ir al Panel de Operador' })).toHaveAttribute(
      'href',
      '/operator-panel'
    );

    await waitFor(() => {
      expect(triageService.getDepartments).toHaveBeenCalledTimes(1);
    });
    expect(screen.getByLabelText(/Departamento:/i)).toBeInTheDocument();
    expect(screen.queryByText('Mis asignadas')).not.toBeInTheDocument();
  });

  it('completa el flujo de TECHNICIAN: ámbito "Mis asignadas" bloqueado, sin departamento, Pendientes en 0 y estado vacío', async () => {
    authService.getUser.mockReturnValue({ id: 3, role: 'TECHNICIAN', fullName: 'Técnico' });
    authService.getCurrentUser.mockReturnValue({ id: 3, role: 'TECHNICIAN', fullName: 'Técnico' });

    operationalDashboardService.getOperationalKpis.mockResolvedValue({
      activeIncidents: 0,
      pendingValidation: 0,
      assignedOrInProgress: 0,
      criticalOrSlaAtRisk: 0,
      recentlyResolved: 0,
      slaComplianceRate: null,
      evaluableSlaCount: 0,
      totalFilteredIncidents: 0,
    });
    operationalDashboardService.getOperationalMapClusters.mockResolvedValue({
      mode: 'MARKERS',
      totalElements: 0,
      clusters: [],
      incidents: [],
      truncated: false,
    });
    operationalDashboardService.getOperationalIncidentsPage.mockResolvedValue({
      content: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
    });

    renderPage();

    expect(screen.getByText('Mis incidencias asignadas')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Ir a Mis Asignaciones' })).toHaveAttribute(
      'href',
      '/operator-panel'
    );

    await waitFor(() => {
      expect(operationalDashboardService.getOperationalKpis).toHaveBeenCalledTimes(1);
    });

    expect(triageService.getDepartments).not.toHaveBeenCalled();
    expect(screen.queryByLabelText(/Departamento:/i)).not.toBeInTheDocument();

    const lockedScope = screen.getByText('Mis asignadas');
    expect(lockedScope).toHaveAttribute('aria-disabled', 'true');

    // Al limpiar filtros se conserva el ámbito bloqueado
    fireEvent.click(screen.getByRole('button', { name: 'Limpiar filtros' }));
    expect(screen.getByText('Mis asignadas')).toHaveAttribute('aria-disabled', 'true');

    expect(screen.getByText('Pendientes de validar')).toBeInTheDocument();
    expect(screen.getByText('—')).toBeInTheDocument();
    expect(screen.getAllByText('No tienes incidencias asignadas actualmente').length).toBeGreaterThanOrEqual(1);
  });

  it('aplica debounce de 300 ms en búsqueda por texto y en movimiento del mapa, manteniendo KPIs y listado independientes del mapa', async () => {
    vi.useFakeTimers();

    renderPage();

    await act(async () => {
      await Promise.resolve();
    });

    expect(operationalDashboardService.getOperationalKpis).toHaveBeenCalledTimes(1);
    expect(operationalDashboardService.getOperationalMapClusters).toHaveBeenCalledTimes(1);
    expect(operationalDashboardService.getOperationalIncidentsPage).toHaveBeenCalledTimes(1);

    // Debounce de 300 ms en texto libre
    const searchInput = screen.getByLabelText('Buscar:');
    fireEvent.change(searchInput, { target: { value: 'far' } });
    fireEvent.change(searchInput, { target: { value: 'farola' } });

    await act(async () => {
      vi.advanceTimersByTime(299);
    });
    expect(operationalDashboardService.getOperationalKpis).toHaveBeenCalledTimes(1);

    await act(async () => {
      vi.advanceTimersByTime(1);
      await Promise.resolve();
    });

    expect(operationalDashboardService.getOperationalKpis).toHaveBeenCalledTimes(2);
    expect(operationalDashboardService.getOperationalKpis).toHaveBeenLastCalledWith(
      expect.objectContaining({ text: 'farola' }),
      expect.any(Object)
    );
    expect(operationalDashboardService.getOperationalMapClusters).toHaveBeenCalledTimes(2);
    expect(operationalDashboardService.getOperationalIncidentsPage).toHaveBeenCalledTimes(2);

    // Debounce de 300 ms en movimiento del mapa + independencia respecto a KPIs y listado
    fireEvent.click(screen.getByTestId('simulate-viewport-change'));

    await act(async () => {
      vi.advanceTimersByTime(299);
    });
    expect(operationalDashboardService.getOperationalMapClusters).toHaveBeenCalledTimes(2);

    await act(async () => {
      vi.advanceTimersByTime(1);
      await Promise.resolve();
    });

    expect(operationalDashboardService.getOperationalMapClusters).toHaveBeenCalledTimes(3);
    expect(operationalDashboardService.getOperationalKpis).toHaveBeenCalledTimes(2);
    expect(operationalDashboardService.getOperationalIncidentsPage).toHaveBeenCalledTimes(2);
  });

  it('soporta fechas parciales, mismo día inclusivo y bloquea fechas invertidas sin lanzar peticiones HTTP', async () => {
    renderPage();

    await waitFor(() => {
      expect(operationalDashboardService.getOperationalKpis).toHaveBeenCalledTimes(1);
    });

    const startInput = screen.getByLabelText('Desde:');
    const endInput = screen.getByLabelText('Hasta:');

    // Solo fecha de inicio (rango parcial)
    fireEvent.change(startInput, { target: { value: '2026-03-01' } });

    await waitFor(() => {
      expect(operationalDashboardService.getOperationalKpis).toHaveBeenCalledTimes(2);
    });
    expect(operationalDashboardService.getOperationalKpis).toHaveBeenLastCalledWith(
      expect.objectContaining({
        start: '2026-03-01T00:00:00.000Z',
        end: undefined,
      }),
      expect.any(Object)
    );

    // Mismo día inclusivo
    fireEvent.change(endInput, { target: { value: '2026-03-01' } });

    await waitFor(() => {
      expect(operationalDashboardService.getOperationalKpis).toHaveBeenCalledTimes(3);
    });
    expect(operationalDashboardService.getOperationalKpis).toHaveBeenLastCalledWith(
      expect.objectContaining({
        start: '2026-03-01T00:00:00.000Z',
        end: '2026-03-01T23:59:59.999Z',
      }),
      expect.any(Object)
    );

    // Rango invertido: inicio > fin -> aviso inline sin peticiones HTTP
    fireEvent.change(startInput, { target: { value: '2026-03-10' } });

    expect(
      screen.getByText(
        'El rango de fechas no es válido: la fecha de inicio no puede ser posterior a la fecha de fin.'
      )
    ).toHaveAttribute('role', 'alert');
    expect(operationalDashboardService.getOperationalKpis).toHaveBeenCalledTimes(3);
    expect(operationalDashboardService.getOperationalMapClusters).toHaveBeenCalledTimes(3);
    expect(operationalDashboardService.getOperationalIncidentsPage).toHaveBeenCalledTimes(3);
  });

  it('descarta silenciosamente cancelaciones (AbortError y ERR_CANCELED) sin activar el error global', async () => {
    const abortError = new Error('Aborted');
    abortError.name = 'AbortError';

    const canceledError = new Error('Canceled');
    canceledError.code = 'ERR_CANCELED';

    operationalDashboardService.getOperationalKpis.mockRejectedValueOnce(abortError);
    operationalDashboardService.getOperationalMapClusters.mockRejectedValueOnce(canceledError);

    renderPage();

    await waitFor(() => {
      expect(operationalDashboardService.getOperationalIncidentsPage).toHaveBeenCalledTimes(1);
    });

    expect(screen.queryByText('No se pudo cargar el Dashboard Operativo')).not.toBeInTheDocument();
  });

  it('muestra aviso diferenciado de área visible vacía cuando existen resultados globales frente a estado vacío global', async () => {
    operationalDashboardService.getOperationalMapClusters.mockResolvedValueOnce({
      mode: 'MARKERS',
      totalElements: 0,
      clusters: [],
      incidents: [],
      truncated: false,
    });
    operationalDashboardService.getOperationalIncidentsPage.mockResolvedValueOnce({
      content: [MOCK_INCIDENT_1],
      page: 0,
      size: 10,
      totalElements: 5,
      totalPages: 1,
    });

    renderPage();

    await waitFor(() => {
      expect(screen.getByTestId('map-empty-message')).toHaveTextContent(
        'No hay incidencias en el área visible del mapa'
      );
    });

    // Ahora estado vacío global (0 resultados filtrados)
    operationalDashboardService.getOperationalKpis.mockResolvedValueOnce({
      ...MOCK_KPIS,
      activeIncidents: 0,
      totalFilteredIncidents: 0,
    });
    operationalDashboardService.getOperationalMapClusters.mockResolvedValueOnce({
      mode: 'MARKERS',
      totalElements: 0,
      clusters: [],
      incidents: [],
      truncated: false,
    });
    operationalDashboardService.getOperationalIncidentsPage.mockResolvedValueOnce({
      content: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
    });

    fireEvent.click(screen.getByRole('button', { name: /Actualizar datos del Dashboard Operativo/i }));

    await waitFor(() => {
      expect(screen.getByTestId('map-empty-message')).toHaveTextContent(
        'No hay incidencias para los filtros activos'
      );
    });
  });

  it('abre el detalle en modo readOnly=true desde listado y mapa, degrada fallo AEMET/EMT y maneja fallo local de detalle con reintento', async () => {
    incidentService.getIncidentExternalContext.mockRejectedValue(new Error('AEMET timeout'));

    renderPage();

    await waitFor(() => {
      expect(screen.getByTestId('map-marker-101')).toBeInTheDocument();
    });

    // 1) Abrir desde el listado en modo solo lectura con fallo de contexto externo AEMET/EMT degradado
    const listItemBtn = screen.getByRole('button', {
      name: 'Ver detalle de Farola fundida en Calle Larios',
    });
    fireEvent.click(listItemBtn);

    await waitFor(() => {
      expect(operationalDashboardService.getOperationalIncidentById).toHaveBeenCalledWith(
        'inc-101',
        expect.objectContaining({ signal: expect.any(AbortSignal) })
      );
    });

    const dialog = await screen.findByRole('dialog');
    expect(dialog).toBeInTheDocument();
    expect(within(dialog).getByRole('link', { name: 'Ir al Panel de Operador' })).toBeInTheDocument();
    expect(within(dialog).getByText('Sin datos meteorológicos disponibles.')).toBeInTheDocument();
    expect(within(dialog).getByText('Sin datos de EMT disponibles.')).toBeInTheDocument();
    // Modo readOnly: no existe formulario de publicación de comentarios
    expect(within(dialog).queryByPlaceholderText(/Escribe un comentario/i)).not.toBeInTheDocument();
    expect(screen.queryByText('No se pudo cargar el Dashboard Operativo')).not.toBeInTheDocument();

    // Cerrar modal
    fireEvent.click(within(dialog).getByRole('button', { name: 'Cerrar' }));
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });

    // 2) Fallo local al abrir desde el mapa + reintento exitoso sin activar error global
    operationalDashboardService.getOperationalIncidentById
      .mockRejectedValueOnce(new Error('Error temporal'))
      .mockResolvedValueOnce(MOCK_INCIDENT_1);

    fireEvent.click(screen.getByTestId('map-marker-101'));

    expect(
      await screen.findByText('No se pudo cargar el detalle de la incidencia seleccionada.')
    ).toBeInTheDocument();
    expect(screen.queryByText('No se pudo cargar el Dashboard Operativo')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }));

    expect(await screen.findByRole('dialog')).toBeInTheDocument();
    expect(screen.queryByText('No se pudo cargar el Dashboard Operativo')).not.toBeInTheDocument();
  });

  it('degrada localmente el fallo del catálogo de departamentos sin activar el error global', async () => {
    triageService.getDepartments.mockRejectedValueOnce(new Error('Error departamentos'));

    renderPage();

    const deptAlert = await screen.findByText('No se pudo cargar el catálogo de departamentos.');
    expect(deptAlert).toHaveAttribute('role', 'alert');
    expect(screen.getByLabelText(/Departamento:/i)).toBeDisabled();
    expect(screen.queryByText('No se pudo cargar el Dashboard Operativo')).not.toBeInTheDocument();
  });

  it('activa error global si falla KPIs, mapa o listado y permite reintentar conservando filtros', async () => {
    renderPage();

    await waitFor(() => {
      expect(operationalDashboardService.getOperationalKpis).toHaveBeenCalledTimes(1);
    });

    // Aplicar un filtro de estado que falla en KPIs
    operationalDashboardService.getOperationalKpis.mockRejectedValueOnce(new Error('Backend 500'));
    const statusSelect = screen.getByLabelText('Estado:');
    fireEvent.change(statusSelect, { target: { value: 'ASSIGNED' } });

    expect(await screen.findByText('No se pudo cargar el Dashboard Operativo')).toBeInTheDocument();
    expect(statusSelect).toHaveValue('ASSIGNED');

    // Reintentar con éxito conservando el filtro seleccionado
    operationalDashboardService.getOperationalKpis.mockResolvedValueOnce(MOCK_KPIS);
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }));

    await waitFor(() => {
      expect(screen.queryByText('No se pudo cargar el Dashboard Operativo')).not.toBeInTheDocument();
    });
    expect(operationalDashboardService.getOperationalKpis).toHaveBeenLastCalledWith(
      expect.objectContaining({ status: 'ASSIGNED' }),
      expect.any(Object)
    );
  });

  it('no registra refrescos automáticos periódicos mediante setInterval (RF-35)', async () => {
    vi.useFakeTimers();
    const setIntervalSpy = vi.spyOn(globalThis, 'setInterval');

    renderPage();

    await act(async () => {
      await Promise.resolve();
    });

    expect(operationalDashboardService.getOperationalKpis).toHaveBeenCalledTimes(1);

    await act(async () => {
      vi.advanceTimersByTime(60000);
      await Promise.resolve();
    });

    expect(setIntervalSpy).not.toHaveBeenCalled();
    expect(operationalDashboardService.getOperationalKpis).toHaveBeenCalledTimes(1);
  });

  it('usa kpis.totalFilteredIncidents como fallback cuando listTotalElements es 0 al calcular el mensaje de mapa vacío', async () => {
    operationalDashboardService.getOperationalKpis.mockResolvedValueOnce({
      ...MOCK_KPIS,
      totalFilteredIncidents: 7,
    });
    operationalDashboardService.getOperationalMapClusters.mockResolvedValueOnce({
      mode: 'MARKERS',
      totalElements: 0,
      clusters: [],
      incidents: [],
      truncated: false,
    });
    operationalDashboardService.getOperationalIncidentsPage.mockResolvedValueOnce({
      content: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
    });

    renderPage();

    await waitFor(() => {
      expect(screen.getByTestId('map-empty-message')).toHaveTextContent(
        'No hay incidencias en el área visible del mapa'
      );
    });
  });
});
