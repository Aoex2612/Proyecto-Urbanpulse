/**
 * @fileoverview Vista unificada del Dashboard Operativo (`/operational-dashboard`) para operadores,
 * técnicos de mantenimiento y administradores en UrbanPulse (Feature 016, RF-1 a RF-39).
 * Orquesta de forma sincronizada las seis tarjetas KPI informativas, la barra de filtrado
 * multicriterio con aislamiento de rol, el mapa interactivo por área visible, el listado
 * paginado de solo consulta y el modal de detalle en modo estrictamente solo lectura.
 */

import { useState, useEffect, useCallback, useMemo, useRef } from 'react';
import { Link } from 'react-router-dom';
import Navbar from '../components/Navbar';
import OperationalKpiGrid from '../components/Dashboard/OperationalKpiGrid';
import OperationalIncidentsList from '../components/Dashboard/OperationalIncidentsList';
import IncidentFilterBar from '../components/Filters/IncidentFilterBar';
import { IncidentsMap, IncidentDetailModal } from '../components/Map';
import { DEFAULT_MAP_ZOOM } from '../components/Map/mapConstants';
import operationalDashboardService from '../services/operationalDashboardService';
import triageService from '../services/triageService';
import authService from '../services/authService';
import { combineDateRanges } from '../utils/dateUtils';
import { decodeMapIncident } from '../utils/mapIncidentCodec';
import logger from '../utils/logger';
import './OperationalDashboardPage.css';

/**
 * Límites geográficos iniciales del área visible de Málaga por defecto.
 *
 * @type {{minLat: number, maxLat: number, minLng: number, maxLng: number}}
 */
const DEFAULT_MAP_BOUNDS = {
  minLat: 36.65,
  maxLat: 36.79,
  minLng: -4.52,
  maxLng: -4.32,
};

/**
 * Viewport cartográfico inicial por defecto.
 *
 * @type {{minLat: number, maxLat: number, minLng: number, maxLng: number, zoom: number}}
 */
const DEFAULT_MAP_VIEWPORT = {
  ...DEFAULT_MAP_BOUNDS,
  zoom: DEFAULT_MAP_ZOOM,
};

/**
 * Tolerancia numérica para comparar coordenadas de viewports consecutivos de Leaflet.
 *
 * @type {number}
 */
const VIEWPORT_EPSILON = 1e-5;

/**
 * Tamaño de página por defecto del listado operativo (RF-28).
 *
 * @type {number}
 */
const DEFAULT_PAGE_SIZE = 10;

/**
 * Criterios iniciales vacíos de la barra de filtros.
 *
 * @type {{text: string, category: string, startDate: string, endDate: string, status: string, district: string, priority: string, department: string}}
 */
const INITIAL_FILTERS = {
  text: '',
  category: '',
  startDate: '',
  endDate: '',
  status: '',
  district: '',
  priority: '',
  department: '',
};

/**
 * Compara dos viewports cartográficos dentro de una tolerancia numérica pequeña
 * para evitar relanzar consultas duplicadas tras recálculos internos de Leaflet.
 *
 * @param {Object|null} a - Primer viewport.
 * @param {Object|null} b - Segundo viewport.
 * @returns {boolean} `true` si ambos viewports son equivalentes.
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
 * Determina si un error corresponde a una petición abortada mediante {@link AbortController}.
 *
 * @param {unknown} err - Error capturado en la promesa HTTP.
 * @returns {boolean} `true` si la consulta fue cancelada intencionadamente.
 */
const isRequestCanceled = (err) =>
  err?.code === 'ERR_CANCELED' ||
  err?.name === 'CanceledError' ||
  err?.name === 'AbortError';

/**
 * Transforma los criterios crudos de `IncidentFilterBar` y las fechas normalizadas
 * al formato esperado por `operationalDashboardService`.
 *
 * @param {Object} criteria - Criterios emitidos por la barra de filtros.
 * @param {string|null} startIso - Límite inicial en ISO-8601 UTC o `null`.
 * @param {string|null} endIso - Límite final en ISO-8601 UTC o `null`.
 * @returns {Object} Objeto de filtros preparado para los endpoints del Dashboard Operativo.
 */
const toOperationalApiFilters = (criteria, startIso, endIso) => ({
  text: criteria.text || undefined,
  category: criteria.category || undefined,
  status: criteria.status || undefined,
  district: criteria.district || undefined,
  priority: criteria.priority || undefined,
  department: criteria.department || undefined,
  start: startIso || undefined,
  end: endIso || undefined,
});

/**
 * Comprueba si cambió algún criterio distinto del campo de búsqueda textual.
 *
 * @param {Object} prevCriteria - Criterios previos de la barra de filtros.
 * @param {Object} nextCriteria - Nuevos criterios recibidos.
 * @returns {boolean} `true` si cambió cualquier filtro distinto de `text`.
 */
const hasNonTextFilterChanged = (prevCriteria, nextCriteria) =>
  prevCriteria.category !== nextCriteria.category ||
  prevCriteria.startDate !== nextCriteria.startDate ||
  prevCriteria.endDate !== nextCriteria.endDate ||
  prevCriteria.status !== nextCriteria.status ||
  prevCriteria.district !== nextCriteria.district ||
  prevCriteria.priority !== nextCriteria.priority ||
  prevCriteria.department !== nextCriteria.department;

/**
 * Página principal del Dashboard Operativo para operadores, técnicos y administradores.
 *
 * @returns {import('react').JSX.Element} Vista completa del Dashboard Operativo.
 */
export default function OperationalDashboardPage() {
  const user = useMemo(() => {
    return typeof authService.getCurrentUser === 'function'
      ? authService.getCurrentUser()
      : authService.getUser();
  }, []);

  const isTechnician = user?.role === 'TECHNICIAN';
  const managementLabel = isTechnician ? 'Ir a Mis Asignaciones' : 'Ir al Panel de Operador';
  const subtitleText = isTechnician
    ? 'Mis incidencias asignadas'
    : 'Supervisión global de la ciudad';

  // Estado de filtros válidos aplicados y validaciones locales
  const [activeFilters, setActiveFilters] = useState(INITIAL_FILTERS);
  const [dateRangeError, setDateRangeError] = useState('');

  // Catálogo de departamentos (solo OPERATOR / ADMIN, fallo local no bloqueante)
  const [departments, setDepartments] = useState([]);
  const [departmentDisabled, setDepartmentDisabled] = useState(false);
  const [departmentError, setDepartmentError] = useState('');

  // Estado de KPIs operativos
  const [kpis, setKpis] = useState(null);
  const [loadingKpis, setLoadingKpis] = useState(true);

  // Estado del mapa operativo
  const [clusters, setClusters] = useState([]);
  const [mapIncidents, setMapIncidents] = useState([]);
  const [mapTotalElements, setMapTotalElements] = useState(0);
  const [truncated, setTruncated] = useState(false);
  const [loadingMap, setLoadingMap] = useState(true);

  // Estado del listado paginado operativo
  const [listIncidents, setListIncidents] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [listTotalElements, setListTotalElements] = useState(0);
  const [loadingList, setLoadingList] = useState(true);

  // Error global de los 3 bloques principales (RF-36)
  const [globalError, setGlobalError] = useState(null);

  // Estado del modal de detalle en modo solo lectura y su error local (RF-31, RF-37)
  const [selectedIncident, setSelectedIncident] = useState(null);
  const [isDetailLoading, setIsDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState(null);

  // Referencias de control de concurrencia, timers y estado vigente
  const viewportRef = useRef(DEFAULT_MAP_VIEWPORT);
  const pageRef = useRef(0);
  const prevCriteriaRef = useRef(INITIAL_FILTERS);
  const lastValidFiltersRef = useRef({
    criteria: INITIAL_FILTERS,
    apiFilters: toOperationalApiFilters(INITIAL_FILTERS, null, null),
  });

  const textDebounceRef = useRef(null);
  const viewportDebounceRef = useRef(null);

  const kpisAbortRef = useRef(null);
  const mapAbortRef = useRef(null);
  const listAbortRef = useRef(null);
  const detailAbortRef = useRef(null);

  const kpisSeqRef = useRef(0);
  const mapSeqRef = useRef(0);
  const listSeqRef = useRef(0);
  const detailSeqRef = useRef(0);
  const lastDetailIdRef = useRef(null);

  /**
   * Consulta los seis indicadores generales operativos descartando respuestas canceladas u obsoletas.
   *
   * @param {Object} apiFilters - Parámetros de filtro normalizados.
   * @returns {Promise<void>}
   */
  const fetchKpis = useCallback(async (apiFilters) => {
    if (kpisAbortRef.current) {
      kpisAbortRef.current.abort();
    }
    const controller = new AbortController();
    kpisAbortRef.current = controller;
    const seq = ++kpisSeqRef.current;

    setLoadingKpis(true);

    try {
      const data = await operationalDashboardService.getOperationalKpis(apiFilters, {
        signal: controller.signal,
      });
      if (!controller.signal.aborted && kpisSeqRef.current === seq) {
        setKpis(data ?? null);
        setLoadingKpis(false);
      }
    } catch (err) {
      if (controller.signal.aborted || isRequestCanceled(err) || kpisSeqRef.current !== seq) {
        return;
      }
      logger.error('Error al cargar los KPIs del Dashboard Operativo', {
        operation: 'getOperationalKpis',
        error: err,
      });
      setGlobalError(
        err?.response?.data?.message ||
          'No se pudieron cargar los indicadores del Dashboard Operativo. Por favor, inténtalo de nuevo.'
      );
      setLoadingKpis(false);
    }
  }, []);

  /**
   * Consulta las agrupaciones o marcadores del mapa operativo para el viewport actual.
   *
   * @param {Object} viewport - Área visible y nivel de zoom actual.
   * @param {Object} apiFilters - Parámetros de filtro normalizados.
   * @returns {Promise<void>}
   */
  const fetchMap = useCallback(async (viewport, apiFilters) => {
    if (mapAbortRef.current) {
      mapAbortRef.current.abort();
    }
    const controller = new AbortController();
    mapAbortRef.current = controller;
    const seq = ++mapSeqRef.current;

    setLoadingMap(true);

    try {
      const data = await operationalDashboardService.getOperationalMapClusters(
        viewport,
        apiFilters,
        { signal: controller.signal }
      );
      if (!controller.signal.aborted && mapSeqRef.current === seq) {
        const rawClusters = Array.isArray(data?.clusters) ? data.clusters : [];
        const rawIncidents = Array.isArray(data?.incidents) ? data.incidents : [];
        const decodedIncidents = rawIncidents.map(decodeMapIncident);
        const computedTotal =
          typeof data?.totalElements === 'number'
            ? data.totalElements
            : rawClusters.reduce((acc, item) => acc + (Number(item?.count) || 0), 0) +
              decodedIncidents.length;

        setClusters(rawClusters);
        setMapIncidents(decodedIncidents);
        setMapTotalElements(computedTotal);
        setTruncated(Boolean(data?.truncated));
        setLoadingMap(false);
      }
    } catch (err) {
      if (controller.signal.aborted || isRequestCanceled(err) || mapSeqRef.current !== seq) {
        return;
      }
      logger.error('Error al cargar el mapa del Dashboard Operativo', {
        operation: 'getOperationalMapClusters',
        error: err,
      });
      setGlobalError(
        err?.response?.data?.message ||
          'No se pudieron cargar las incidencias en el mapa operativo. Por favor, inténtalo de nuevo.'
      );
      setLoadingMap(false);
    }
  }, []);

  /**
   * Consulta una página del listado operativo de incidencias.
   *
   * @param {Object} apiFilters - Parámetros de filtro normalizados.
   * @param {number} targetPage - Índice de página basado en cero.
   * @returns {Promise<void>}
   */
  const fetchList = useCallback(async (apiFilters, targetPage) => {
    if (listAbortRef.current) {
      listAbortRef.current.abort();
    }
    const controller = new AbortController();
    listAbortRef.current = controller;
    const seq = ++listSeqRef.current;

    setLoadingList(true);

    try {
      const data = await operationalDashboardService.getOperationalIncidentsPage(
        apiFilters,
        targetPage,
        DEFAULT_PAGE_SIZE,
        { signal: controller.signal }
      );
      if (!controller.signal.aborted && listSeqRef.current === seq) {
        setListIncidents(Array.isArray(data?.content) ? data.content : []);
        setListTotalElements(Number(data?.totalElements) || 0);
        setTotalPages(Number(data?.totalPages) || 0);
        setPage(Number(data?.page ?? targetPage) || 0);
        setLoadingList(false);
      }
    } catch (err) {
      if (controller.signal.aborted || isRequestCanceled(err) || listSeqRef.current !== seq) {
        return;
      }
      logger.error('Error al cargar el listado del Dashboard Operativo', {
        operation: 'getOperationalIncidentsPage',
        error: err,
      });
      setGlobalError(
        err?.response?.data?.message ||
          'No se pudo cargar el listado de incidencias operativas. Por favor, inténtalo de nuevo.'
      );
      setLoadingList(false);
    }
  }, []);

  /**
   * Lanza en paralelo los tres bloques principales del Dashboard Operativo.
   *
   * @param {Object} apiFilters - Parámetros de filtro normalizados.
   * @param {Object} viewport - Viewport cartográfico vigente.
   * @param {number} targetPage - Página solicitada del listado.
   * @returns {void}
   */
  const loadAllBlocks = useCallback(
    (apiFilters, viewport, targetPage) => {
      setGlobalError(null);
      fetchKpis(apiFilters);
      fetchMap(viewport, apiFilters);
      fetchList(apiFilters, targetPage);
    },
    [fetchKpis, fetchMap, fetchList]
  );

  // Carga inicial de los tres bloques y limpieza de timers/peticiones al desmontar
  useEffect(() => {
    let isMounted = true;

    Promise.resolve().then(() => {
      if (!isMounted) {
        return;
      }
      loadAllBlocks(
        lastValidFiltersRef.current.apiFilters,
        viewportRef.current,
        pageRef.current
      );
    });

    return () => {
      isMounted = false;
      if (textDebounceRef.current) {
        clearTimeout(textDebounceRef.current);
        textDebounceRef.current = null;
      }
      if (viewportDebounceRef.current) {
        clearTimeout(viewportDebounceRef.current);
        viewportDebounceRef.current = null;
      }
      kpisAbortRef.current?.abort();
      mapAbortRef.current?.abort();
      listAbortRef.current?.abort();
      detailAbortRef.current?.abort();
    };
  }, [loadAllBlocks]);

  // Carga del catálogo de departamentos solo para OPERATOR / ADMIN (RF-22, RF-37)
  useEffect(() => {
    if (isTechnician || typeof triageService.getDepartments !== 'function') {
      return undefined;
    }

    let isMounted = true;

    triageService
      .getDepartments()
      .then((data) => {
        if (!isMounted) {
          return;
        }
        setDepartments(Array.isArray(data) ? data : []);
        setDepartmentDisabled(false);
        setDepartmentError('');
      })
      .catch((err) => {
        logger.error('No se pudo cargar el catálogo de departamentos en el Dashboard Operativo', {
          operation: 'getDepartments',
          error: err,
        });
        if (!isMounted) {
          return;
        }
        setDepartments([]);
        setDepartmentDisabled(true);
        setDepartmentError('No se pudo cargar el catálogo de departamentos.');
      });

    return () => {
      isMounted = false;
    };
  }, [isTechnician]);

  /**
   * Aplica criterios de filtrado válidos, reinicia la paginación a `0`
   * y recarga los tres bloques en paralelo.
   *
   * @param {Object} criteria - Criterios validados de `IncidentFilterBar`.
   * @param {Object} apiFilters - Parámetros normalizados para la API.
   * @returns {void}
   */
  const applyValidFilters = useCallback(
    (criteria, apiFilters) => {
      lastValidFiltersRef.current = { criteria, apiFilters };
      setActiveFilters(criteria);
      pageRef.current = 0;
      setPage(0);
      loadAllBlocks(apiFilters, viewportRef.current, 0);
    },
    [loadAllBlocks]
  );

  /**
   * Gestiona los cambios de la barra de filtros validando rangos de fechas
   * y aplicando retardo de 300 ms únicamente en la búsqueda por texto libre (RF-21, RF-25).
   *
   * @param {Object} nextCriteria - Nuevo estado completo de criterios de filtrado.
   * @returns {void}
   */
  const handleFilterChange = useCallback(
    (nextCriteria) => {
      const prevCriteria = prevCriteriaRef.current;
      prevCriteriaRef.current = nextCriteria;

      const combinedRange = combineDateRanges(
        {},
        {
          start: nextCriteria.startDate,
          end: nextCriteria.endDate,
        }
      );

      if (combinedRange.isInvalidRange) {
        if (textDebounceRef.current) {
          clearTimeout(textDebounceRef.current);
          textDebounceRef.current = null;
        }
        setDateRangeError(
          'El rango de fechas no es válido: la fecha de inicio no puede ser posterior a la fecha de fin.'
        );
        return;
      }

      setDateRangeError('');
      const nextApiFilters = toOperationalApiFilters(
        nextCriteria,
        combinedRange.start,
        combinedRange.end
      );

      const textChanged = nextCriteria.text !== prevCriteria.text;
      const otherChanged = hasNonTextFilterChanged(prevCriteria, nextCriteria);

      if (textChanged && !otherChanged) {
        if (textDebounceRef.current) {
          clearTimeout(textDebounceRef.current);
        }
        textDebounceRef.current = setTimeout(() => {
          textDebounceRef.current = null;
          applyValidFilters(nextCriteria, nextApiFilters);
        }, 300);
        return;
      }

      if (textDebounceRef.current) {
        clearTimeout(textDebounceRef.current);
        textDebounceRef.current = null;
      }
      applyValidFilters(nextCriteria, nextApiFilters);
    },
    [applyValidFilters]
  );

  /**
   * Gestiona el desplazamiento o zoom del mapa aplicando debounce de 300 ms
   * y recargando únicamente los marcadores/clusters del área visible (RF-17, RF-26, RF-29).
   *
   * @param {{minLat: number, maxLat: number, minLng: number, maxLng: number, zoom?: number}} nextViewport - Nuevo viewport emitido por Leaflet.
   * @returns {void}
   */
  const handleViewportChange = useCallback(
    (nextViewport) => {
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
        if (areViewportsEqual(viewportRef.current, normalizedViewport)) {
          return;
        }
        viewportRef.current = normalizedViewport;
        fetchMap(normalizedViewport, lastValidFiltersRef.current.apiFilters);
      }, 300);
    },
    [fetchMap]
  );

  /**
   * Cambia la página activa del listado operativo recargando únicamente el listado (RF-30).
   *
   * @param {number} nextPage - Índice de la nueva página solicitada (base 0).
   * @returns {void}
   */
  const handlePageChange = useCallback(
    (nextPage) => {
      pageRef.current = nextPage;
      setPage(nextPage);
      fetchList(lastValidFiltersRef.current.apiFilters, nextPage);
    },
    [fetchList]
  );

  /**
   * Refresca manualmente los tres bloques manteniendo filtros, viewport y página vigentes (RF-34).
   *
   * @returns {void}
   */
  const handleManualRefresh = useCallback(() => {
    loadAllBlocks(
      lastValidFiltersRef.current.apiFilters,
      viewportRef.current,
      pageRef.current
    );
  }, [loadAllBlocks]);

  /**
   * Carga el detalle completo de una incidencia en modo solo lectura sin afectar
   * al estado global del dashboard en caso de fallo (RF-31, RF-37).
   *
   * @param {Object|string} incident - Incidencia seleccionada o su identificador público.
   * @returns {Promise<void>}
   */
  const loadIncidentDetail = useCallback(async (incident) => {
    const id =
      typeof incident === 'string' || typeof incident === 'number'
        ? incident
        : incident?.publicId ?? incident?.id;
    if (!id) {
      return;
    }

    lastDetailIdRef.current = id;
    if (detailAbortRef.current) {
      detailAbortRef.current.abort();
    }
    const controller = new AbortController();
    detailAbortRef.current = controller;
    const seq = ++detailSeqRef.current;

    setIsDetailLoading(true);
    setDetailError(null);

    try {
      const detail = await operationalDashboardService.getOperationalIncidentById(id, {
        signal: controller.signal,
      });
      if (!controller.signal.aborted && detailSeqRef.current === seq) {
        setSelectedIncident(detail ?? incident);
        setIsDetailLoading(false);
      }
    } catch (err) {
      if (controller.signal.aborted || isRequestCanceled(err) || detailSeqRef.current !== seq) {
        return;
      }
      logger.error('Error al cargar el detalle operativo de la incidencia', {
        operation: 'getOperationalIncidentById',
        incidentId: id,
        error: err,
      });
      setDetailError(
        err?.response?.data?.message ||
          'No se pudo cargar el detalle de la incidencia seleccionada.'
      );
      setIsDetailLoading(false);
    }
  }, []);

  /**
   * Abre el detalle de la incidencia seleccionada desde el mapa o el listado.
   *
   * @param {Object} incident - Incidencia seleccionada.
   * @returns {void}
   */
  const handleSelectIncident = useCallback(
    (incident) => {
      loadIncidentDetail(incident);
    },
    [loadIncidentDetail]
  );

  /**
   * Cierra el modal de detalle e invalida cualquier consulta de detalle en curso.
   *
   * @returns {void}
   */
  const handleCloseDetailModal = useCallback(() => {
    detailAbortRef.current?.abort();
    detailSeqRef.current += 1;
    setIsDetailLoading(false);
    setDetailError(null);
    setSelectedIncident(null);
  }, []);

  const isAnyMainBlockLoading = loadingKpis || loadingMap || loadingList;
  const hasDateFilter = Boolean(activeFilters.startDate || activeFilters.endDate);
  const totalFiltered = Number(
    listTotalElements > 0
      ? listTotalElements
      : (kpis?.totalFilteredIncidents ?? listTotalElements ?? 0)
  );
  const visibleMapCount = clusters.length + mapIncidents.length;

  const noResultsCityMessage = isTechnician
    ? 'No tienes incidencias asignadas actualmente'
    : 'No hay incidencias para los filtros activos';

  const mapEmptyMessage =
    totalFiltered > 0 && visibleMapCount === 0
      ? 'No hay incidencias en el área visible del mapa'
      : noResultsCityMessage;

  return (
    <div className="operational-dashboard-page">
      <Navbar />

      <main className="operational-dashboard-main">
        {/* Cabecera operativa contextual (RF-33, RF-34, RF-35) */}
        <header className="operational-dashboard-header">
          <div className="operational-header-titles">
            <h1 className="operational-dashboard-title">Dashboard Operativo</h1>
            <p className="operational-dashboard-subtitle">{subtitleText}</p>
          </div>

          <div className="operational-header-actions">
            <Link to="/operator-panel" className="operational-management-link">
              {managementLabel}
            </Link>
            <button
              type="button"
              className="operational-refresh-btn"
              onClick={handleManualRefresh}
              disabled={isAnyMainBlockLoading}
              aria-label="Actualizar datos del Dashboard Operativo"
            >
              {isAnyMainBlockLoading ? 'Actualizando...' : 'Actualizar'}
            </button>
          </div>
        </header>

        {/* Barra de filtrado multicriterio (RF-7, RF-8, RF-20 a RF-25, RF-37) */}
        <IncidentFilterBar
          onFilterChange={handleFilterChange}
          userRole={user?.role}
          showDepartmentFilter={!isTechnician}
          departments={departments}
          departmentDisabled={departmentDisabled}
          departmentError={departmentError}
          lockedAssignedScope={isTechnician}
          dateRangeError={dateRangeError}
          hideNoResultsNotice={true}
          isLoading={isAnyMainBlockLoading}
        />

        {/* Estado de carga o error local del detalle individual (RF-37) */}
        {isDetailLoading && (
          <div className="operational-detail-status" role="status" aria-live="polite">
            Cargando detalle de la incidencia...
          </div>
        )}

        {detailError && (
          <div className="operational-detail-error" role="alert" aria-live="assertive">
            <span className="operational-detail-error-text">{detailError}</span>
            <div className="operational-detail-error-actions">
              <button
                type="button"
                className="operational-btn-retry"
                onClick={() => loadIncidentDetail(lastDetailIdRef.current)}
              >
                Reintentar
              </button>
              <button
                type="button"
                className="operational-btn-dismiss"
                onClick={() => setDetailError(null)}
              >
                Cerrar
              </button>
            </div>
          </div>
        )}

        {/* Área operativa o estado de error global con reintento manual (RF-36) */}
        {globalError ? (
          <section
            className="operational-global-error"
            role="alert"
            aria-live="assertive"
            aria-label="Error en el Dashboard Operativo"
          >
            <h2 className="operational-global-error-title">
              No se pudo cargar el Dashboard Operativo
            </h2>
            <p className="operational-global-error-message">{globalError}</p>
            <button
              type="button"
              className="operational-btn-retry"
              onClick={handleManualRefresh}
            >
              Reintentar
            </button>
          </section>
        ) : (
          <>
            <OperationalKpiGrid
              kpis={kpis}
              loading={loadingKpis}
              hasDateFilter={hasDateFilter}
            />

            <div className="operational-split-layout">
              <section
                className="operational-map-panel"
                aria-label="Mapa operativo de incidencias"
              >
                <IncidentsMap
                  isSelectingLocation={false}
                  clusters={clusters}
                  incidents={mapIncidents}
                  totalElements={mapTotalElements}
                  truncated={truncated}
                  onViewportChange={handleViewportChange}
                  onSelectIncident={handleSelectIncident}
                  emptyMessage={mapEmptyMessage}
                  className="operational-map-view"
                />
              </section>

              <div className="operational-list-panel">
                <OperationalIncidentsList
                  incidents={listIncidents}
                  page={page}
                  totalPages={totalPages}
                  totalElements={listTotalElements}
                  loading={loadingList}
                  onPageChange={handlePageChange}
                  onSelectIncident={handleSelectIncident}
                  emptyMessage={noResultsCityMessage}
                />
              </div>
            </div>
          </>
        )}
      </main>

      {selectedIncident && (
        <IncidentDetailModal
          isOpen={Boolean(selectedIncident)}
          incident={selectedIncident}
          onClose={handleCloseDetailModal}
          readOnly={true}
          currentUser={user}
          managementLink={{
            to: '/operator-panel',
            label: managementLabel,
          }}
        />
      )}
    </div>
  );
}
