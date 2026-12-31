/**
 * @fileoverview Pruebas unitarias y de componente para `IncidentsMap`.
 * Verifica renderizado de clusters con prioridad maxima, `fitBounds` y `flyTo` en area cero,
 * popup ligero sin descripcion, cierre automatico al abrir detalle o desaparecer el marcador,
 * marcador temporal independiente, aviso de truncado, banner de vacio, eventos de viewport y `React.memo`.
 */

import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, act } from '@testing-library/react';
import IncidentsMap from './IncidentsMap';
import { MAP_MAX_ZOOM, SELECTED_LOCATION_MARKER_COLOR } from './mapConstants';
import { clearClusterIconCache } from './mapClusterUtils';
import { clearColoredMarkerIconCache } from '../../utils/leafletIcons';

const mockState = vi.hoisted(() => ({
  mapEvents: {},
  mapInstance: {
    getBounds: vi.fn(() => ({
      getSouth: () => 36.68,
      getNorth: () => 36.76,
      getWest: () => -4.48,
      getEast: () => -4.36,
    })),
    getZoom: vi.fn(() => 14),
    fitBounds: vi.fn(),
    flyTo: vi.fn(),
    closePopup: vi.fn(),
    invalidateSize: vi.fn(),
  },
}));

vi.mock('react-leaflet', () => ({
  MapContainer: ({ children, maxZoom, zoom, className }) => (
    <div
      data-testid="leaflet-map-container"
      data-zoom={String(zoom)}
      data-max-zoom={String(maxZoom)}
      className={className}
    >
      {children}
    </div>
  ),
  TileLayer: ({ maxZoom, url }) => (
    <div data-testid="leaflet-tile-layer" data-max-zoom={String(maxZoom)} data-url={url} />
  ),
  Marker: ({ position, icon, eventHandlers, children }) => (
    <div
      data-testid="leaflet-marker"
      data-position={JSON.stringify(position)}
      data-icon-class={icon?.options?.className || ''}
      data-icon-html={icon?.options?.html || ''}
    >
      {eventHandlers?.click && (
        <button type="button" data-testid="marker-click-trigger" onClick={eventHandlers.click}>
          Click marcador
        </button>
      )}
      {eventHandlers?.popupopen && (
        <button
          type="button"
          data-testid="marker-popupopen-trigger"
          onClick={eventHandlers.popupopen}
        >
          Abrir popup
        </button>
      )}
      {eventHandlers?.popupclose && (
        <button
          type="button"
          data-testid="marker-popupclose-trigger"
          onClick={eventHandlers.popupclose}
        >
          Cerrar popup
        </button>
      )}
      {children}
    </div>
  ),
  Popup: ({ children, className }) => (
    <div data-testid="leaflet-popup" className={className}>
      {children}
    </div>
  ),
  useMapEvents: (handlers) => {
    mockState.mapEvents = handlers;
    return mockState.mapInstance;
  },
  useMap: () => mockState.mapInstance,
}));

describe('IncidentsMap', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mockState.mapEvents = {};
    clearClusterIconCache();
    clearColoredMarkerIconCache();
  });

  it('configura maxZoom=19 en MapContainer y TileLayer y exporta el componente envuelto en React.memo', () => {
    expect(IncidentsMap.$$typeof).toBe(Symbol.for('react.memo'));

    render(<IncidentsMap incidents={[]} clusters={[]} />);

    expect(screen.getByTestId('leaflet-map-container')).toHaveAttribute(
      'data-max-zoom',
      String(MAP_MAX_ZOOM)
    );
    expect(screen.getByTestId('leaflet-tile-layer')).toHaveAttribute(
      'data-max-zoom',
      String(MAP_MAX_ZOOM)
    );
  });

  it('emite { minLat, maxLat, minLng, maxLng, zoom } en moveend y zoomend usando onViewportChange u onBoundsChange', () => {
    const onViewportChange = vi.fn();
    const { rerender } = render(
      <IncidentsMap incidents={[]} clusters={[]} onViewportChange={onViewportChange} />
    );

    act(() => {
      mockState.mapEvents.moveend();
    });
    expect(onViewportChange).toHaveBeenCalledWith({
      minLat: 36.68,
      maxLat: 36.76,
      minLng: -4.48,
      maxLng: -4.36,
      zoom: 14,
    });

    const onBoundsChange = vi.fn();
    rerender(<IncidentsMap incidents={[]} clusters={[]} onBoundsChange={onBoundsChange} />);

    act(() => {
      mockState.mapEvents.zoomend();
    });
    expect(onBoundsChange).toHaveBeenCalledWith({
      minLat: 36.68,
      maxLat: 36.76,
      minLng: -4.48,
      maxLng: -4.36,
      zoom: 14,
    });
  });

  it('renderiza clusters validos con icono de prioridad y ejecuta fitBounds al pulsar un cluster con area no nula', () => {
    const clusters = [
      {
        latitude: 36.7213,
        longitude: -4.4214,
        count: 18,
        maxPriority: 'CRITICAL',
        minLat: 36.71,
        maxLat: 36.73,
        minLng: -4.43,
        maxLng: -4.41,
      },
      // Cluster invalido con count < 2 debe descartarse
      {
        latitude: 36.75,
        longitude: -4.4,
        count: 1,
        maxPriority: 'LOW',
      },
    ];

    render(<IncidentsMap incidents={[]} clusters={clusters} />);

    const markers = screen.getAllByTestId('leaflet-marker');
    expect(markers).toHaveLength(1);
    expect(markers[0]).toHaveAttribute(
      'data-icon-class',
      expect.stringContaining('cluster-priority-critical')
    );
    expect(markers[0]).toHaveAttribute('data-icon-html', expect.stringContaining('18'));

    // No debe mostrarse banner de vacio cuando hay clusters visibles
    expect(screen.queryByText(/No hay incidencias/i)).not.toBeInTheDocument();

    fireEvent.click(screen.getByTestId('marker-click-trigger'));
    expect(mockState.mapInstance.fitBounds).toHaveBeenCalledWith(
      [
        [36.71, -4.43],
        [36.73, -4.41],
      ],
      { padding: [48, 48], maxZoom: MAP_MAX_ZOOM }
    );
    expect(mockState.mapInstance.flyTo).not.toHaveBeenCalled();
  });

  it('ejecuta flyTo al zoom maximo cuando se pulsa un cluster con area geografica nula', () => {
    const zeroAreaCluster = [
      {
        latitude: 36.725,
        longitude: -4.415,
        count: 5,
        maxPriority: 'HIGH',
        minLat: 36.725,
        maxLat: 36.725,
        minLng: -4.415,
        maxLng: -4.415,
      },
    ];

    render(<IncidentsMap incidents={[]} clusters={zeroAreaCluster} />);

    fireEvent.click(screen.getByTestId('marker-click-trigger'));
    expect(mockState.mapInstance.flyTo).toHaveBeenCalledWith([36.725, -4.415], MAP_MAX_ZOOM);
    expect(mockState.mapInstance.fitBounds).not.toHaveBeenCalled();
  });

  it('muestra aviso discreto cuando truncated=true y oculta el aviso cuando truncated=false', () => {
    const { rerender } = render(
      <IncidentsMap
        incidents={[{ id: 1, title: 'Farola', status: 'REPORTED', latitude: 36.72, longitude: -4.42 }]}
        clusters={[]}
        totalElements={240}
        truncated={true}
      />
    );

    const banner = screen.getByRole('status');
    expect(banner).toHaveClass('map-truncated-banner');
    expect(banner).toHaveTextContent(
      'Mostrando 100 de 240 incidencias en esta zona; aplica filtros para acotar'
    );

    rerender(
      <IncidentsMap
        incidents={[{ id: 1, title: 'Farola', status: 'REPORTED', latitude: 36.72, longitude: -4.42 }]}
        clusters={[]}
        totalElements={1}
        truncated={false}
      />
    );

    expect(screen.queryByText(/Mostrando 100 de/i)).not.toBeInTheDocument();
  });

  it('consolida el popup ligero sin descripcion y cierra el popup antes de llamar a onSelectIncident', () => {
    const onSelectIncident = vi.fn();
    const incident = {
      id: 42,
      title: 'Semaforo averiado',
      status: 'IN_PROGRESS',
      category: 'Vias Publicas',
      description: 'Esta descripcion larga no debe mostrarse en el popup ligero',
      latitude: 36.7213,
      longitude: -4.4214,
    };

    render(
      <IncidentsMap
        incidents={[incident]}
        clusters={[]}
        onSelectIncident={onSelectIncident}
      />
    );

    expect(screen.getByText('En progreso')).toBeInTheDocument();
    expect(screen.getByText('Vias Publicas')).toBeInTheDocument();
    expect(screen.getByText('Semaforo averiado')).toBeInTheDocument();
    expect(
      screen.queryByText('Esta descripcion larga no debe mostrarse en el popup ligero')
    ).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Ver detalle completo' }));
    expect(mockState.mapInstance.closePopup).toHaveBeenCalledTimes(1);
    expect(onSelectIncident).toHaveBeenCalledWith(incident);
  });

  it('cierra el popup automaticamente mediante MapPopupGuard si el marcador desaparece tras filtrar o mover', () => {
    const incidentA = {
      id: 10,
      title: 'Bache',
      status: 'REPORTED',
      latitude: 36.72,
      longitude: -4.42,
    };
    const incidentB = {
      id: 20,
      title: 'Contenedor roto',
      status: 'RESOLVED',
      latitude: 36.73,
      longitude: -4.41,
    };

    const { rerender } = render(
      <IncidentsMap incidents={[incidentA, incidentB]} clusters={[]} />
    );

    // Abrir popup del primer marcador (incidentA)
    const openButtons = screen.getAllByTestId('marker-popupopen-trigger');
    fireEvent.click(openButtons[0]);
    expect(mockState.mapInstance.closePopup).not.toHaveBeenCalled();

    // Si incidentA sigue en la lista, no se cierra el popup
    rerender(<IncidentsMap incidents={[incidentA]} clusters={[]} />);
    expect(mockState.mapInstance.closePopup).not.toHaveBeenCalled();

    // Al desaparecer incidentA de validIncidents, MapPopupGuard cierra el popup
    rerender(<IncidentsMap incidents={[incidentB]} clusters={[]} />);
    expect(mockState.mapInstance.closePopup).toHaveBeenCalledTimes(1);
  });

  it('mantiene el marcador temporal selectedLocation independiente de clusters con su propio popup', () => {
    const onLocationSelected = vi.fn();
    render(
      <IncidentsMap
        incidents={[]}
        clusters={[
          {
            latitude: 36.72,
            longitude: -4.42,
            count: 6,
            maxPriority: 'MEDIUM',
            minLat: 36.71,
            maxLat: 36.73,
            minLng: -4.43,
            maxLng: -4.41,
          },
        ]}
        isSelectingLocation={true}
        onLocationSelected={onLocationSelected}
        selectedLocation={{ latitude: 36.729, longitude: -4.419 }}
      />
    );

    expect(screen.getByText(/Modo de seleccion activo/i)).toBeInTheDocument();
    expect(screen.getByText('Ubicacion Seleccionada')).toBeInTheDocument();
    expect(
      screen.getByText('Coordenadas preparadas para el formulario de alta.')
    ).toBeInTheDocument();

    const markers = screen.getAllByTestId('leaflet-marker');
    expect(markers).toHaveLength(2);
    expect(markers[1]).toHaveAttribute(
      'data-icon-html',
      expect.stringContaining(SELECTED_LOCATION_MARKER_COLOR)
    );

    act(() => {
      mockState.mapEvents.click({ latlng: { lat: 36.731, lng: -4.411 } });
    });
    expect(onLocationSelected).toHaveBeenCalledWith({ latitude: 36.731, longitude: -4.411 });
  });

  it('muestra el aviso de sin incidencias solo cuando no hay incidencias ni clusters ni seleccion activa', () => {
    const { rerender } = render(
      <IncidentsMap incidents={[]} clusters={[]} isSelectingLocation={false} />
    );
    expect(screen.getByText('No hay incidencias para el rango de fechas seleccionado')).toBeInTheDocument();

    rerender(<IncidentsMap incidents={[]} clusters={[]} isSelectingLocation={true} />);
    expect(
      screen.queryByText('No hay incidencias para el rango de fechas seleccionado')
    ).not.toBeInTheDocument();
  });

  it('ejecuta flyTo y onFocusConsumed cuando recibe focusCoords y ejecuta invalidateSize al montar', () => {
    const onFocusConsumed = vi.fn();
    render(
      <IncidentsMap
        incidents={[]}
        clusters={[]}
        focusCoords={{ lat: 36.722, lng: -4.422 }}
        onFocusConsumed={onFocusConsumed}
      />
    );

    expect(mockState.mapInstance.invalidateSize).toHaveBeenCalled();
    expect(mockState.mapInstance.flyTo).toHaveBeenCalledWith([36.722, -4.422], 16, {
      animate: true,
      duration: 1.2,
    });
    expect(onFocusConsumed).toHaveBeenCalledTimes(1);
  });

  it('permite personalizar el mensaje de estado vacío con emptyMessage manteniendo el valor por defecto', () => {
    const { rerender } = render(
      <IncidentsMap incidents={[]} clusters={[]} isSelectingLocation={false} />
    );
    expect(
      screen.getByText('No hay incidencias para el rango de fechas seleccionado')
    ).toBeInTheDocument();

    rerender(
      <IncidentsMap
        incidents={[]}
        clusters={[]}
        isSelectingLocation={false}
        emptyMessage="No hay incidencias en el área visible del mapa"
      />
    );
    expect(
      screen.getByText('No hay incidencias en el área visible del mapa')
    ).toBeInTheDocument();
    expect(
      screen.queryByText('No hay incidencias para el rango de fechas seleccionado')
    ).not.toBeInTheDocument();
  });
});
