/**
 * @fileoverview Servicio cliente HTTP para el Dashboard Operativo unificado de UrbanPulse.
 * Consume los cuatro endpoints dedicados bajo `/api/v2/dashboard/operational` para
 * operadores municipales, técnicos de mantenimiento y administradores, con limpieza de
 * parámetros vacíos, traducción de filtros de departamento y soporte nativo de
 * cancelación mediante {@link AbortSignal}.
 */

import api from './api';
import { normalizeIncidentPage } from './incidentService';

const BASE_URL = '/api/v2/dashboard/operational';

/**
 * Elimina claves con valor `undefined`, `null` o cadena vacía de un diccionario de parámetros.
 *
 * @param {Object} [params={}] - Diccionario original de parámetros de consulta.
 * @returns {Object} Diccionario depurado listo para serializarse como query params.
 */
const cleanParams = (params = {}) =>
  Object.fromEntries(
    Object.entries(params || {}).filter(([, value]) => value !== undefined && value !== null && value !== '')
  );

/**
 * Normaliza y limpia los criterios de filtrado del Dashboard Operativo.
 * <p>
 * Traduce el valor de interfaz `department === 'unassigned'` al parámetro `unassignedDepartment: true`
 * y cualquier otro identificador de departamento no vacío a `departmentId`, manteniendo
 * compatibilidad si el llamador ya envía `departmentId` o `unassignedDepartment` directamente.
 * </p>
 *
 * @param {Object} [filters={}] - Criterios de filtrado activos.
 * @param {string} [filters.text] - Texto libre sobre título o descripción.
 * @param {string} [filters.category] - Categoría temática de la incidencia.
 * @param {string} [filters.start] - Fecha/hora inicial en formato ISO-8601.
 * @param {string} [filters.end] - Fecha/hora final en formato ISO-8601.
 * @param {string} [filters.status] - Estado de la incidencia.
 * @param {string} [filters.district] - Distrito municipal.
 * @param {string} [filters.priority] - Prioridad técnica (`LOW`, `MEDIUM`, `HIGH`, `CRITICAL`).
 * @param {string} [filters.department] - Valor crudo del selector de departamento (`'unassigned'` o UUID).
 * @param {string} [filters.departmentId] - Identificador público UUID del departamento municipal.
 * @param {boolean} [filters.unassignedDepartment] - Filtra incidencias sin departamento asignado.
 * @returns {Object} Parámetros de filtro depurados para la API v2 del Dashboard Operativo.
 */
const buildFilterParams = (filters = {}) => {
  const { department, ...rest } = filters || {};
  const mapped = { ...rest };

  if (department !== undefined && department !== null && department !== '') {
    if (department === 'unassigned') {
      mapped.unassignedDepartment = true;
    } else if (mapped.departmentId === undefined || mapped.departmentId === null || mapped.departmentId === '') {
      mapped.departmentId = department;
    }
  }

  return cleanParams(mapped);
};

/**
 * Obtiene los seis indicadores clave de rendimiento (KPIs) del Dashboard Operativo
 * aplicando los filtros multicriterio y el aislamiento obligatorio por rol en servidor.
 *
 * @param {Object} [filters={}] - Criterios de filtrado activos.
 * @param {Object} [options={}] - Opciones adicionales de la petición HTTP.
 * @param {AbortSignal} [options.signal] - Señal de cancelación de {@link AbortController}.
 * @returns {Promise<{activeIncidents: number, pendingValidation: number, assignedOrInProgress: number, criticalOrSlaAtRisk: number, recentlyResolved: number, slaComplianceRate: number|null, evaluableSlaCount: number, totalFilteredIncidents: number, generatedAt: string}>} KPIs operativos calculados.
 * @throws {import('axios').AxiosError} Si ocurre un error HTTP o la petición es cancelada.
 */
export const getOperationalKpis = async (filters = {}, options = {}) => {
  const response = await api.get(`${BASE_URL}/kpis`, {
    params: buildFilterParams(filters),
    signal: options?.signal,
  });
  return response.data;
};

/**
 * Obtiene las agrupaciones geográficas (`CLUSTERS`) o marcadores individuales ligeros (`MARKERS`)
 * del mapa operativo dentro del área visible (`viewport`) y nivel de zoom indicados.
 *
 * @param {Object} [viewport={}] - Área visible y nivel de zoom del mapa.
 * @param {number} [viewport.minLat] - Latitud mínima del área visible.
 * @param {number} [viewport.maxLat] - Latitud máxima del área visible.
 * @param {number} [viewport.minLng] - Longitud mínima del área visible.
 * @param {number} [viewport.maxLng] - Longitud máxima del área visible.
 * @param {number} [viewport.zoom] - Nivel de zoom actual del mapa.
 * @param {Object} [filters={}] - Criterios de filtrado activos.
 * @param {Object} [options={}] - Opciones adicionales de la petición HTTP.
 * @param {AbortSignal} [options.signal] - Señal de cancelación de {@link AbortController}.
 * @returns {Promise<{mode: string, totalElements: number, clusters: Array<Object>, incidents: Array<Object>, truncated: boolean}>} Respuesta unificada de clusters o marcadores.
 * @throws {import('axios').AxiosError} Si ocurre un error HTTP o la petición es cancelada.
 */
export const getOperationalMapClusters = async (viewport = {}, filters = {}, options = {}) => {
  const viewportParams = cleanParams({
    minLat: viewport?.minLat,
    maxLat: viewport?.maxLat,
    minLng: viewport?.minLng,
    maxLng: viewport?.maxLng,
    zoom: viewport?.zoom,
  });
  const params = {
    ...viewportParams,
    ...buildFilterParams(filters),
  };

  const response = await api.get(`${BASE_URL}/map/clusters`, {
    params,
    signal: options?.signal,
  });
  return response.data;
};

/**
 * Obtiene una página de incidencias operativas ordenadas por fecha de creación descendente,
 * normalizando la respuesta al contrato canónico de paginación mediante {@link normalizeIncidentPage}.
 *
 * @param {Object} [filters={}] - Criterios de filtrado activos.
 * @param {number} [page=0] - Número de página basado en cero.
 * @param {number} [size=10] - Tamaño de página solicitado (entre 1 y 100).
 * @param {Object} [options={}] - Opciones adicionales de la petición HTTP.
 * @param {AbortSignal} [options.signal] - Señal de cancelación de {@link AbortController}.
 * @returns {Promise<{content: Array<Object>, totalElements: number, totalPages: number, page: number, size: number}>} Página normalizada de incidencias operativas.
 * @throws {import('axios').AxiosError} Si ocurre un error HTTP o la petición es cancelada.
 */
export const getOperationalIncidentsPage = async (filters = {}, page = 0, size = 10, options = {}) => {
  const resolvedPage = page ?? 0;
  const resolvedSize = size ?? 10;
  const params = {
    page: resolvedPage,
    size: resolvedSize,
    ...buildFilterParams(filters),
  };

  const response = await api.get(`${BASE_URL}/incidents`, {
    params,
    signal: options?.signal,
  });
  return normalizeIncidentPage(response.data, resolvedPage, resolvedSize);
};

/**
 * Obtiene el detalle completo de una incidencia operativa en modo solo lectura.
 *
 * @param {string} incidentId - Identificador público UUID de la incidencia.
 * @param {Object} [options={}] - Opciones adicionales de la petición HTTP.
 * @param {AbortSignal} [options.signal] - Señal de cancelación de {@link AbortController}.
 * @returns {Promise<Object>} Detalle completo de la incidencia operativa.
 * @throws {import('axios').AxiosError} Si la incidencia no existe (HTTP 404), es ajena al técnico (HTTP 403) o la petición es cancelada.
 */
export const getOperationalIncidentById = async (incidentId, options = {}) => {
  const response = await api.get(`${BASE_URL}/incidents/${incidentId}`, {
    signal: options?.signal,
  });
  return response.data;
};

const operationalDashboardService = {
  getOperationalKpis,
  getOperationalMapClusters,
  getOperationalIncidentsPage,
  getOperationalIncidentById,
};

export default operationalDashboardService;
