/**
 * @fileoverview Pruebas de integracion de la vista del Mapa de Incidencias (`MapPage`).
 * Valida la orquestacion unificada con `getMapClusters`, envio de viewport y fechas combinadas,
 * cancelacion silenciosa con AbortController, contador de cabecera (`totalElements`),
 * aislamiento de `IncidentsMap` ante cambios de `toastMessage`, flujo de alta,
 * RBAC de filtros avanzados y preservacion de ausencia de PII (ADR-14).
 */

import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import MapPage from './MapPage';
import incidentService from '../services/incidentService';
import triageService from '../services/triageService';
import logger from '../utils/logger';

let incidentsMapRenderCount = 0;

vi.mock('../utils/logger', () => ({
  default: {
    error: vi.fn(),
    warn: vi.fn(),
    info: vi.fn(),
  },
}));

vi.mock('../components/Map', () => {
  const MockIncidentsMap = React.memo(function MockIncidentsMap({
    incidents = [],
    clusters = [],
    totalElements = 0,
    truncated = false,
    onViewportChange,
    isSelectingLocation = false,
    onLocationSelected,
    onSelectIncident,
    selectedLocation = null,
    focusCoords = null,
  }) {
    incidentsMapRenderCount += 1;
    return (
      <div
        data-testid="map-markers"
        data-incidents={JSON.stringify(incidents)}
        data-clusters={JSON.stringify(clusters)}
        data-total-elements={String(totalElements)}
        data-truncated={String(Boolean(truncated))}
        data-selecting={String(Boolean(isSelectingLocation))}
        data-selected-location={selectedLocation ? JSON.stringify(selectedLocation) : ''}
        data-focus-coords={focusCoords ? JSON.stringify(focusCoords) : ''}
      >
        <span data-testid="map-titles">
          {incidents.map((incident) => incident.title).join('|')}
        </span>
        <button type="button" onClick={() => onSelectIncident(incidents[0])}>
          Abrir detalle
        </button>
        <button
          type="button"
          onClick={() =>
            onViewportChange?.({
              minLat: 36.7,
              maxLat: 36.75,
              minLng: -4.45,
              maxLng: -4.38,
              zoom: 15,
            })
          }
        >
          Cambiar viewport
        </button>
        <button
          type="button"
          onClick={() => onLocationSelected?.({ latitude: 36.725, longitude: -4.415 })}
        >
          Seleccionar ubicacion
        </button>
      </div>
    );
  });

  return {
    IncidentsMap: MockIncidentsMap,
    CreateIncidentModal: ({ isOpen, onCancel, onCreated }) =>
      isOpen ? (
        <div role="dialog" aria-label="Crear incidencia">
          <button
            type="button"
            onClick={() =>
              onCreated?.({
                id: 'inc-nueva',
                latitude: 36.725,
                longitude: -4.415,
              })
            }
          >
            Confirmar alta
          </button>
          <button type="button" onClick={onCancel}>
            Cancelar alta
          </button>
        </div>
      ) : null,
    MapDateFilter: ({ onFilterChange, totalCount, filteredCount }) => (
      <div
        data-testid="map-date-filter"
        data-total-count={String(totalCount)}
        data-filtered-count={String(filteredCount)}
      >
        <button
          type="button"
          onClick={() => onFilterChange?.({ preset: 'all', startDate: '', endDate: '' })}
        >
          Filtro todas
        </button>
        <button
          type="button"
          onClick={() => onFilterChange?.({ preset: 'today', startDate: '', endDate: '' })}
        >
          Filtro hoy
        </button>
      </div>
    ),
    IncidentDetailModal: ({ incident, onClose }) => (
      <div role="dialog" aria-label="Detalle de incidencia">
        <span>{incident?.title}</span>
        <button type="button" onClick={onClose}>
          Cerrar detalle
        </button>
      </div>
    ),
  };
});

vi.mock('../services/incidentService', () => ({
  default: {
    getAllIncidents: vi.fn(),
    getMapIncidents: vi.fn(),
    getMapClusters: vi.fn(),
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

describe('MapPage — integracion, clusters, RBAC y ADR-14', () => {
  const recent = new Date().toISOString();

  const mockIncidents = [
    {
      id: 'inc-centro',
      title: 'Bache en el Centro',
      category: 'Vias Publicas',
      priority: 'HIGH',
      status: 'REPORTED',
      latitude: 36.7213,
      longitude: -4.4214,
      createdAt: recent,
    },
    {
      id: 'inc-este',
      title: 'Farola fundida en el Este',
      category: 'Alumbrado',
      priority: 'LOW',
      status: 'VALIDATED',
      latitude: 36.73,
      longitude: -4.4,
      createdAt: recent,
    },
  ];

  const makeClusterResponse = (overrides = {}) => ({
    mode: 'MARKERS',
    totalElements: mockIncidents.length,
    clusters: [],
    incidents: mockIncidents,
    truncated: false,
    ...overrides,
  });

  beforeEach(() => {
    vi.clearAllMocks();
    incidentsMapRenderCount = 0;
    mockUser = { role: 'CITIZEN', fullName: 'Ciudadano Test' };
    incidentService.getMapClusters.mockResolvedValue(makeClusterResponse());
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

  it('envia viewport (minLat, maxLat, minLng, maxLng, zoom), fechas combinadas y filtros RBAC a getMapClusters', async () => {
    mockUser = { role: 'OPERATOR', fullName: 'Operador Test' };

    renderMap();
    await screen.findByTestId('map-markers');

    fireEvent.click(screen.getByRole('button', { name: 'Filtro todas' }));
    fireEvent.change(screen.getByLabelText(/Distrito:/i), { target: { value: 'Centro' } });
    fireEvent.change(screen.getByLabelText(/Prioridad:/i), { target: { value: 'HIGH' } });
    fireEvent.change(screen.getByLabelText(/Departamento:/i), {
      target: { value: 'unassigned' },
    });
    fireEvent.change(screen.getByLabelText(/Desde:/i), { target: { value: '2026-12-01' } });
    fireEvent.change(screen.getByLabelText(/Hasta:/i), { target: { value: '2026-12-15' } });
    fireEvent.click(screen.getByRole('button', { name: 'Cambiar viewport' }));

    await waitFor(
      () => {
        expect(incidentService.getMapClusters).toHaveBeenLastCalledWith(
          expect.objectContaining({
            minLat: 36.7,
            maxLat: 36.75,
            minLng: -4.45,
            maxLng: -4.38,
            zoom: 15,
            district: 'Centro',
            priority: 'HIGH',
            unassignedDepartment: true,
            start: '2026-12-01T00:00:00.000Z',
            end: '2026-12-15T23:59:59.999Z',
          }),
          expect.objectContaining({ signal: expect.any(AbortSignal) })
        );
      },
      { timeout: 3000 }
    );
    expect(incidentService.searchIncidents).not.toHaveBeenCalled();
    expect(incidentService.getMapIncidents).not.toHaveBeenCalled();
  });

  it('muestra aviso ante rango de fechas invertido sin llamar al servicio', async () => {
    renderMap();
    await screen.findByTestId('map-markers');
    const initialCalls = incidentService.getMapClusters.mock.calls.length;

    fireEvent.click(screen.getByRole('button', { name: 'Filtro todas' }));
    await waitFor(() => {
      expect(incidentService.getMapClusters.mock.calls.length).toBeGreaterThan(initialCalls);
    });
    const callsBeforeInvalid = incidentService.getMapClusters.mock.calls.length;

    fireEvent.change(screen.getByLabelText(/Desde:/i), { target: { value: '2026-12-20' } });
    fireEvent.change(screen.getByLabelText(/Hasta:/i), { target: { value: '2026-12-10' } });

    expect(
      await screen.findByText(/El rango de fechas seleccionado no es valido/i)
    ).toBeInTheDocument();
    expect(incidentService.getMapClusters).toHaveBeenCalledTimes(callsBeforeInvalid);
    expect(screen.getByLabelText('Incidencias visibles: 0')).toBeInTheDocument();
  });

  it('descarta silenciosamente la cancelacion en vuelo (AbortController / ERR_CANCELED) sin alerta de error', async () => {
    let capturedSignal;
    let rejectPending;
    incidentService.getMapClusters
      .mockResolvedValueOnce(makeClusterResponse())
      .mockImplementationOnce((_params, options) => {
        capturedSignal = options.signal;
        return new Promise((_resolve, reject) => {
          rejectPending = reject;
        });
      })
      .mockResolvedValueOnce(
        makeClusterResponse({
          totalElements: 1,
          incidents: [mockIncidents[1]],
        })
      );

    renderMap();
    await screen.findByLabelText(/Distrito:/i);

    fireEvent.change(screen.getByLabelText(/Distrito:/i), { target: { value: 'Centro' } });
    await waitFor(() => {
      expect(incidentService.getMapClusters).toHaveBeenCalledTimes(2);
    });
    expect(capturedSignal.aborted).toBe(false);

    fireEvent.change(screen.getByLabelText(/Distrito:/i), { target: { value: 'Este' } });
    await waitFor(() => {
      expect(capturedSignal.aborted).toBe(true);
      expect(incidentService.getMapClusters).toHaveBeenCalledTimes(3);
    });

    rejectPending(
      Object.assign(new Error('canceled'), {
        code: 'ERR_CANCELED',
        name: 'CanceledError',
      })
    );

    await waitFor(() => {
      expect(screen.getByTestId('map-titles')).toHaveTextContent('Farola fundida en el Este');
    });
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(
      screen.queryByText(/No se pudieron cargar las incidencias en el mapa/i)
    ).not.toBeInTheDocument();
  });

  it('refleja totalElements en el contador de cabecera («X incidencias visibles»)', async () => {
    incidentService.getMapClusters.mockResolvedValueOnce(
      makeClusterResponse({
        mode: 'CLUSTERS',
        totalElements: 125,
        clusters: [
          {
            latitude: 36.72,
            longitude: -4.42,
            count: 123,
            maxPriority: 'CRITICAL',
            minLat: 36.7,
            maxLat: 36.74,
            minLng: -4.44,
            maxLng: -4.4,
          },
        ],
        incidents: [mockIncidents[0], mockIncidents[1]],
      })
    );

    renderMap();

    expect(await screen.findByLabelText('Incidencias visibles: 125')).toBeInTheDocument();
    expect(screen.getByText('125')).toBeInTheDocument();
    expect(screen.getByText('incidencias visibles')).toBeInTheDocument();
    expect(screen.getByTestId('map-date-filter')).toHaveAttribute('data-total-count', '125');
    expect(screen.getByTestId('map-date-filter')).toHaveAttribute('data-filtered-count', '125');
  });

  it('no re-renderiza IncidentsMap ante cambios de toastMessage', async () => {
    renderMap();
    await screen.findByTestId('map-markers');

    fireEvent.click(screen.getByRole('button', { name: /Crear incidencia/i }));
    fireEvent.click(screen.getByRole('button', { name: 'Seleccionar ubicacion' }));
    expect(await screen.findByRole('dialog', { name: 'Crear incidencia' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Confirmar alta' }));
    expect(
      await screen.findByText(/Incidencia registrada con exito y posicionada en el mapa/i)
    ).toBeInTheDocument();

    await waitFor(() => {
      expect(incidentService.getMapClusters).toHaveBeenCalledTimes(2);
    });

    const rendersBeforeToastClose = incidentsMapRenderCount;
    fireEvent.click(screen.getByRole('button', { name: 'Cerrar notificacion' }));

    expect(
      screen.queryByText(/Incidencia registrada con exito y posicionada en el mapa/i)
    ).not.toBeInTheDocument();
    expect(incidentsMapRenderCount).toBe(rendersBeforeToastClose);
  });

  it('completa el flujo de alta retirando el marcador temporal y recargando desde getMapClusters', async () => {
    renderMap();
    const mapMarkers = await screen.findByTestId('map-markers');
    expect(incidentService.getMapClusters).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: /Crear incidencia/i }));
    expect(mapMarkers).toHaveAttribute('data-selecting', 'true');

    fireEvent.click(screen.getByRole('button', { name: 'Seleccionar ubicacion' }));
    expect(mapMarkers).toHaveAttribute(
      'data-selected-location',
      JSON.stringify({ latitude: 36.725, longitude: -4.415 })
    );
    expect(await screen.findByRole('dialog', { name: 'Crear incidencia' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Confirmar alta' }));

    expect(screen.queryByRole('dialog', { name: 'Crear incidencia' })).not.toBeInTheDocument();
    expect(mapMarkers).toHaveAttribute('data-selected-location', '');
    expect(mapMarkers).toHaveAttribute(
      'data-focus-coords',
      JSON.stringify({ lat: 36.725, lng: -4.415 })
    );
    await waitFor(() => {
      expect(incidentService.getMapClusters).toHaveBeenCalledTimes(2);
    });
  });

  it('oculta la creacion de incidencias para el rol AUDITOR (solo lectura)', async () => {
    mockUser = { role: 'AUDITOR', fullName: 'Auditor Test' };

    renderMap();

    await screen.findByTestId('map-markers');
    expect(
      screen.queryByRole('button', { name: /Crear incidencia/i })
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole('dialog', { name: 'Crear incidencia' })
    ).not.toBeInTheDocument();
  });

  it('muestra el aviso de RF-14 cuando la busqueda no devuelve resultados', async () => {
    incidentService.getMapClusters
      .mockResolvedValueOnce(makeClusterResponse())
      .mockResolvedValueOnce(
        makeClusterResponse({
          totalElements: 0,
          clusters: [],
          incidents: [],
        })
      );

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

  it('muestra alerta de error y permite reintentar cuando falla getMapClusters', async () => {
    incidentService.getMapClusters
      .mockRejectedValueOnce(new Error('Fallo de red'))
      .mockResolvedValueOnce(makeClusterResponse());

    renderMap();

    expect(
      await screen.findByText(/No se pudieron cargar las incidencias en el mapa/i)
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }));

    expect(await screen.findByTestId('map-markers')).toBeInTheDocument();
    expect(screen.getByTestId('map-titles')).toHaveTextContent('Bache en el Centro');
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

  it('carga el mapa con getMapClusters y no con el listado completo', async () => {
    renderMap();

    expect(await screen.findByTestId('map-markers')).toBeInTheDocument();
    expect(incidentService.getMapClusters).toHaveBeenCalledTimes(1);
    expect(incidentService.getAllIncidents).not.toHaveBeenCalled();
    expect(incidentService.getMapIncidents).not.toHaveBeenCalled();
  });

  it('adapta el DTO ligero y no incorpora datos personales ni colecciones al mapa (ADR-14)', async () => {
    incidentService.getMapClusters.mockResolvedValueOnce(
      makeClusterResponse({
        totalElements: 1,
        incidents: [
          {
            ...mockIncidents[0],
            title: 'Bache con titulo muy largo que se recorta en el servidor',
            description: 'Descripcion que no debe viajar al mapa.',
            citizenEmail: 'vecino@example.com',
            activeAssignments: [{ id: 'asig-secreta' }],
            urbanAssets: [{ id: 'activo-secreto' }],
          },
        ],
      })
    );

    renderMap();

    const markers = await screen.findByTestId('map-markers');
    expect(markers).toHaveTextContent(
      'Bache con titulo muy largo que se recorta en el servidor'
    );
    expect(markers.dataset.incidents).not.toContain('citizenEmail');
    expect(markers.dataset.incidents).not.toContain('vecino@example.com');
    expect(markers.dataset.incidents).not.toContain('Descripcion que no debe viajar al mapa');
    expect(markers.dataset.incidents).not.toContain('asig-secreta');
    expect(markers.dataset.incidents).not.toContain('activo-secreto');
  });

  it('al aplicar filtros no expone citizenEmail ni datos pesados en los marcadores (ADR-14)', async () => {
    mockUser = { role: 'OPERATOR', fullName: 'Operador Test' };
    incidentService.getMapClusters
      .mockResolvedValueOnce(
        makeClusterResponse({
          totalElements: 1,
          incidents: [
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
          ],
        })
      )
      .mockResolvedValueOnce(
        makeClusterResponse({
          totalElements: 1,
          incidents: [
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
          ],
        })
      );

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
    expect(
      screen.queryByText(/Cargando detalle completo de la incidencia/i)
    ).not.toBeInTheDocument();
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
});
