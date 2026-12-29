/**
 * @fileoverview Componente cartografico interactivo de incidencias basado en React Leaflet.
 * Renderiza el mapa urbano centrado por defecto en Malaga, posiciona agrupaciones (clusters)
 * recibidas del servidor y marcadores individuales con popups ligeros, gestiona el cierre
 * automatico de popups obsoletos y la captura asistida de coordenadas geograficas.
 */

import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { MapContainer, TileLayer, Marker, Popup, useMapEvents, useMap } from 'react-leaflet';
import { createColoredMarkerIcon } from '../../utils/leafletIcons';
import {
  DEFAULT_MAP_CENTER,
  DEFAULT_MAP_ZOOM,
  MAP_MAX_ZOOM,
  SELECTED_LOCATION_MARKER_COLOR,
  getStatusLabel,
  getIncidentMarkerIcon,
} from './mapConstants';
import {
  filterValidMapIncidents,
  filterValidMapClusters,
  createClusterMarkerIcon,
  spreadCoincidentMarkers,
} from './mapClusterUtils';
import './Map.css';

/**
 * Subcomponente interno para capturar eventos de interaccion y pulsacion sobre el lienzo de Leaflet.
 * Emite el viewport actual (`{ minLat, maxLat, minLng, maxLng, zoom }`) en `moveend` y `zoomend`,
 * y captura clics cuando el modo de seleccion geografica (`isSelectingLocation`) esta habilitado.
 *
 * @param {Object} props - Propiedades del manejador de eventos cartograficos.
 * @param {boolean} props.isSelectingLocation - Bandera que activa la escucha de seleccion de ubicacion.
 * @param {Function} [props.onLocationSelected] - Funcion callback invocada con `{ latitude, longitude }`.
 * @param {Function} [props.onViewportChange] - Callback notificado con `{ minLat, maxLat, minLng, maxLng, zoom }`.
 * @param {Function} [props.onBoundsChange] - Callback heredado compatible para notificar cambios de viewport.
 * @returns {null} No renderiza contenido en el DOM.
 */
function MapEventsHandler({
  isSelectingLocation,
  onLocationSelected,
  onViewportChange,
  onBoundsChange,
}) {
  const map = useMapEvents({
    click(e) {
      if (isSelectingLocation && onLocationSelected) {
        onLocationSelected({
          latitude: e.latlng.lat,
          longitude: e.latlng.lng,
        });
      }
    },
    moveend() {
      const handler = onViewportChange || onBoundsChange;
      if (handler && typeof map.getBounds === 'function') {
        const bounds = map.getBounds();
        handler({
          minLat: bounds.getSouth(),
          maxLat: bounds.getNorth(),
          minLng: bounds.getWest(),
          maxLng: bounds.getEast(),
          zoom: typeof map.getZoom === 'function' ? map.getZoom() : DEFAULT_MAP_ZOOM,
        });
      }
    },
    zoomend() {
      const handler = onViewportChange || onBoundsChange;
      if (handler && typeof map.getBounds === 'function') {
        const bounds = map.getBounds();
        handler({
          minLat: bounds.getSouth(),
          maxLat: bounds.getNorth(),
          minLng: bounds.getWest(),
          maxLng: bounds.getEast(),
          zoom: typeof map.getZoom === 'function' ? map.getZoom() : DEFAULT_MAP_ZOOM,
        });
      }
    },
  });

  return null;
}

/**
 * Subcomponente vigilante que cierra automaticamente el popup abierto si el marcador
 * de la incidencia asociada desaparece de `validIncidents` tras mover el mapa o filtrar.
 *
 * @param {Object} props
 * @param {Array<Object>} props.validIncidents - Lista actual de incidencias visibles en el mapa.
 * @param {string|number|null} props.openPopupIncidentId - Identificador de la incidencia cuyo popup esta abierto.
 * @param {Function} props.onPopupCleared - Callback para limpiar el identificador de popup abierto.
 * @returns {null} No renderiza contenido en el DOM.
 */
function MapPopupGuard({ validIncidents, openPopupIncidentId, onPopupCleared }) {
  const map = useMap();

  useEffect(() => {
    if (openPopupIncidentId == null) {
      return;
    }
    const stillVisible = validIncidents.some(
      (incident) => incident.id === openPopupIncidentId
    );
    if (!stillVisible) {
      if (typeof map?.closePopup === 'function') {
        map.closePopup();
      }
      onPopupCleared?.();
    }
  }, [validIncidents, openPopupIncidentId, map, onPopupCleared]);

  return null;
}

/**
 * Subcomponente interno que renderiza una agrupacion de incidencias y gestiona la ampliacion
 * geografica al pulsar sobre ella (`fitBounds` o `flyTo` al zoom maximo si el area es nula).
 *
 * @param {Object} props
 * @param {Object} props.cluster - Agrupacion validada recibida del servidor.
 * @returns {import('react').JSX.Element} Marcador de agrupacion en Leaflet.
 */
function ClusterMarker({ cluster }) {
  const map = useMap();
  const clusterIcon = createClusterMarkerIcon(cluster.count, cluster.maxPriority);

  const handleClusterClick = useCallback(() => {
    const hasBounds =
      cluster.minLat != null &&
      cluster.maxLat != null &&
      cluster.minLng != null &&
      cluster.maxLng != null;

    const isZeroArea =
      !hasBounds ||
      (Number(cluster.minLat) === Number(cluster.maxLat) &&
        Number(cluster.minLng) === Number(cluster.maxLng));

    if (isZeroArea) {
      map.flyTo([cluster.latitude, cluster.longitude], MAP_MAX_ZOOM);
      return;
    }

    map.fitBounds(
      [
        [cluster.minLat, cluster.minLng],
        [cluster.maxLat, cluster.maxLng],
      ],
      { padding: [48, 48], maxZoom: MAP_MAX_ZOOM }
    );
  }, [cluster, map]);

  return (
    <Marker
      position={[cluster.latitude, cluster.longitude]}
      icon={clusterIcon}
      eventHandlers={{ click: handleClusterClick }}
    />
  );
}

/**
 * Contenido ligero del popup de un marcador individual de incidencia.
 * Muestra unicamente estado, categoria (si existe), titulo y el boton para abrir
 * el detalle completo, cerrando el popup abierto antes de delegar la seleccion.
 *
 * @param {Object} props
 * @param {Object} props.incident - Incidencia asociada al marcador.
 * @param {Function} [props.onSelectIncident] - Callback para abrir el detalle completo.
 * @param {Function} [props.onPopupClosed] - Callback para limpiar el seguimiento de popup abierto.
 * @returns {import('react').JSX.Element} Contenido HTML del popup ligero.
 */
function IncidentPopupContent({ incident, onSelectIncident, onPopupClosed }) {
  const map = useMap();
  const statusClass = incident.status
    ? `status-${incident.status.toLowerCase()}`
    : 'status-reported';

  const handleDetailClick = () => {
    if (typeof map?.closePopup === 'function') {
      map.closePopup();
    }
    onPopupClosed?.();
    onSelectIncident?.(incident);
  };

  return (
    <div className="incident-popup-card">
      <div className="incident-popup-header">
        <span className={`status-badge ${statusClass}`}>
          {getStatusLabel(incident.status)}
        </span>
        {incident.category && (
          <span className="category-badge">{incident.category}</span>
        )}
      </div>

      <h3 className="incident-popup-title">{incident.title}</h3>

      <div className="incident-popup-actions">
        <button
          type="button"
          className="btn-popup-detail"
          onClick={handleDetailClick}
        >
          Ver detalle completo
        </button>
      </div>
    </div>
  );
}
/**
 * Subcomponente interno que ejecuta el centrado suave del mapa (flyTo) cuando
 * se reciben nuevas coordenadas de foco tras la creacion de una incidencia (RF-34).
 *
 * @param {Object} props
 * @param {{lat: number, lng: number}|null} props.focusCoords - Coordenadas destino del vuelo cartografico.
 * @param {Function} [props.onFocusConsumed] - Callback para limpiar las coordenadas tras el flyTo.
 * @returns {null}
 */
function MapFlyToController({ focusCoords, onFocusConsumed }) {
  const map = useMap();

  useEffect(() => {
    if (focusCoords && focusCoords.lat != null && focusCoords.lng != null) {
      map.flyTo([focusCoords.lat, focusCoords.lng], 16, {
        animate: true,
        duration: 1.2,
      });
      if (onFocusConsumed) {
        onFocusConsumed();
      }
    }
  }, [focusCoords, map, onFocusConsumed]);

  return null;
}

/**
 * Subcomponente interno que fuerza el recalculo del tamano del lienzo de Leaflet (invalidateSize).
 * Resuelve el problema frecuente en Firefox y layouts Flexbox donde el mapa se inicializa
 * antes de que el contenedor resuelva su altura real, provocando un lienzo gris o teselas sin cargar
 * hasta que el usuario redimensiona la ventana manualmente.
 *
 * @returns {null}
 */
function MapResizeController() {
  const map = useMap();

  useEffect(() => {
    map.invalidateSize();
    const timer = setTimeout(() => {
      map.invalidateSize();
    }, 250);

    return () => {
      clearTimeout(timer);
    };
  }, [map]);

  return null;
}

/**
 * Componente principal de visualizacion cartografica de incidencias con Leaflet.
 *
 * @param {Object} props - Propiedades del componente cartografico.
 * @param {Array<Object>} [props.incidents=[]] - Lista de incidencias individuales a geoposicionar.
 * @param {Array<Object>} [props.clusters=[]] - Lista de agrupaciones recibidas del servidor.
 * @param {number} [props.totalElements=0] - Total de incidencias representables en el viewport actual.
 * @param {boolean} [props.truncated=false] - Indica si en zoom maximo se supero el limite de 100 marcadores.
 * @param {Function} [props.onSelectIncident] - Callback ejecutado al pulsar "Ver detalle completo" en un marcador.
 * @param {boolean} [props.isSelectingLocation=false] - Indica si el mapa esta en modo de captura de coordenadas.
 * @param {Function} [props.onLocationSelected] - Callback notificado al hacer clic sobre el mapa en modo seleccion.
 * @param {Function} [props.onViewportChange] - Callback notificado con `{ minLat, maxLat, minLng, maxLng, zoom }`.
 * @param {Function} [props.onBoundsChange] - Callback heredado compatible para notificar cambios de viewport.
 * @param {Object} [props.selectedLocation=null] - Ubicacion geografica temporal seleccionada `{ latitude, longitude }`.
 * @param {[number, number]} [props.center=DEFAULT_MAP_CENTER] - Coordenadas iniciales del centro cartografico.
 * @param {number} [props.zoom=DEFAULT_MAP_ZOOM] - Nivel inicial de zoom.
 * @param {string} [props.className=''] - Clases CSS adicionales para el contenedor.
 * @param {{lat: number, lng: number}|null} [props.focusCoords=null] - Coordenadas destino para centrado suave flyTo tras alta de incidencia (RF-34).
 * @param {Function} [props.onFocusConsumed] - Callback invocado tras ejecutar el flyTo para limpiar las coordenadas (RF-34).
 * @param {string} [props.emptyMessage='No hay incidencias para el rango de fechas seleccionado'] - Mensaje mostrado cuando no hay incidencias ni agrupaciones visibles en el mapa.
 * @returns {import('react').JSX.Element} Vista del mapa interactivo con OpenStreetMap.
 */
function IncidentsMap({
  incidents = [],
  clusters = [],
  totalElements = 0,
  truncated = false,
  onSelectIncident,
  isSelectingLocation = false,
  onLocationSelected,
  onViewportChange,
  onBoundsChange,
  selectedLocation = null,
  center = DEFAULT_MAP_CENTER,
  zoom = DEFAULT_MAP_ZOOM,
  className = '',
  focusCoords = null,
  onFocusConsumed,
  emptyMessage = 'No hay incidencias para el rango de fechas seleccionado',
}) {
  const [openPopupIncidentId, setOpenPopupIncidentId] = useState(null);

  const handlePopupCleared = useCallback(() => {
    setOpenPopupIncidentId(null);
  }, []);

  // Filtrar incidencias con coordenadas finitas y desplegar marcadores coincidentes sin mutar datos (RF-14)
  const validIncidents = useMemo(
    () => spreadCoincidentMarkers(filterValidMapIncidents(incidents)),
    [incidents]
  );

  // Filtrar agrupaciones validas con count >= 2 (RF-4, RF-14)
  const validClusters = useMemo(() => filterValidMapClusters(clusters), [clusters]);

  const validSelectedLocation = useMemo(() => {
    if (
      selectedLocation &&
      selectedLocation.latitude != null &&
      selectedLocation.longitude != null &&
      !Number.isNaN(Number(selectedLocation.latitude)) &&
      !Number.isNaN(Number(selectedLocation.longitude))
    ) {
      return {
        lat: Number(selectedLocation.latitude),
        lng: Number(selectedLocation.longitude),
      };
    }
    return null;
  }, [selectedLocation]);

  return (
    <div
      className={`incidents-map-wrapper ${
        isSelectingLocation ? 'map-selection-active' : ''
      } ${className}`.trim()}
    >
      {isSelectingLocation && (
        <div className="map-selection-banner" role="status" aria-live="polite">
          <span className="map-selection-banner-icon" aria-hidden="true">
            🎯
          </span>
          <span>Modo de seleccion activo: Haz clic en el mapa para ubicar la incidencia</span>
        </div>
      )}

      {truncated && (
        <div className="map-truncated-banner" role="status" aria-live="polite">
          <span className="map-truncated-banner-icon" aria-hidden="true">
            ⚠️
          </span>
          <span>
            Mostrando 100 de {totalElements} incidencias en esta zona; aplica filtros para acotar
          </span>
        </div>
      )}

      {validIncidents.length === 0 &&
        validClusters.length === 0 &&
        !isSelectingLocation &&
        Boolean(emptyMessage) && (
        <div className="map-empty-filter-banner" role="status" aria-live="polite">
          <span className="map-empty-filter-icon" aria-hidden="true">
            ℹ️
          </span>
          <span>{emptyMessage}</span>
        </div>
      )}

      <MapContainer
        center={center}
        zoom={zoom}
        maxZoom={MAP_MAX_ZOOM}
        scrollWheelZoom={true}
        preferCanvas={false}
        className="incidents-map-container"
      >
        <TileLayer
          maxZoom={MAP_MAX_ZOOM}
          attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
          url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
        />

        {/* Capturador de eventos de clic, desplazamiento y zoom en el lienzo de Leaflet */}
        <MapEventsHandler
          isSelectingLocation={isSelectingLocation}
          onLocationSelected={onLocationSelected}
          onViewportChange={onViewportChange}
          onBoundsChange={onBoundsChange}
        />

        {/* Controlador para invalidar tamano y forzar repintado de teselas en Firefox/Flexbox */}
        <MapResizeController />

        {/* Controlador de centrado suave flyTo tras alta de incidencia (RF-34) */}
        <MapFlyToController focusCoords={focusCoords} onFocusConsumed={onFocusConsumed} />

        {/* Vigilante para cerrar popups cuyo marcador desaparece al mover o filtrar */}
        <MapPopupGuard
          validIncidents={validIncidents}
          openPopupIncidentId={openPopupIncidentId}
          onPopupCleared={handlePopupCleared}
        />

        {/* Agrupaciones geograficas calculadas en servidor */}
        {validClusters.map((cluster, index) => (
          <ClusterMarker
            key={`cluster-${cluster.latitude}-${cluster.longitude}-${cluster.count}-${index}`}
            cluster={cluster}
          />
        ))}

        {/* Marcadores individuales de incidencias urbanas registradas */}
        {validIncidents.map((incident) => {
          const lat = Number(incident.latitude);
          const lng = Number(incident.longitude);
          const markerIcon = getIncidentMarkerIcon(incident.status);

          return (
            <Marker
              key={incident.id}
              position={[lat, lng]}
              icon={markerIcon}
              eventHandlers={{
                popupopen: () => setOpenPopupIncidentId(incident.id),
                popupclose: () =>
                  setOpenPopupIncidentId((prev) => (prev === incident.id ? null : prev)),
              }}
            >
              <Popup className="incident-popup">
                <IncidentPopupContent
                  incident={incident}
                  onSelectIncident={onSelectIncident}
                  onPopupClosed={handlePopupCleared}
                />
              </Popup>
            </Marker>
          );
        })}

        {/* Marcador temporal indicativo de la coordenada seleccionada (siempre independiente) */}
        {validSelectedLocation && (
          <Marker
            position={[validSelectedLocation.lat, validSelectedLocation.lng]}
            icon={createColoredMarkerIcon(SELECTED_LOCATION_MARKER_COLOR)}
          >
            <Popup className="incident-popup">
              <div className="incident-popup-card">
                <div className="incident-popup-header">
                  <span className="status-badge status-draft">Ubicacion Seleccionada</span>
                </div>
                <p className="incident-popup-description">
                  Coordenadas preparadas para el formulario de alta.
                </p>
              </div>
            </Popup>
          </Marker>
        )}
      </MapContainer>
    </div>
  );
}

const MemoizedIncidentsMap = React.memo(IncidentsMap);
export default MemoizedIncidentsMap;
