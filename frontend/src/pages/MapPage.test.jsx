/**
 * @fileoverview Pruebas de integración de la vista del Mapa de Incidencias (`MapPage`).
 * Valida el RBAC de los filtros avanzados, la busqueda multicriterio con debounce,
 * el aviso de ausencia de resultados (RF-14) y la conservacion de filtros ante modales (RF-15).
 */

import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import MapPage from './MapPage';
import incidentService from '../services/incidentService';
import triageService from '../services/triageService';
import logger from '../utils/logger';

vi.mock('../utils/logger', () => ({
  default: {
    error: vi.fn(),
    warn: vi.fn(),
    info: vi.fn(),
  },
}));

vi.mock('../components/Map', () => ({
  IncidentsMap: ({ incidents, onSelectIncident }) => (
    <div data-testid="map-markers" data-incidents={JSON.stringify(incidents)}>
      <span data-testid="map-titles">{incidents.map((incident) => incident.title).join('|')}</span>
      <button type="button" onClick={() => onSelectIncident(incidents[0])}>
        Abrir detalle
      </button>
    </div>
  ),
  CreateIncidentModal: () => null,
  MapDateFilter: () => null,
  IncidentDetailModal: ({ incident, onClose }) => (
    <div role="dialog" aria-label="Detalle de incidencia">
      <span>{incident?.title}</span>
      <button type="button" onClick={onClose}>
        Cerrar detalle
      </button>
    </div>
  ),
}));

vi.mock('../services/incidentService', () => ({
  default: {
    getAllIncidents: vi.fn(),
    getMapIncidents: vi.fn(),
    getIncidentById: vi.fn(),
    searchIncidents: vi.fn(),
  },
}));

vi.mock('../services/triageService', () => ({
  default: {
    getDepartments: vi.fn(),
  },
}));

let mockUser = { role: 'CITIZEN', fullName: 'Ciudadano Test' };

vi.mock('../services/authService', () => ({
  default: {
    getCurrentUser: vi.fn(() => mockUser),
    getUser: vi.fn(() => mockUser),
    hasAnyRole: vi.fn(
      (roles) => Boolean(mockUser?.role) && roles.includes(mockUser.role)
    ),
    logout: vi.fn(),
  },
}));

describe('MapPage — filtros avanzados y RBAC', () => {
  const recent = new Date().toISOString();

  const mockIncidents = [
    {
      id: 'inc-centro',
      title: 'Bache en el Centro',
      description: 'Hoyo en calzada del distrito Centro.',
      category: 'Vías Públicas',
      priority: 'HIGH',
      status: 'REPORTED',
      district: 'Centro',
      latitude: 36.7213,
      longitude: -4.4214,
      createdAt: recent,
      activeAssignments: [],
    },
    {
      id: 'inc-este',
      title: 'Farola fundida en el Este',
      description: 'Luminaria apagada en el distrito Este.',
      category: 'Alumbrado',
      priority: 'LOW',
      status: 'VALIDATED',
      district: 'Este',
      latitude: 36.73,
      longitude: -4.4,
      createdAt: recent,
      activeAssignments: [
        {
          id: 'asig-1',
          departmentId: 'uuid-limpieza',
          departmentName: 'Limpieza Urbana',
          isActive: true,
        },
      ],
    },
  ];

  beforeEach(() => {
    vi.clearAllMocks();
    mockUser = { role: 'CITIZEN', fullName: 'Ciudadano Test' };
    incidentService.getMapIncidents.mockResolvedValue(mockIncidents);
    incidentService.getIncidentById.mockResolvedValue({
      ...mockIncidents[0],
      title: 'Bache en el Centro (detalle completo)',
      description: 'Descripcion completa del bache del distrito Centro.',
    });
    incidentService.searchIncidents.mockResolvedValue(mockIncidents);
    triageService.getDepartments.mockResolvedValue([]);
  });

  const renderMap = () =>
    render(
      <MemoryRouter>
        <MapPage />
      </MemoryRouter>
    );

  it('para CITIZEN solo muestra el filtro de distrito y no carga departamentos', async () => {
    renderMap();

    expect(await screen.findByLabelText(/Distrito:/i)).toBeInTheDocument();
    expect(screen.queryByLabelText(/Prioridad:/i)).not.toBeInTheDocument();
    expect(screen.queryByLabelText(/Departamento:/i)).not.toBeInTheDocument();
    expect(triageService.getDepartments).not.toHaveBeenCalled();
  });

  it('para OPERATOR muestra distrito, prioridad y departamento con el catalogo cargado', async () => {
    mockUser = { role: 'OPERATOR', fullName: 'Operador Test' };
    triageService.getDepartments.mockResolvedValue([
      { id: 'uuid-limpieza', name: 'Limpieza Urbana' },
    ]);

    renderMap();

    expect(await screen.findByLabelText(/Distrito:/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/Prioridad:/i)).toBeInTheDocument();
    const departmentSelect = screen.getByLabelText(/Departamento:/i);

    await waitFor(() => {
      expect(triageService.getDepartments).toHaveBeenCalled();
      expect(departmentSelect).toContainElement(
        screen.getByRole('option', { name: 'Limpieza Urbana' })
      );
    });
  });

  it('filtra con getMapIncidents (no searchIncidents) y conserva el DTO ligero', async () => {
    mockUser = { role: 'OPERATOR', fullName: 'Operador Test' };

    renderMap();

    await screen.findByLabelText(/Distrito:/i);

    fireEvent.change(screen.getByLabelText(/Distrito:/i), { target: { value: 'Centro' } });
    fireEvent.change(screen.getByLabelText(/Departamento:/i), {
      target: { value: 'unassigned' },
    });

    await waitFor(
      () => {
        expect(incidentService.getMapIncidents).toHaveBeenCalledWith({
          text: undefined,
          category: undefined,
          status: undefined,
          district: 'Centro',
          priority: undefined,
          departmentId: undefined,
          unassignedDepartment: true,
        });
      },
      { timeout: 3000 }
    );
    expect(incidentService.searchIncidents).not.toHaveBeenCalled();
  });

  it('muestra el aviso de RF-14 cuando la busqueda ligera no devuelve resultados', async () => {
    incidentService.getMapIncidents
      .mockResolvedValueOnce(mockIncidents)
      .mockResolvedValueOnce([]);

    renderMap();

    await screen.findByLabelText(/Distrito:/i);
    fireEvent.change(screen.getByLabelText(/Distrito:/i), { target: { value: 'Centro' } });

    expect(
      await screen.findByText(/No se encontraron incidencias con los filtros aplicados/i)
    ).toBeInTheDocument();
  });

  it('registra en el logger el fallo al cargar el catalogo de departamentos', async () => {
    mockUser = { role: 'OPERATOR', fullName: 'Operador Test' };
    const error = new Error('Catalogo no disponible');
    triageService.getDepartments.mockRejectedValue(error);

    renderMap();

    await waitFor(() => {
      expect(logger.error).toHaveBeenCalledWith(
        expect.stringContaining('departamentos'),
        expect.objectContaining({
          operation: 'getDepartments',
          error,
        })
      );
    });
  });

  it('registra en el logger el fallo de la busqueda multicriterio del mapa', async () => {
    const error = new Error('Busqueda no disponible');
    incidentService.getMapIncidents
      .mockResolvedValueOnce(mockIncidents)
      .mockRejectedValueOnce(error);

    renderMap();

    await screen.findByLabelText(/Distrito:/i);
    fireEvent.change(screen.getByLabelText(/Distrito:/i), { target: { value: 'Centro' } });

    await waitFor(
      () => {
        expect(logger.error).toHaveBeenCalledWith(
          expect.stringContaining('busqueda multicriterio del mapa'),
          expect.objectContaining({
            operation: 'getMapIncidents',
            error,
          })
        );
      },
      { timeout: 3000 }
    );
  });

  it('conserva el distrito seleccionado al abrir y cerrar el modal de detalle (RF-15)', async () => {
    mockUser = { role: 'OPERATOR', fullName: 'Operador Test' };

    renderMap();

    await screen.findByLabelText(/Distrito:/i);
    const districtSelect = screen.getByLabelText(/Distrito:/i);
    fireEvent.change(districtSelect, { target: { value: 'Centro' } });
    expect(districtSelect).toHaveValue('Centro');

    fireEvent.click(screen.getByRole('button', { name: 'Abrir detalle' }));
    expect(
      await screen.findByRole('dialog', { name: 'Detalle de incidencia' })
    ).toBeInTheDocument();
    expect(screen.getByText('Bache en el Centro (detalle completo)')).toBeInTheDocument();
    expect(incidentService.getIncidentById).toHaveBeenCalledWith('inc-centro');

    fireEvent.click(screen.getByRole('button', { name: 'Cerrar detalle' }));

    expect(screen.queryByRole('dialog', { name: 'Detalle de incidencia' })).not.toBeInTheDocument();
    expect(screen.getByLabelText(/Distrito:/i)).toHaveValue('Centro');
  });

  it('muestra estado visual de carga durante el debounce/búsqueda y no aplica resultados desfasados', async () => {
    mockUser = { role: 'OPERATOR', fullName: 'Operador Test' };

    let resolveFirst;
    let resolveSecond;
    const firstPromise = new Promise((resolve) => {
      resolveFirst = resolve;
    });
    const secondPromise = new Promise((resolve) => {
      resolveSecond = resolve;
    });

    renderMap();

    await screen.findByLabelText(/Distrito:/i);
    const districtSelect = screen.getByLabelText(/Distrito:/i);

    // Las dos siguientes respuestas corresponden ya a las peticiones de filtrado.
    incidentService.getMapIncidents
      .mockImplementationOnce(() => firstPromise)
      .mockImplementationOnce(() => secondPromise);

    // Primer cambio de filtro
    fireEvent.change(districtSelect, { target: { value: 'Centro' } });

    // Inmediatamente debe verse el estado de búsqueda
    expect(screen.getByText(/Buscando incidencias.../i)).toBeInTheDocument();

    // Esperar a que se dispare la primera llamada tras debounce (300ms)
    await waitFor(() => {
      expect(incidentService.getMapIncidents).toHaveBeenCalledTimes(2);
    });

    // Segundo cambio mientras la primera llamada está aún pendiente
    fireEvent.change(districtSelect, { target: { value: 'Este' } });
    expect(screen.getByText(/Buscando incidencias.../i)).toBeInTheDocument();

    // Esperar que se haya disparado la segunda búsqueda tras debounce
    await waitFor(() => {
      expect(incidentService.getMapIncidents).toHaveBeenCalledTimes(3);
    });

    // Resolvemos la segunda petición primero con datos de 'Este'
    resolveSecond([mockIncidents[1]]);
    await waitFor(() => {
      expect(screen.queryByText(/Buscando incidencias.../i)).not.toBeInTheDocument();
    });

    // Ahora resolvemos la primera petición desfasada (que llegó tarde con datos de 'Centro')
    resolveFirst([mockIncidents[0]]);

    // La interfaz no debe reemplazar los resultados con los desfasados de la petición 1
    // (el selector sigue en 'Este')
    expect(districtSelect).toHaveValue('Este');
    expect(screen.queryByText(/Buscando incidencias.../i)).not.toBeInTheDocument();
  });

  it('carga el mapa con el endpoint ligero y no con el listado completo', async () => {
    renderMap();

    expect(await screen.findByTestId('map-markers')).toBeInTheDocument();
    expect(incidentService.getMapIncidents).toHaveBeenCalledTimes(1);
    expect(incidentService.getAllIncidents).not.toHaveBeenCalled();
  });

  it('adapta el DTO ligero y no incorpora datos personales ni colecciones al mapa', async () => {
    incidentService.getMapIncidents.mockResolvedValueOnce([
      {
        ...mockIncidents[0],
        title: 'Bache con titulo muy largo que se recorta en el servidor',
        description: 'Descripcion que no debe viajar al mapa.',
        citizenEmail: 'vecino@example.com',
        activeAssignments: [{ id: 'asig-secreta' }],
        urbanAssets: [{ id: 'activo-secreto' }],
      },
    ]);

    renderMap();

    const markers = await screen.findByTestId('map-markers');
    expect(markers).toHaveTextContent(
      'Bache con titulo muy largo que se recorta en el servidor'
    );
    expect(markers.dataset.incidents).not.toContain('citizenEmail');
    expect(markers.dataset.incidents).not.toContain('Descripcion que no debe viajar al mapa');
    expect(markers.dataset.incidents).not.toContain('asig-secreta');
    expect(markers.dataset.incidents).not.toContain('activo-secreto');
  });

  it('al aplicar filtros no expone citizenEmail ni datos pesados en los marcadores', async () => {
    mockUser = { role: 'OPERATOR', fullName: 'Operador Test' };
    incidentService.getMapIncidents
      .mockResolvedValueOnce([
        {
          id: 'inc-inicial',
          title: 'Bache inicial',
          category: 'Alumbrado',
          status: 'REPORTED',
          priority: 'HIGH',
          latitude: 36.72,
          longitude: -4.42,
          createdAt: recent,
          citizenEmail: 'inicial@example.com',
          description: 'Descripcion pesada inicial',
        },
      ])
      .mockResolvedValueOnce([
        {
          id: 'inc-filtrado',
          title: 'Farola filtrada',
          category: 'Alumbrado',
          status: 'VALIDATED',
          priority: 'LOW',
          latitude: 36.73,
          longitude: -4.4,
          createdAt: recent,
          citizenEmail: 'filtrado@example.com',
          description: 'Descripcion pesada filtrada',
          urbanAssets: [{ id: 'activo-privado' }],
          activeAssignments: [{ id: 'asignacion-privada' }],
        },
      ]);

    renderMap();

    await screen.findByTestId('map-markers');
    fireEvent.change(screen.getByLabelText(/Distrito:/i), { target: { value: 'Centro' } });

    const markers = await waitFor(() => {
      const element = screen.getByTestId('map-markers');
      expect(element.dataset.incidents).toContain('Farola filtrada');
      return element;
    });

    expect(markers.dataset.incidents).not.toContain('citizenEmail');
    expect(markers.dataset.incidents).not.toContain('filtrado@example.com');
    expect(markers.dataset.incidents).not.toContain('Descripcion pesada filtrada');
    expect(markers.dataset.incidents).not.toContain('activo-privado');
    expect(markers.dataset.incidents).not.toContain('asignacion-privada');
    expect(incidentService.searchIncidents).not.toHaveBeenCalled();
  });

  it('recupera la ficha completa antes de abrir el modal y anuncia la carga', async () => {
    let resolveDetail;
    incidentService.getIncidentById.mockImplementationOnce(
      () =>
        new Promise((resolve) => {
          resolveDetail = resolve;
        })
    );

    renderMap();
    await screen.findByTestId('map-markers');

    fireEvent.click(screen.getByRole('button', { name: 'Abrir detalle' }));

    await waitFor(() => {
      expect(incidentService.getIncidentById).toHaveBeenCalledWith('inc-centro');
    });
    expect(
      screen.queryByRole('dialog', { name: 'Detalle de incidencia' })
    ).not.toBeInTheDocument();
    expect(screen.getByText(/Cargando detalle completo de la incidencia/i)).toBeInTheDocument();

    resolveDetail({
      ...mockIncidents[0],
      title: 'Detalle completo del bache',
      description: 'Descripcion completa del bache.',
    });

    expect(
      await screen.findByRole('dialog', { name: 'Detalle de incidencia' })
    ).toBeInTheDocument();
    expect(screen.getByText('Detalle completo del bache')).toBeInTheDocument();
    expect(screen.queryByText(/Cargando detalle completo de la incidencia/i)).not.toBeInTheDocument();
  });

  it('muestra un error controlado si falla el detalle y permite reintentar', async () => {
    const error = new Error('Detalle no disponible');
    incidentService.getIncidentById
      .mockRejectedValueOnce(error)
      .mockResolvedValueOnce({ ...mockIncidents[0], title: 'Detalle tras reintento' });

    renderMap();
    await screen.findByTestId('map-markers');
    fireEvent.click(screen.getByRole('button', { name: 'Abrir detalle' }));

    expect(
      await screen.findByText(/No se pudo cargar el detalle de la incidencia/i)
    ).toBeInTheDocument();
    expect(
      screen.queryByRole('dialog', { name: 'Detalle de incidencia' })
    ).not.toBeInTheDocument();
    expect(logger.error).toHaveBeenCalledWith(
      expect.stringContaining('detalle completo'),
      expect.objectContaining({
        operation: 'getIncidentById',
        incidentId: 'inc-centro',
        error,
      })
    );

    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }));

    expect(
      await screen.findByRole('dialog', { name: 'Detalle de incidencia' })
    ).toBeInTheDocument();
    expect(screen.getByText('Detalle tras reintento')).toBeInTheDocument();
  });

  it('conserva el filtro temporal con las incidencias del endpoint ligero', async () => {
    incidentService.getMapIncidents.mockResolvedValueOnce([
      {
        ...mockIncidents[0],
        id: 'inc-antigua',
        title: 'Incidencia antigua',
        createdAt: '2020-01-01T00:00:00.000Z',
      },
      mockIncidents[1],
    ]);

    renderMap();

    expect(await screen.findByTestId('map-titles')).toHaveTextContent(
      'Farola fundida en el Este'
    );
    expect(screen.getByTestId('map-titles')).not.toHaveTextContent('Incidencia antigua');
  });
});
