/**
 * @fileoverview Vista principal del mapa cartografico interactivo (/map) en UrbanPulse.
 * Orquesta la visualizacion de incidencias geolocalizadas sobre Leaflet con OpenStreetMap,
 * la barra superior de mandos con resumen de incidencias no terminadas, la barra de filtrado
 * temporal con preset semanal por defecto, el boton toggle de captura geografica asistida,
 * el modal de alta de incidencia y el modal de detalle con auditoria.
 */

import { useState, useEffect, useCallback, useMemo, useRef } from 'react';
import { Link } from 'react-router-dom';
import authService from '../services/authService';
import incidentService from '../services/incidentService';
import triageService from '../services/triageService';
import {
  IncidentsMap,
  CreateIncidentModal,
  IncidentDetailModal,
  MapDateFilter,
} from '../components/Map';
import {
  resolveDateFilterBounds,
  combineDateRanges,
  DATE_FILTER_PRESETS,
} from '../utils/dateUtils';
import { DEFAULT_MAP_ZOOM } from '../components/Map/mapConstants';
import { decodeMapIncident } from '../utils/mapIncidentCodec';
import logger from '../utils/logger';
import IncidentFilterBar from '../components/Filters/IncidentFilterBar';
import './MapPage.css';

const DEFAULT_MAP_BOUNDS = {
  minLat: 36.65,
  maxLat: 36.79,
  minLng: -4.52,
  maxLng: -4.32,
};

const DEFAULT_MAP_VIEWPORT = {
  ...DEFAULT_MAP_BOUNDS,
  zoom: DEFAULT_MAP_ZOOM,
};

const VIEWPORT_EPSILON = 1e-5;

/**
 * Compara dos viewports cartograficos dentro de una tolerancia numerica pequena
 * para evitar relanzar consultas duplicadas tras recalculos internos de Leaflet.
 *
 * @param {Object} a - Primer viewport.
 * @param {Object} b - Segundo viewport.
 * @returns {boolean} True si ambos viewports son equivalentes.
 */
const areViewportsEqual = (a, b) => {
  if (!a || !b) {
    return false;
  }
  return (
    Math.abs(Number(a.minLat) - Number(b.minLat)) <= VIEWPORT_EPSILON &&
    Math.abs(Number(a.maxLat) - Number(b.maxLat)) <= VIEWPORT_EPSILON &&
    Math.abs(Number(a.minLng) - Number(b.minLng)) <= VIEWPORT_EPSILON &&
    Math.abs(Number(a.maxLng) - Number(b.maxLng)) <= VIEWPORT_EPSILON &&
    Number(a.zoom ?? DEFAULT_MAP_ZOOM) === Number(b.zoom ?? DEFAULT_MAP_ZOOM)
  );
};

/**
 * Determina si un error corresponde a una peticion abortada mediante {@link AbortController}.
 *
 * @param {unknown} err - Error capturado en la promesa HTTP.
 * @returns {boolean} True si la consulta fue cancelada intencionadamente.
 */
const isRequestCanceled = (err) =>
  err?.code === 'ERR_CANCELED' ||
  err?.name === 'CanceledError' ||
  err?.name === 'AbortError';

/**
 * Transforma los criterios de la barra de filtros en parametros del endpoint ligero `/map`.
 * Los valores vacios se envian como `undefined` para que el servicio los omita.
 * El departamento `unassigned` se traduce al flag `unassignedDepartment`.
 *
 * @param {Object} criteria - Criterios emitidos por `IncidentFilterBar`.
 * @returns {Object} Parametros de la busqueda multicriterio del mapa.
 */
const toMapFilterParams = (criteria) => ({
  text: criteria.text || undefined,
  category: criteria.category || undefined,
  status: criteria.status || undefined,
  district: criteria.district || undefined,
  priority: criteria.priority || undefined,
  departmentId:
    criteria.department && criteria.department !== 'unassigned'
      ? criteria.department
      : undefined,
  unassignedDepartment: criteria.department === 'unassigned' ? true : undefined,
});

/**
 * Adapta un marcador del DTO ligero del mapa a los campos que consume esta vista.
 * <p>
 * La seleccion explicita de campos evita incorporar al estado del mapa datos personales o
 * colecciones que el endpoint ligero no debe devolver (RF-1, RF-2 y RF-5). Los campos
 * opcionales ausentes se conservan como cadenas vacias para los filtros de la interfaz.
 * Los valores compactos del DTO (ADR-13) se restauran en `mapIncidentCodec` antes de
 * alimentar los filtros y la navegacion al detalle.
 * </p>
 *
 * @param {Object} incident - Marcador devuelto por `getMapIncidents()`.
 * @returns {Object} Marcador normalizado con identificador, titulo corto, categoria,
 * coordenadas, estado, prioridad y fecha de creacion.
 */
const adaptMapIncident = (incident) => decodeMapIncident(incident);

/**
 * Componente principal de la pagina del Mapa de Incidencias Urbanas.
 *
 * @returns {import('react').JSX.Element} Vista del mapa cartografico interactivo.
 */
export default function MapPage() {
  const [clusters, setClusters] = useState([]);
  const [incidents, setIncidents] = useState([]);
  const [totalElements, setTotalElements] = useState(0);
  const [truncated, setTruncated] = useState(false);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState(null);
  const [dateRangeWarning, setDateRangeWarning] = useState(null);
  const [mapViewport, setMapViewport] = useState(DEFAULT_MAP_VIEWPORT);
  const [refreshToken, setRefreshToken] = useState(0);
  const viewportDebounceRef = useRef(null);
  const abortControllerRef = useRef(null);

  /**
   * Actualiza el viewport activo del mapa con un debounce de 300 ms, evitando
   * disparos redundantes cuando las coordenadas y el zoom no cambian.
   *
   * @param {{minLat: number, maxLat: number, minLng: number, maxLng: number, zoom?: number}} nextViewport - Nuevo viewport emitido por el mapa.
   * @returns {void}
   */
  const handleViewportChange = useCallback((nextViewport) => {
    if (!nextViewport) {
      return;
    }
    const normalizedViewport = {
      minLat: nextViewport.minLat,
      maxLat: nextViewport.maxLat,
      minLng: nextViewport.minLng,
      maxLng: nextViewport.maxLng,
      zoom: nextViewport.zoom ?? DEFAULT_MAP_ZOOM,
    };
    if (viewportDebounceRef.current) {
      clearTimeout(viewportDebounceRef.current);
    }
    viewportDebounceRef.current = setTimeout(() => {
      viewportDebounceRef.current = null;
      setMapViewport((prev) =>
        areViewportsEqual(prev, normalizedViewport) ? prev : normalizedViewport
      );
    }, 300);
  }, []);

  useEffect(() => {
    return () => {
      if (viewportDebounceRef.current) {
        clearTimeout(viewportDebounceRef.current);
        viewportDebounceRef.current = null;
      }
    };
  }, []);

  // Estado del filtro temporal (preset predeterminado: 'week' - ultimos 7 dias)
  const [dateFilter, setDateFilter] = useState({
    preset: DATE_FILTER_PRESETS.WEEK,
    startDate: '',
    endDate: '',
  });

  // Criterios de filtrado multicriterio (HU19)
  const [multiFilterCriteria, setMultiFilterCriteria] = useState({
    text: '',
    category: '',
    startDate: '',
    endDate: '',
    status: '',
    district: '',
    priority: '',
    department: '',
  });

  const [isSearching, setIsSearching] = useState(false);

  // Catalogo de departamentos para el selector interno (no bloqueante)
  const [departments, setDepartments] = useState([]);

  // Estados de flujo de creacion asistida
  const [isSelectingLocation, setIsSelectingLocation] = useState(false);
  const [selectedLocation, setSelectedLocation] = useState(null);
  const [isCreateModalOpen, setIsCreateModalOpen] = useState(false);

  // Coordenadas de foco cartografico para centrado suave tras alta de incidencia (RF-34)
  const [focusCoords, setFocusCoords] = useState(null);

  // Estados de flujo de inspeccion de detalle (la ficha completa se carga bajo demanda)
  const [selectedIncident, setSelectedIncident] = useState(null);
  const [isDetailLoading, setIsDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState(null);
  const activeDetailRequestIdRef = useRef(0);
  const lastDetailIdRef = useRef(null);

  // Mensaje temporal de exito / feedback tras alta
  const [toastMessage, setToastMessage] = useState(null);

  // Obtener usuario autenticado en sesion
  const currentUser = useMemo(() => {
    return typeof authService.getCurrentUser === 'function'
      ? authService.getCurrentUser()
      : authService.getUser();
  }, []);

  const hasOperatorAccess = authService.hasAnyRole(['OPERATOR', 'ADMIN']);
  const canCreateIncident = authService.hasAnyRole([
    'CITIZEN',
    'OPERATOR',
    'ADMIN',
    'TECHNICIAN',
    'ANALYST',
  ]);
  const canFilterInternal = Boolean(currentUser?.role) && currentUser.role !== 'CITIZEN';

  // Carga del catalogo de departamentos para roles internos
  useEffect(() => {
    let isMounted = true;

    if (canFilterInternal && typeof triageService.getDepartments === 'function') {
      triageService
        .getDepartments()
        .then((data) => {
          if (isMounted && Array.isArray(data)) {
            setDepartments(data);
          }
        })
        .catch((err) => {
          logger.error('No se pudo cargar el catalogo de departamentos', {
            operation: 'getDepartments',
            error: err,
          });
        });
    }

    return () => {
      isMounted = false;
    };
  }, [canFilterInternal]);

  const handleFilterChange = useCallback((criteria) => {
    setIsSearching(true);
    setMultiFilterCriteria(criteria);
  }, []);

  // Consulta unificada de agrupaciones y marcadores del mapa con AbortController (RF-1, RF-9, RF-10)
  useEffect(() => {
    if (abortControllerRef.current) {
      abortControllerRef.current.abort();
      abortControllerRef.current = null;
    }

    const combinedRange = combineDateRanges(
      resolveDateFilterBounds(dateFilter),
      {
        start: multiFilterCriteria.startDate,
        end: multiFilterCriteria.endDate,
      }
    );

    if (combinedRange.isInvalidRange) {
      Promise.resolve().then(() => {
        setClusters([]);
        setIncidents([]);
        setTotalElements(0);
        setTruncated(false);
        setError(null);
        setDateRangeWarning(
          'El rango de fechas seleccionado no es valido: la fecha inicial no puede ser posterior a la fecha final.'
        );
        setLoading(false);
        setRefreshing(false);
        setIsSearching(false);
      });
      return undefined;
    }

    const controller = new AbortController();
    abortControllerRef.current = controller;

    const params = {
      minLat: mapViewport.minLat,
      maxLat: mapViewport.maxLat,
      minLng: mapViewport.minLng,
      maxLng: mapViewport.maxLng,
      zoom: mapViewport.zoom,
      ...toMapFilterParams(multiFilterCriteria),
      start: combinedRange.start || undefined,
      end: combinedRange.end || undefined,
    };

    Promise.resolve()
      .then(() => {
        if (controller.signal.aborted) {
          return null;
        }
        setDateRangeWarning(null);
        setError(null);
        return incidentService.getMapClusters(params, { signal: controller.signal });
      })
      .then((data) => {
        if (!data || controller.signal.aborted) {
          return;
        }
        const rawClusters = Array.isArray(data.clusters) ? data.clusters : [];
        const rawIncidents = Array.isArray(data.incidents) ? data.incidents : [];
        const decodedIncidents = rawIncidents.map(adaptMapIncident);
        const computedTotal =
          typeof data.totalElements === 'number'
            ? data.totalElements
            : rawClusters.reduce((acc, item) => acc + (Number(item?.count) || 0), 0) +
              decodedIncidents.length;

        setClusters(rawClusters);
        setIncidents(decodedIncidents);
        setTotalElements(computedTotal);
        setTruncated(Boolean(data.truncated));
        setLoading(false);
        setRefreshing(false);
        setIsSearching(false);
      })
      .catch((err) => {
        if (controller.signal.aborted || isRequestCanceled(err)) {
          return;
        }
        const errorMsg =
          err?.response?.data?.message ||
          'No se pudieron cargar las incidencias en el mapa. Por favor, intentalo de nuevo.';
        setError(errorMsg);
        setLoading(false);
        setRefreshing(false);
        setIsSearching(false);
      });

    return () => {
      controller.abort();
      if (abortControllerRef.current === controller) {
        abortControllerRef.current = null;
      }
    };
  }, [mapViewport, multiFilterCriteria, dateFilter, refreshToken]);

  /**
   * Conmuta el modo de seleccion geografica en el mapa (RF-6 y RF-7).
   * Al cancelarse, descarta cualquier coordenada provisional previa.
   *
   * @returns {void}
   */
  const handleToggleSelectionMode = () => {
    if (!canCreateIncident) {
      return;
    }
    if (isSelectingLocation) {
      // Cancelar seleccion (RF-7)
      setIsSelectingLocation(false);
      setSelectedLocation(null);
    } else {
      // Activar modo seleccion (RF-6)
      setIsSelectingLocation(true);
      setSelectedLocation(null);
    }
  };

  /**
   * Captura las coordenadas seleccionadas mediante un clic en el mapa de Leaflet (RF-8).
   * Desactiva el modo de seleccion y despliega el modal de alta con las coordenadas prefijadas.
   *
   * @param {{latitude: number, longitude: number}} location - Coordenadas geograficas seleccionadas.
   * @returns {void}
   */
  const handleLocationSelected = useCallback((location) => {
    if (!canCreateIncident) {
      return;
    }
    setSelectedLocation(location);
    setIsSelectingLocation(false);
    setIsCreateModalOpen(true);
  }, [canCreateIncident]);

  /**
   * Descarta la seleccion de coordenadas y cierra el modal de alta sin persistir datos (RF-9).
   * RF-35: focusCoords permanece null al cancelar porque solo se actualiza en handleIncidentCreated
   * (creacion exitosa), garantizando que el flyTo no se dispara en cancelaciones.
   *
   * @returns {void}
   */
  const handleCloseCreateModal = () => {
    setIsCreateModalOpen(false);
    setSelectedLocation(null);
    // RF-35: focusCoords no se modifica aqui; permanece null para evitar flyTo no deseado
  };

  /**
   * Callback invocado tras la creacion exitosa de una nueva incidencia (RF-11, RF-20, RF-21, RF-34).
   * Limpia el marcador temporal, cierra el modal, fija las coordenadas de foco para el
   * centrado suave flyTo y dispara la recarga desde el servicio para integrar la incidencia.
   *
   * @param {Object} newIncident - Incidencia devuelta por la API con HTTP 201.
   * @returns {void}
   */
  const handleIncidentCreated = useCallback((newIncident) => {
    setIsCreateModalOpen(false);
    setSelectedLocation(null);
    if (newIncident && newIncident.latitude != null && newIncident.longitude != null) {
      setFocusCoords({ lat: newIncident.latitude, lng: newIncident.longitude });
    }
    setToastMessage('¡Incidencia registrada con exito y posicionada en el mapa!');
    setRefreshToken((prev) => prev + 1);
  }, []);

  /**
   * Recupera la ficha completa de una incidencia antes de abrir su modal de detalle (RF-4).
   * <p>
   * El marcador del mapa solo contiene los campos ligeros, por lo que la descripcion, los
   * adjuntos y la informacion de contexto se obtienen con una consulta puntual por identificador.
   * Las respuestas obsoletas se descartan para que un clic rapido en otro marcador no reemplace
   * el detalle correcto.
   * </p>
   *
   * @param {Object|string} incident - Marcador del mapa o identificador de la incidencia.
   * @returns {Promise<void>}
   */
  const loadIncidentDetail = useCallback(async (incident) => {
    const id = typeof incident === 'string' ? incident : incident?.id;
    if (!id) {
      return;
    }

    lastDetailIdRef.current = id;
    const requestId = ++activeDetailRequestIdRef.current;
    setIsDetailLoading(true);
    setDetailError(null);

    try {
      const detail = await incidentService.getIncidentById(id);
      if (activeDetailRequestIdRef.current === requestId) {
        setSelectedIncident(detail ?? incident);
      }
    } catch (err) {
      logger.error('Error al recuperar el detalle completo de la incidencia', {
        operation: 'getIncidentById',
        incidentId: id,
        error: err,
      });
      if (activeDetailRequestIdRef.current === requestId) {
        setDetailError(
          err?.response?.data?.message ||
            'No se pudo cargar el detalle de la incidencia. Por favor, intentalo de nuevo.'
        );
      }
    } finally {
      if (activeDetailRequestIdRef.current === requestId) {
        setIsDetailLoading(false);
      }
    }
  }, []);

  /**
   * Solicita la ficha completa al seleccionar un marcador desde el popup de Leaflet (RF-3, RF-4, RF-18).
   *
   * @param {Object} incident - Marcador ligero de la incidencia a examinar.
   * @returns {void}
   */
  const handleSelectIncident = useCallback(
    (incident) => {
      loadIncidentDetail(incident);
    },
    [loadIncidentDetail]
  );

  /**
   * Limpia las coordenadas de foco una vez consumidas por el mapa.
   *
   * @returns {void}
   */
  const handleFocusConsumed = useCallback(() => {
    setFocusCoords(null);
  }, []);

  /**
   * Cierra el modal de inspeccion detallada y descarta cualquier carga pendiente.
   *
   * @returns {void}
   */
  const handleCloseDetailModal = () => {
    activeDetailRequestIdRef.current += 1;
    setIsDetailLoading(false);
    setDetailError(null);
    setSelectedIncident(null);
  };

  return (
    <div className="map-page-container">
      {/* Cabecera superior del mapa */}
      <header className="map-page-header">
        <div className="map-header-left">
          <Link to="/" className="map-nav-back" title="Volver al Portal Ciudadano">
            &larr; Portal Ciudadano
          </Link>
          <div className="map-title-group">
            <h1 className="map-main-title">Mapa de Incidencias Urbanas</h1>
            <span className="map-badge-city">Malaga</span>
          </div>
        </div>

        <div className="map-header-center">
          <div
            className="map-counter-chip"
            aria-label={`Incidencias visibles: ${totalElements}`}
          >
            <span className="counter-icon" aria-hidden="true">
              📍
            </span>
            <span className="counter-number">{totalElements}</span>
            <span className="counter-text">
              {totalElements === 1 ? 'incidencia visible' : 'incidencias visibles'}
            </span>
          </div>
        </div>

        <div className="map-header-actions">
          <Link
            to="/my-incidents"
            className="map-header-my-incidents-link"
            title="Ver mis incidencias reportadas"
          >
            Mis Incidencias
          </Link>
          {hasOperatorAccess && (
            <Link
              to="/operator-panel"
              className="map-header-operator-link"
              title="Ir al Centro de Triaje"
            >
              Panel de Operador
            </Link>
          )}

          {/* Boton de refresco manual */}
          <button
            type="button"
            className={`map-btn-refresh ${refreshing ? 'is-spinning' : ''}`}
            onClick={() => {
              setRefreshing(true);
              setRefreshToken((prev) => prev + 1);
            }}
            disabled={loading || refreshing}
            title="Actualizar listado de incidencias"
            aria-label="Actualizar incidencias"
          >
            <span className="refresh-icon" aria-hidden="true">
              🔄
            </span>
            <span className="refresh-label">{refreshing ? 'Cargando...' : 'Actualizar'}</span>
          </button>

          {/* Boton toggle de creacion / cancelacion de seleccion (RF-6 y RF-7); oculto para AUDITOR */}
          {canCreateIncident && (
            <button
              type="button"
              className={`map-btn-toggle-create ${
                isSelectingLocation ? 'mode-active' : 'mode-inactive'
              }`}
              onClick={handleToggleSelectionMode}
              aria-pressed={isSelectingLocation}
            >
              {isSelectingLocation ? (
                <>
                  <span className="toggle-btn-icon" aria-hidden="true">
                    ✖
                  </span>
                  <span>Cancelar seleccion</span>
                </>
              ) : (
                <>
                  <span className="toggle-btn-icon" aria-hidden="true">
                    ➕
                  </span>
                  <span>Crear incidencia</span>
                </>
              )}
            </button>
          )}
        </div>
      </header>

      {!loading && !error && (
        <IncidentFilterBar
          onFilterChange={handleFilterChange}
          userRole={currentUser?.role}
          departments={departments}
          hasResults={totalElements > 0}
          isLoading={isSearching}
        />
      )}

      {/* Barra interactiva de filtrado temporal de incidencias */}
      {!loading && !error && (
        <MapDateFilter
          filter={dateFilter}
          onFilterChange={setDateFilter}
          totalCount={totalElements}
          filteredCount={totalElements}
        />
      )}

      {/* Aviso controlado ante rango de fechas invertido */}
      {dateRangeWarning && !error && (
        <div className="map-error-alert map-date-warning" role="alert" aria-live="polite">
          <div className="error-alert-content">
            <span className="error-alert-icon" aria-hidden="true">
              ⚠️
            </span>
            <span className="error-alert-text">{dateRangeWarning}</span>
          </div>
        </div>
      )}

      {/* Banner / Toast de confirmacion tras crear una incidencia */}
      {toastMessage && (
        <aside className="map-toast-banner" role="status" aria-live="polite">
          <div className="toast-content">
            <span className="toast-icon" aria-hidden="true">
              ✅
            </span>
            <span className="toast-text">{toastMessage}</span>
          </div>
          <button
            type="button"
            className="toast-close-btn"
            onClick={() => setToastMessage(null)}
            aria-label="Cerrar notificacion"
          >
            ×
          </button>
        </aside>
      )}

      {/* Alerta de error en la consulta de incidencias con opcion de reintento */}
      {error && (
        <div className="map-error-alert" role="alert" aria-live="assertive">
          <div className="error-alert-content">
            <span className="error-alert-icon" aria-hidden="true">
              ⚠️
            </span>
            <span className="error-alert-text">{error}</span>
          </div>
          <button
            type="button"
            className="error-retry-btn"
            onClick={() => {
              setLoading(true);
              setRefreshToken((prev) => prev + 1);
            }}
          >
            Reintentar
          </button>
        </div>
      )}

      {/* Estado de carga de la ficha completa solicitada desde un marcador (RF-4, RF-15) */}
      {isDetailLoading && (
        <div className="map-detail-status" role="status" aria-live="polite">
          Cargando detalle completo de la incidencia...
        </div>
      )}

      {/* Error controlado al recuperar la ficha completa, con opcion de reintento */}
      {detailError && (
        <div className="map-error-alert" role="alert" aria-live="assertive">
          <div className="error-alert-content">
            <span className="error-alert-icon" aria-hidden="true">
              ⚠️
            </span>
            <span className="error-alert-text">{detailError}</span>
          </div>
          <button
            type="button"
            className="error-retry-btn"
            onClick={() => loadIncidentDetail(lastDetailIdRef.current)}
          >
            Reintentar
          </button>
        </div>
      )}

      {/* Contenedor principal del mapa cartografico */}
      <main className="map-page-main">
        {loading ? (
          <div className="map-loading-overlay" role="status" aria-live="polite">
            <div className="map-spinner" aria-hidden="true" />
            <p className="map-loading-text">Cargando mapa cartografico de Malaga...</p>
          </div>
        ) : (
          <IncidentsMap
            incidents={incidents}
            clusters={clusters}
            totalElements={totalElements}
            truncated={truncated}
            onViewportChange={handleViewportChange}
            isSelectingLocation={isSelectingLocation}
            onLocationSelected={handleLocationSelected}
            onSelectIncident={handleSelectIncident}
            selectedLocation={selectedLocation}
            className="map-view-fullscreen"
            focusCoords={focusCoords}
            onFocusConsumed={handleFocusConsumed}
          />
        )}
      </main>

      {/* Modal de alta asistida de incidencia (RF-8, RF-9, RF-10, RF-11, RF-12); bloqueado para AUDITOR */}
      {isCreateModalOpen && canCreateIncident && (
        <CreateIncidentModal
          isOpen={isCreateModalOpen}
          selectedLocation={selectedLocation}
          onClose={handleCloseCreateModal}
          onCancel={handleCloseCreateModal}
          onCreated={handleIncidentCreated}
        />
      )}

      {/* Modal de detalle completo y auditoria transversal (RF-2, RF-3, RF-18, RF-19) */}
      {selectedIncident && (
        <IncidentDetailModal
          isOpen={Boolean(selectedIncident)}
          incident={selectedIncident}
          onClose={handleCloseDetailModal}
          currentUser={currentUser}
        />
      )}
    </div>
  );
}
