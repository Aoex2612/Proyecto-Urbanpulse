/**
 * Cliente API para el microservicio independiente de auditoría (audit-service).
 * Consume la URL resuelta en runtime o `VITE_AUDIT_API_URL` enviando el token JWT
 * en cada petición.
 */

import { getAuditApiUrl } from '../config/runtimeConfig';

const AUDIT_API_BASE_URL = getAuditApiUrl();

/**
 * Construye las cabeceras HTTP incluyendo el token JWT almacenado en sesión.
 *
 * @returns {Record<string, string>} Cabeceras para peticiones autenticadas.
 */
function buildHeaders() {
  const token = localStorage.getItem('token');
  const headers = {
    'Content-Type': 'application/json',
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }
  return headers;
}

/**
 * Obtiene una página de eventos de auditoría filtrables.
 *
 * @param {object} [params={}] Parámetros de filtro y paginación.
 * @param {string} [params.incidentPublicId] UUID de la incidencia.
 * @param {string} [params.actor] Correo o ID del actor.
 * @param {string} [params.eventType] Tipo de evento.
 * @param {string} [params.from] Fecha inicial ISO-8601.
 * @param {string} [params.to] Fecha final ISO-8601.
 * @param {number} [params.page=0] Página solicitada (base 0).
 * @param {number} [params.size=20] Tamaño de página.
 * @returns {Promise<{content: Array, totalElements: number, totalPages: number, number: number, size: number}>}
 */
export async function fetchAuditEvents(params = {}) {
  const query = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && String(value).trim() !== '') {
      query.append(key, String(value).trim());
    }
  });

  const url = `${AUDIT_API_BASE_URL}/api/v2/audit/events${query.toString() ? `?${query}` : ''}`;
  const response = await fetch(url, {
    method: 'GET',
    headers: buildHeaders(),
  });

  if (!response.ok) {
    throw new Error(`Error al cargar eventos de auditoría (${response.status})`);
  }
  return response.json();
}

/**
 * Obtiene la línea temporal cronológica de una incidencia concreta.
 *
 * @param {string} publicId UUID público de la incidencia.
 * @returns {Promise<Array>} Lista ordenada de eventos de auditoría.
 */
export async function fetchIncidentTimeline(publicId) {
  const response = await fetch(
    `${AUDIT_API_BASE_URL}/api/v2/audit/incidents/${encodeURIComponent(publicId)}/timeline`,
    {
      method: 'GET',
      headers: buildHeaders(),
    }
  );

  if (!response.ok) {
    throw new Error(`Error al cargar el timeline de la incidencia (${response.status})`);
  }
  return response.json();
}

/**
 * Obtiene el resumen total de eventos y su desglose por tipo.
 *
 * @returns {Promise<{total: number, byEventType: Record<string, number>}>}
 */
export async function fetchAuditSummary() {
  const response = await fetch(`${AUDIT_API_BASE_URL}/api/v2/audit/summary`, {
    method: 'GET',
    headers: buildHeaders(),
  });

  if (!response.ok) {
    throw new Error(`Error al cargar el resumen de auditoría (${response.status})`);
  }
  return response.json();
}
