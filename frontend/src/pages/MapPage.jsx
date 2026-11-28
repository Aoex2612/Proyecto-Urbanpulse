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
import { filterIncidentsByDate, DATE_FILTER_PRESETS } from '../utils/dateUtils';
import logger from '../utils/logger';
import IncidentFilterBar from '../components/Filters/IncidentFilterBar';
import './MapPage.css';

/**
 * Criterios que se resuelven en servidor y activan la busqueda multicriterio (RF-12).
 * Las fechas se mantienen en cliente.
 * @type {string[]}
 */
const SERVER_FILTER_KEYS = ['text', 'category', 'status', 'district', 'priority', 'department'];

/**
 * Transforma los criterios de la barra de filtros en parametros de `searchIncidents`.
 * Los valores vacios se envian como `undefined` para que Axios los omita.
 * El departamento `unassigned` se traduce al flag `unassignedDepartment`.
 *
 * @param {Object} criteria - Criterios emitidos por `IncidentFilterBar`.
 * @returns {Object} Parametros de la busqueda multicriterio.
 */
const toSearchParams = (criteria) => ({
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
 * </p>
 *
 * @param {Object} incident - Marcador devuelto por `getMapIncidents()`.
 * @returns {Object} Marcador normalizado con identificador, titulo corto, categoria,
 * coordenadas, estado, prioridad y fecha de creacion.
 */
const adaptMapIncident = (incident) => ({
  id: incident?.id,
  title: incident?.title ?? '',
  category: incident?.category ?? '',
  latitude: incident?.latitude,
  longitude: incident?.longitude,
  status: incident?.status ?? '',
  priority: incident?.priority ?? '',
  createdAt: incident?.createdAt,
});

/**
 * Componente principal de la pagina del Mapa de Incidencias Urbanas.
 *
 * @returns {import('react').JSX.Element} Vista del mapa cartografico interactivo.
 */
export default function MapPage() {
  const [incidents, setIncidents] = useState([]);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState(null);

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

  // Resultado de la busqueda multicriterio en servidor (null = usar el conjunto completo)
  const [searchResults, setSearchResults] = useState(null);
  const [isSearching, setIsSearching] = useState(false);
  const activeSearchRequestIdRef = useRef(0);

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
  const canFilterInternal = Boolean(currentUser?.role) && currentUser.role !== 'CITIZEN';

  /**
   * Carga desde el backend el listado ligero de incidencias activas destinado al mapa.
   *
   * @param {boolean} [isManualRefresh=false] - Indica si la peticion proviene de un refresco manual.
   * @returns {Promise<void>}
   */
  const loadIncidents = useCallback(async (isManualRefresh = false) => {
    if (isManualRefresh) {
      setRefreshing(true);
    }
    setError(null);

    try {
      const data = await incidentService.getMapIncidents();
      setIncidents(Array.isArray(data) ? data.map(adaptMapIncident) : []);
    } catch (err) {
      const errorMsg =
        err?.response?.data?.message ||
        'No se pudieron cargar las incidencias en el mapa. Por favor, intentalo de nuevo.';
      setError(errorMsg);
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, []);

  // Carga inicial asincrona al montar la pagina
  useEffect(() => {
    let isMounted = true;

    Promise.resolve().then(() => {
      if (isMounted) {
        loadIncidents(false);
      }
    });

    // Catalogo de departamentos solo para roles internos (requiere autenticacion)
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
  }, [loadIncidents, canFilterInternal]);

  // Criterios "de servidor" activos; las fechas se filtran en cliente
  const hasServerCriteria = SERVER_FILTER_KEYS.some((key) => multiFilterCriteria[key]);

  const handleFilterChange = useCallback((criteria) => {
    const hasServer = SERVER_FILTER_KEYS.some((key) => criteria[key]);
    if (hasServer) {
      setIsSearching(true);
      setSearchResults(null);
    } else {
      setIsSearching(false);
      setSearchResults(null);
    }
    setMultiFilterCriteria(criteria);
  }, []);

  // Busqueda multicriterio con debounce de 300 ms, control de estado de carga y descarte de respuestas obsoletas
  useEffect(() => {
    if (!hasServerCriteria) {
      activeSearchRequestIdRef.current += 1;
      return undefined;
    }

    const requestId = ++activeSearchRequestIdRef.current;

    const timer = setTimeout(() => {
      incidentService
        .searchIncidents(toSearchParams(multiFilterCriteria))
        .then((data) => {
          if (activeSearchRequestIdRef.current === requestId) {
            setSearchResults(Array.isArray(data) ? data : []);
            setIsSearching(false);
          }
        })
        .catch((err) => {
          logger.error('Error en la busqueda multicriterio de incidencias', {
            operation: 'searchIncidents',
            criteria: toSearchParams(multiFilterCriteria),
            error: err,
          });
          if (activeSearchRequestIdRef.current === requestId) {
            setSearchResults(null);
            setIsSearching(false);
          }
        });
    }, 300);

    return () => {
      clearTimeout(timer);
    };
  }, [hasServerCriteria, multiFilterCriteria]);

  /**
   * Conmuta el modo de seleccion geografica en el mapa (RF-6 y RF-7).
   * Al cancelarse, descarta cualquier coordenada provisional previa.
   *
   * @returns {void}
   */
  const handleToggleSelectionMode = () => {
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
  const handleLocationSelected = (location) => {
    setSelectedLocation(location);
    setIsSelectingLocation(false);
    setIsCreateModalOpen(true);
  };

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
   * Callback invocado tras la creacion exitosa de una nueva incidencia (RF-11, RF-34).
   * Incorpora inmediatamente la nueva incidencia al estado para reflejar su marcador
   * en el mapa, establece las coordenadas de foco para el centrado suave flyTo (RF-34)
   * y despliega una notificacion de confirmacion.
   *
   * @param {Object} newIncident - Incidencia devuelta por la API con HTTP 201.
   * @returns {void}
   */
  const handleIncidentCreated = (newIncident) => {
    if (newIncident) {
      setIncidents((prev) => [
        newIncident,
        ...prev.filter((item) => item.id !== newIncident.id),
      ]);
    }
    setIsCreateModalOpen(false);
    setSelectedLocation(null);
    if (newIncident) {
      setFocusCoords({ lat: newIncident.latitude, lng: newIncident.longitude });
    }
    setToastMessage('¡Incidencia registrada con exito y posicionada en el mapa!');
  };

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
  const handleSelectIncident = (incident) => {
    loadIncidentDetail(incident);
  };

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

  // Filtrado temporal y multicriterio memoizado (HU19)
  const filteredIncidents = useMemo(() => {
    // Fallback resiliente: si no hay criterios de servidor o la busqueda falla, se usa el conjunto completo
    const baseIncidents = (hasServerCriteria ? searchResults : null) ?? incidents;
    const dateFiltered = filterIncidentsByDate(baseIncidents, dateFilter);
    return dateFiltered.filter((incident) => {
      if (multiFilterCriteria.text) {
        const q = multiFilterCriteria.text.toLowerCase();
        const matchTitle = (incident.title || '').toLowerCase().includes(q);
        const matchDesc = (incident.description || '').toLowerCase().includes(q);
        if (!matchTitle && !matchDesc) return false;
      }
      if (multiFilterCriteria.category && incident.category !== multiFilterCriteria.category) {
        return false;
      }
      if (multiFilterCriteria.status && incident.status !== multiFilterCriteria.status) {
        return false;
      }
      // El DTO ligero del mapa no trae distrito: mientras llega la busqueda en servidor
      // se muestra el conjunto completo en lugar de descartar todos los marcadores.
      if (multiFilterCriteria.district && incident.district !== undefined) {
        const incidentDistrict = (incident.district || '').trim().toLowerCase();
        if (
          !incidentDistrict ||
          incidentDistrict !== multiFilterCriteria.district.trim().toLowerCase()
        ) {
          return false;
        }
      }
      if (multiFilterCriteria.priority && incident.priority !== multiFilterCriteria.priority) {
        return false;
      }
      // Las asignaciones tampoco viajan en la respuesta ligera; el filtro se resuelve en servidor.
      if (
        multiFilterCriteria.department &&
        (incident.activeAssignments !== undefined || incident.assignments !== undefined)
      ) {
        const activeAssignments = (
          incident.activeAssignments ||
          incident.assignments ||
          []
        ).filter((a) => a.isActive !== false);
        if (multiFilterCriteria.department === 'unassigned') {
          if (activeAssignments.length > 0) return false;
        } else if (
          !activeAssignments.some(
            (a) => String(a.departmentId) === String(multiFilterCriteria.department)
          )
        ) {
          return false;
        }
      }
      if (multiFilterCriteria.startDate) {
        const created = new Date(incident.createdAt);
        const start = new Date(multiFilterCriteria.startDate);
        if (created < start) return false;
      }
      if (multiFilterCriteria.endDate) {
        const created = new Date(incident.createdAt);
        const end = new Date(multiFilterCriteria.endDate);
        end.setHours(23, 59, 59, 999);
        if (created > end) return false;
      }
      return true;
    });
  }, [incidents, searchResults, hasServerCriteria, dateFilter, multiFilterCriteria]);

  // Recuento de incidencias activas globales en la plataforma
  const totalActiveCount = useMemo(() => {
    return incidents.filter(
      (inc) => inc.status !== 'CLOSED' && inc.status !== 'REJECTED'
    ).length;
  }, [incidents]);

  // Recuento de incidencias activas que cumplen el filtro temporal actual
  const filteredActiveCount = useMemo(() => {
    return filteredIncidents.filter(
      (inc) => inc.status !== 'CLOSED' && inc.status !== 'REJECTED'
    ).length;
  }, [filteredIncidents]);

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
            aria-label={`Incidencias activas visibles: ${filteredActiveCount} de ${totalActiveCount}`}
          >
            <span className="counter-icon" aria-hidden="true">
              📍
            </span>
            <span className="counter-number">{filteredActiveCount}</span>
            <span className="counter-text">
              {dateFilter.preset === DATE_FILTER_PRESETS.ALL
                ? totalActiveCount === 1
                  ? 'incidencia activa'
                  : 'incidencias activas'
                : `de ${totalActiveCount} activas`}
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
              setLoading(true);
              loadIncidents(true);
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

          {/* Boton toggle de creacion / cancelacion de seleccion (RF-6 y RF-7) */}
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
        </div>
      </header>

      {!loading && !error && (
        <IncidentFilterBar
          onFilterChange={handleFilterChange}
          userRole={currentUser?.role}
          departments={departments}
          hasResults={filteredIncidents.length > 0}
          isLoading={isSearching}
        />
      )}

      {/* Barra interactiva de filtrado temporal de incidencias */}
      {!loading && !error && (
        <MapDateFilter
          filter={dateFilter}
          onFilterChange={setDateFilter}
          totalCount={totalActiveCount}
          filteredCount={filteredActiveCount}
        />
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
              loadIncidents(false);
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
            incidents={filteredIncidents}
            isSelectingLocation={isSelectingLocation}
            onLocationSelected={handleLocationSelected}
            onSelectIncident={handleSelectIncident}
            selectedLocation={selectedLocation}
            className="map-view-fullscreen"
            focusCoords={focusCoords}
            onFocusConsumed={() => setFocusCoords(null)}
          />
        )}
      </main>

      {/* Modal de alta asistida de incidencia (RF-8, RF-9, RF-10, RF-11, RF-12) */}
      {isCreateModalOpen && (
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
