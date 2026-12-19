/**
 * @fileoverview Servicio de gestión de incidencias urbanas, auditoría y adjuntos multimedia para UrbanPulse.
 * Proporciona métodos para consultar incidencias activas en el mapa, obtener detalles,
 * crear nuevas incidencias, actualizar el estado de una incidencia, consultar su historial de cambios,
 * subir/consultar archivos multimedia adjuntos (imágenes JPEG/PNG) y consultar comentarios públicos ciudadanos.
 */

import api from './api';
import logger from '../utils/logger';

/**
 * Obtiene la lista de todas las incidencias urbanas activas para representar en el mapa.
 * Excluye aquellas en estado CLOSED o REJECTED según las reglas del backend.
 *
 * @returns {Promise<Array<{id: number, title: string, description: string, category: string, status: string, priority: string, latitude: number, longitude: number, citizenId: number, citizenName: string, citizenEmail: string, createdAt: string, updatedAt: string}>>} Lista de incidencias activas.
 * @throws {import('axios').AxiosError} Si ocurre un error durante la petición HTTP.
 */
export const getAllIncidents = async () => {
  const response = await api.get('/api/v2/incidents');
  return response.data;
};

/**
 * Obtiene los detalles de una incidencia específica a partir de su identificador único.
 *
 * @param {number|string} id - Identificador numérico o UUID público de la incidencia a consultar.
 * @returns {Promise<{id: string, title: string, description: string, category: string, status: string, priority: string, latitude: number, longitude: number, citizenId: string, citizenName: string, citizenEmail: string, createdAt: string, updatedAt: string}>} Datos detallados de la incidencia.
 * @throws {import('axios').AxiosError} Si la incidencia no existe (HTTP 404) o falla la conexión.
 */
export const getIncidentById = async (id) => {
  const response = await api.get(`/api/v2/incidents/${id}`);
  return response.data;
};

/**
 * Realiza una busqueda multicriterio de incidencias combinando todos los criterios activos
 * mediante conjuncion logica AND. Los parametros internos (status, priority, departmentId,
 * unassignedDepartment) son ignorados por el backend si el usuario es CITIZEN o anonimo.
 *
 * @param {Object} [params={}] - Criterios de busqueda de incidencias.
 * @param {string} [params.text] - Texto libre sobre titulo o descripcion.
 * @param {string} [params.category] - Categoria tematica de la incidencia.
 * @param {string} [params.start] - Fecha inicial del rango (formato ISO).
 * @param {string} [params.end] - Fecha final del rango (formato ISO).
 * @param {string} [params.status] - Estado del ciclo de vida (solo roles internos).
 * @param {string} [params.district] - Distrito municipal.
 * @param {string} [params.priority] - Prioridad tecnica (solo roles internos).
 * @param {number|string} [params.departmentId] - Identificador del departamento (solo roles internos).
 * @param {boolean} [params.unassignedDepartment] - Filtra incidencias sin departamento asignado (solo roles internos).
 * @returns {Promise<Object>} Resultado de la busqueda devuelto por el servidor.
 * @throws {import('axios').AxiosError} Si ocurre un error durante la peticion HTTP.
 */
export const searchIncidents = async (params = {}) => {
  const response = await api.get('/api/v2/incidents/search', { params });
  return response.data;
};

/**
 * Obtiene las incidencias activas en el formato ligero destinado al mapa (RF-1 a RF-5).
 * La respuesta contiene unicamente identificador, coordenadas, estado, prioridad, categoria,
 * fecha de creacion y un titulo corto; no incluye datos personales ni colecciones derivadas.
 *
 * @param {Object} [filters={}] - Criterios opcionales resueltos en servidor con el mismo RBAC que `/search`.
 * @param {string} [filters.text] - Texto libre sobre titulo o descripcion.
 * @param {string} [filters.category] - Categoria tematica de la incidencia.
 * @param {string} [filters.start] - Fecha inicial del rango de creacion (ISO).
 * @param {string} [filters.end] - Fecha final del rango de creacion (ISO).
 * @param {string} [filters.status] - Estado de triaje (solo roles internos).
 * @param {string} [filters.district] - Distrito municipal.
 * @param {string} [filters.priority] - Prioridad tecnica (solo roles internos).
 * @param {string} [filters.departmentId] - Identificador publico del departamento (solo roles internos).
 * @param {boolean} [filters.unassignedDepartment] - Solo incidencias sin departamento activo.
 * @returns {Promise<Array<{id: string, title: string, category: string, latitude: number, longitude: number, status: string, priority: string, createdAt: string}>>} Marcadores ligeros del mapa.
 * @throws {import('axios').AxiosError} Si ocurre un error durante la peticion HTTP.
 */
export const getMapIncidents = async (filters = {}) => {
  const params = Object.fromEntries(
    Object.entries(filters).filter(([, value]) => value !== undefined && value !== null && value !== '')
  );
  const hasFilters = Object.keys(params).length > 0;
  const response = hasFilters
    ? await api.get('/api/v2/incidents/map', { params })
    : await api.get('/api/v2/incidents/map');
  const data = response.data;
  if (Array.isArray(data)) {
    return data;
  }
  const firstPage = Array.isArray(data?.content) ? data.content : [];
  const totalPages = Number(data?.totalPages ?? 1);
  if (filters.page !== undefined || totalPages <= 1) {
    return firstPage;
  }
  const allMarkers = [...firstPage];
  for (let nextPage = 1; nextPage < totalPages; nextPage += 1) {
    const nextRes = await api.get('/api/v2/incidents/map', {
      params: { ...params, page: nextPage, size: data?.size ?? 100 },
    });
    const nextContent = Array.isArray(nextRes?.data?.content) ? nextRes.data.content : [];
    allMarkers.push(...nextContent);
  }
  return allMarkers;
};

/**
 * Obtiene agrupaciones geograficas y marcadores individuales del mapa en una unica peticion acotada.
 * Soporta cancelacion nativa mediante {@link AbortSignal} para descartar consultas obsoletas
 * al desplazar o hacer zoom sobre el mapa (RF-1, RF-9, RF-10).
 *
 * @param {Object} [params={}] - Parametros geograficos, de zoom y de filtrado.
 * @param {number} [params.minLat] - Latitud minima del area visible.
 * @param {number} [params.maxLat] - Latitud maxima del area visible.
 * @param {number} [params.minLng] - Longitud minima del area visible.
 * @param {number} [params.maxLng] - Longitud maxima del area visible.
 * @param {number} [params.zoom] - Nivel de zoom actual del mapa.
 * @param {string} [params.text] - Texto libre sobre titulo o descripcion.
 * @param {string} [params.category] - Categoria tematica de la incidencia.
 * @param {string} [params.start] - Fecha inicial del rango de creacion (ISO 8601 UTC).
 * @param {string} [params.end] - Fecha final del rango de creacion (ISO 8601 UTC).
 * @param {string} [params.status] - Estado de triaje (solo roles internos).
 * @param {string} [params.district] - Distrito municipal.
 * @param {string} [params.priority] - Prioridad tecnica (solo roles internos).
 * @param {string} [params.departmentId] - Identificador publico del departamento (solo roles internos).
 * @param {boolean} [params.unassignedDepartment] - Solo incidencias sin departamento activo.
 * @param {Object} [options={}] - Opciones adicionales de la peticion HTTP.
 * @param {AbortSignal} [options.signal] - Senal de cancelacion de {@link AbortController}.
 * @returns {Promise<{mode: string, totalElements: number, clusters: Array<Object>, incidents: Array<Object>, truncated: boolean}>} Respuesta unificada de agrupaciones y marcadores.
 * @throws {import('axios').AxiosError} Si ocurre un error durante la peticion HTTP o se cancela la consulta.
 */
export const getMapClusters = async (params = {}, options = {}) => {
  const cleanedParams = Object.fromEntries(
    Object.entries(params).filter(([, value]) => value !== undefined && value !== null && value !== '')
  );
  const response = await api.get('/api/v2/incidents/map/clusters', {
    params: cleanedParams,
    signal: options?.signal,
  });
  return response.data;
};

/**
 * Normaliza cualquier forma de respuesta de listado al contrato canonico de paginacion.
 * <p>
 * Acepta tanto un {@code PageResponse} del servidor como una lista plana de consumidores legacy,
 * de modo que los componentes siempre reciben los cinco campos {@code content}, {@code totalElements},
 * {@code totalPages}, {@code page} y {@code size}.
 * </p>
 *
 * @param {Array<Object>|Object|null|undefined} data - Cuerpo de la respuesta del servidor.
 * @param {number} [requestedPage=0] - Pagina solicitada, usada como valor por defecto.
 * @param {number} [requestedSize=10] - Tamano solicitado, usado como valor por defecto.
 * @returns {{content: Array<Object>, totalElements: number, totalPages: number, page: number, size: number}} Pagina normalizada.
 */
export const normalizeIncidentPage = (data, requestedPage = 0, requestedSize = 10) => {
  if (Array.isArray(data)) {
    return {
      content: data,
      totalElements: data.length,
      totalPages: data.length > 0 ? 1 : 0,
      page: requestedPage ?? 0,
      size: requestedSize ?? data.length,
    };
  }

  return {
    content: Array.isArray(data?.content) ? data.content : [],
    totalElements: data?.totalElements ?? 0,
    totalPages: data?.totalPages ?? 0,
    page: data?.page ?? requestedPage ?? 0,
    size: data?.size ?? requestedSize ?? 10,
  };
};

/**
 * Obtiene una pagina de incidencias, eligiendo el endpoint segun haya o no criterios de busqueda.
 * <p>
 * Sin filtros consulta {@code /incidents}; con cualquier filtro consulta {@code /incidents/search}.
 * Se envian {@code page} y {@code size} siempre que se indican y el resultado se normaliza al
 * contrato comun, incluso si el servidor responde con una lista legacy (RF-7 a RF-11, RNF-4).
 * </p>
 *
 * @param {Object} [params={}] - Parametros de paginacion y filtrado.
 * @param {number} [params.page] - Numero de pagina basado en cero.
 * @param {number} [params.size] - Cantidad de elementos por pagina (entre 1 y 100).
 * @param {string} [params.text] - Texto libre sobre titulo o descripcion.
 * @param {string} [params.category] - Categoria tematica de la incidencia.
 * @param {string} [params.start] - Fecha inicial del rango de creacion (ISO).
 * @param {string} [params.end] - Fecha final del rango de creacion (ISO).
 * @param {string} [params.status] - Estado del ciclo de vida (solo roles internos).
 * @param {string} [params.district] - Distrito municipal.
 * @param {string} [params.priority] - Prioridad tecnica (solo roles internos).
 * @param {string} [params.departmentId] - Identificador publico del departamento (solo roles internos).
 * @param {boolean} [params.unassignedDepartment] - Incluir solo incidencias sin departamento activo.
 * @returns {Promise<{content: Array<Object>, totalElements: number, totalPages: number, page: number, size: number}>} Pagina normalizada de incidencias.
 * @throws {import('axios').AxiosError} Si la peticion falla o los parametros son invalidos (HTTP 400).
 */
export const getIncidentsPage = async (params = {}) => {
  const { page, size, ...rest } = params;
  const pagination = {};
  if (page !== undefined && page !== null) {
    pagination.page = page;
  }
  if (size !== undefined && size !== null) {
    pagination.size = size;
  }

  const filters = Object.fromEntries(
    Object.entries(rest).filter(([, value]) => value !== undefined && value !== null && value !== '')
  );
  const endpoint = Object.keys(filters).length > 0
    ? '/api/v2/incidents/search'
    : '/api/v2/incidents';
  const queryParams = { ...pagination, ...filters };

  const response = await api.get(endpoint, { params: queryParams });
  return normalizeIncidentPage(response.data, page, size);
};

/**
 * Recupera el listado paginado de incidencias urbanas reportadas por el ciudadano autenticado.
 * Permite filtrar opcionalmente por estado de ciclo de vida (status) y paginar resultados.
 *
 * @param {Object} [params={}] - Parámetros de consulta para paginación y filtrado.
 * @param {number} [params.page=0] - Número de página basado en índice cero.
 * @param {number} [params.size=10] - Cantidad de registros por página.
 * @param {string} [params.status] - Filtro opcional por estado de la incidencia (o "TODOS").
 * @returns {Promise<{content: Array<Object>, totalElements: number, totalPages: number, page: number, size: number}>} Objeto PageResponse con las incidencias del usuario.
 * @throws {import('axios').AxiosError} Si ocurre un error durante la petición HTTP o falta autenticación.
 */
export const getMyIncidents = async (params = {}) => {
  const response = await api.get('/api/v2/incidents/my-incidents', { params });
  return response.data;
};

/**
 * Resuelve territorialmente la dirección postal, distrito y barrio asociados a un par de coordenadas geográficas
 * consultando los datos abiertos oficiales del Ayuntamiento de Málaga.
 * Aplica degradación controlada retornando valores nulos en caso de error de red, timeout o fallo del servicio externo.
 *
 * @param {number|string} latitude - Coordenada de latitud en grados decimales.
 * @param {number|string} longitude - Coordenada de longitud en grados decimales.
 * @returns {Promise<{address: string|null, district: string|null, neighborhood: string|null}>} Objeto con la dirección, distrito y barrio resueltos o nulos ante fallo.
 */
export const reverseGeocode = async (latitude, longitude) => {
  try {
    const response = await api.get('/api/v2/incidents/geocode/reverse', {
      params: { latitude, longitude },
    });
    return {
      address: response.data?.address ?? null,
      district: response.data?.district ?? null,
      neighborhood: response.data?.neighborhood ?? null,
    };
  } catch (error) {
    logger.error('Error al resolver la geocodificación inversa', {
      operation: 'reverseGeocode',
      latitude,
      longitude,
      error,
    });
    return {
      address: null,
      district: null,
      neighborhood: null,
    };
  }
};

/**
 * Obtiene el contexto externo enriquecido de una incidencia: meteorología de AEMET,
 * paradas de EMT cercanas con sus próximos tiempos de llegada y la resolución
 * territorial (distrito y barrio) calculada bajo demanda.
 *
 * @param {number|string} incidentId - Identificador numérico o UUID público de la incidencia.
 * @returns {Promise<{weather: Object|null, emt: {stops: Array<Object>}, district: string|null, neighborhood: string|null}>} Contexto externo de la incidencia.
 * @throws {import('axios').AxiosError} Si la incidencia no existe (HTTP 404) o falla la petición.
 */
export const getIncidentExternalContext = async (incidentId) => {
  const response = await api.get(`/api/v2/incidents/${incidentId}/external-context`);
  return response.data;
};

/**
 * Registra una nueva incidencia urbana en la plataforma asociada al ciudadano autenticado.
 *
 * @param {{title: string, description: string, category: string, latitude: number, longitude: number}} incidentData - Datos del formulario de creación de incidencia.
 * @returns {Promise<{id: string, title: string, description: string, category: string, status: string, priority: string, latitude: number, longitude: number, citizenId: string, citizenName: string, citizenEmail: string, createdAt: string, updatedAt: string}>} Incidencia creada devuelta por el servidor con estado REPORTED y prioridad MEDIUM (HTTP 201).
 * @throws {import('axios').AxiosError} Si la validación falla (HTTP 400) o el usuario no está autenticado (HTTP 401).
 */
export const createIncident = async (incidentData) => {
  const response = await api.post('/api/v2/incidents', incidentData);
  return response.data;
};

/**
 * Actualiza el estado operativo de una incidencia y registra la transición atómica en la tabla de auditoría.
 * Operación restringida a usuarios con roles operativos (OPERATOR o ADMIN).
 *
 * @param {number|string} id - Identificador numérico o UUID público de la incidencia cuyo estado se modificará.
 * @param {{status: string, reason?: string}} statusData - Objeto con el nuevo estado y el motivo justificado de la transición.
 * @returns {Promise<Object>} Incidencia actualizada con el nuevo estado (HTTP 200).
 * @throws {import('axios').AxiosError} Si el usuario no tiene permisos (HTTP 403), la incidencia no existe (HTTP 404) o los datos son inválidos (HTTP 400).
 */
export const updateIncidentStatus = async (id, statusData) => {
  const response = await api.patch(`/api/v2/incidents/${id}/status`, statusData);
  return response.data;
};

/**
 * Alias de updateIncidentStatus para compatibilidad de nomenclatura en componentes.
 *
 * @param {number|string} id - Identificador de la incidencia.
 * @param {{status: string, reason?: string}} statusData - Datos de la actualización.
 * @returns {Promise<Object>} Promesa con la respuesta del servidor.
 */
export const updateStatus = updateIncidentStatus;

/**
 * Recupera el registro cronológico inmutable de cambios de estado de una incidencia para el timeline de auditoría.
 * Operación restringida a usuarios con rol administrativo (ADMIN).
 *
 * @param {number|string} id - Identificador numérico o UUID público de la incidencia a auditar.
 * @returns {Promise<Array<Object>>} Historial de cambios de estado ordenado cronológicamente (HTTP 200).
 * @throws {import('axios').AxiosError} Si el usuario carece de rol ADMIN (HTTP 403) o la incidencia no existe (HTTP 404).
 */
export const getIncidentHistory = async (id) => {
  const response = await api.get(`/api/v2/incidents/${id}/history`);
  return response.data;
};

/**
 * Sube y asocia un archivo multimedia (imagen JPEG o PNG) a una incidencia existente.
 *
 * @param {number|string} incidentId - Identificador único de la incidencia.
 * @param {File} file - Archivo de imagen seleccionado para adjuntar.
 * @returns {Promise<Object>} Datos del adjunto creado.
 * @throws {import('axios').AxiosError} Si ocurre un error de validación o red.
 */
export const uploadIncidentAttachment = async (incidentId, file, reportId = null) => {
  const formData = new FormData();
  formData.append('file', file);
  if (reportId) {
    formData.append('reportId', reportId);
  }
  const response = await api.post(`/api/v2/incidents/${incidentId}/attachments`, formData, {
    headers: {
      'Content-Type': 'multipart/form-data',
    },
  });
  return response.data;
};

/**
 * Recupera el listado paginado de reportes ciudadanos vinculados a una incidencia normalizada.
 * Operacion restringida a usuarios con roles operativos (OPERATOR o ADMIN).
 *
 * @param {number|string} incidentId - Identificador publico de la incidencia.
 * @param {Object} [params={}] - Parametros de paginacion.
 * @param {number} [params.page=0] - Numero de pagina base 0.
 * @param {number} [params.size=10] - Tamano de pagina.
 * @returns {Promise<{content: Array<Object>, totalElements: number, totalPages: number, page: number, size: number}>} Pagina de reportes vinculados.
 * @throws {import('axios').AxiosError} Si el usuario carece de permisos o la incidencia no existe.
 */
export const getIncidentReports = async (incidentId, params = {}) => {
  const response = await api.get(`/api/v2/incidents/${incidentId}/reports`, { params });
  return response.data;
};

/**
 * Confirma la unificacion de un reporte ciudadano con su incidencia normalizada.
 *
 * @param {number|string} incidentId - Identificador publico de la incidencia.
 * @param {number|string} reportId - Identificador publico del reporte.
 * @returns {Promise<Object>} Reporte actualizado.
 * @throws {import('axios').AxiosError} Si el usuario carece de permisos o no existe el reporte.
 */
export const confirmIncidentReport = async (incidentId, reportId) => {
  const response = await api.post(`/api/v2/incidents/${incidentId}/reports/${reportId}/confirm`);
  return response.data;
};

/**
 * Desvincula un reporte de su incidencia, creando una nueva incidencia o moviendolo a otra activa.
 *
 * @param {number|string} incidentId - Identificador publico de la incidencia actual.
 * @param {number|string} reportId - Identificador publico del reporte.
 * @param {string} [targetIncidentId] - Identificador publico de la incidencia destino (opcional).
 * @returns {Promise<Object>} Reporte desvinculado.
 * @throws {import('axios').AxiosError} Si el usuario carece de permisos o la operacion no es valida.
 */
export const unlinkIncidentReport = async (incidentId, reportId, targetIncidentId = null) => {
  const response = await api.post(
    `/api/v2/incidents/${incidentId}/reports/${reportId}/unlink`,
    targetIncidentId ? { targetIncidentId } : {}
  );
  return response.data;
};

/**
 * Recupera la lista de archivos multimedia adjuntos a una incidencia.
 *
 * @param {number|string} incidentId - Identificador único de la incidencia.
 * @returns {Promise<Array<Object>>} Lista de archivos adjuntos.
 * @throws {import('axios').AxiosError} Si falla la consulta o la incidencia no existe.
 */
export const getIncidentAttachments = async (incidentId) => {
  const response = await api.get(`/api/v2/incidents/${incidentId}/attachments`);
  return response.data;
};

/**
 * Elimina un archivo adjunto de una incidencia (en almacenamiento externo y base de datos).
 *
 * @param {number|string} incidentId - Identificador único de la incidencia.
 * @param {number|string} attachmentId - Identificador único del adjunto.
 * @returns {Promise<void>}
 * @throws {import('axios').AxiosError} Si ocurre un error o el usuario no tiene permisos.
 */
export const deleteIncidentAttachment = async (incidentId, attachmentId) => {
  await api.delete(`/api/v2/incidents/${incidentId}/attachments/${attachmentId}`);
};

/**
 * Consulta el listado de comentarios públicos asociados a una incidencia para el seguimiento ciudadano transparente.
 * En el backend, si el usuario autenticado es ciudadano, la API filtra automáticamente solo los comentarios no internos.
 *
 * @param {number|string} incidentId - Identificador único de la incidencia.
 * @returns {Promise<Array<Object>>} Lista de comentarios públicos de la incidencia.
 * @throws {import('axios').AxiosError} Si ocurre un error durante la petición o falta autorización.
 */
export const getIncidentPublicComments = async (incidentId) => {
  const response = await api.get(`/api/v2/incidents/${incidentId}/comments`);
  const data = response.data;
  if (Array.isArray(data)) {
    return data;
  }
  const firstPage = Array.isArray(data?.content) ? data.content : [];
  const totalPages = Number(data?.totalPages ?? 1);
  if (totalPages <= 1) {
    return firstPage;
  }
  const allComments = [...firstPage];
  for (let nextPage = 1; nextPage < totalPages; nextPage += 1) {
    const nextRes = await api.get(`/api/v2/incidents/${incidentId}/comments`, {
      params: { page: nextPage, size: data?.size ?? 20 },
    });
    const nextContent = Array.isArray(nextRes?.data?.content) ? nextRes.data.content : [];
    allComments.push(...nextContent);
  }
  return allComments;
};

/**
 * Confirma formalmente la vinculación de un activo urbano a una incidencia.
 * Operación restringida a usuarios con roles operativos (OPERATOR o ADMIN).
 *
 * @param {number|string} incidentId - Identificador numérico de la incidencia.
 * @param {number|string} assetId - Identificador numérico del activo urbano asociado.
 * @returns {Promise<Object>} Promesa con los datos del activo asociado y estado de confirmación actualizado (HTTP 200).
 * @throws {import('axios').AxiosError} Si el usuario carece de permisos (HTTP 403), no existe la incidencia o el activo (HTTP 404).
 */
export const confirmIncidentAsset = async (incidentId, assetId) => {
  const response = await api.post(`/api/v2/incidents/${incidentId}/assets/${assetId}/confirm`);
  return response.data;
};

/**
 * Desvincula o elimina la asociación de un activo urbano de una incidencia.
 * Operación restringida a usuarios con roles operativos (OPERATOR o ADMIN).
 *
 * @param {number|string} incidentId - Identificador numérico de la incidencia.
 * @param {number|string} assetId - Identificador numérico del activo urbano a desvincular.
 * @returns {Promise<void>} Promesa vacía tras la desvinculación satisfactoria (HTTP 200).
 * @throws {import('axios').AxiosError} Si el usuario carece de permisos (HTTP 403), no existe la asociación (HTTP 404).
 */
export const removeIncidentAsset = async (incidentId, assetId) => {
  const response = await api.delete(`/api/v2/incidents/${incidentId}/assets/${assetId}`);
  return response.data;
};

const incidentService = {
  getAllIncidents,
  getIncidentById,
  getMapIncidents,
  getMapClusters,
  searchIncidents,
  getIncidentsPage,
  normalizeIncidentPage,
  getMyIncidents,
  reverseGeocode,
  getIncidentExternalContext,
  createIncident,
  updateIncidentStatus,
  updateStatus,
  getIncidentHistory,
  uploadIncidentAttachment,
  getIncidentAttachments,
  deleteIncidentAttachment,
  getIncidentReports,
  confirmIncidentReport,
  unlinkIncidentReport,
  getIncidentPublicComments,
  confirmIncidentAsset,
  removeIncidentAsset,
};

export default incidentService;
