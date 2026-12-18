/**
 * @fileoverview Constantes y funciones de utilidad para los componentes cartográficos de UrbanPulse.
 * Define las categorías predefinidas de incidencias, valores por defecto de Leaflet
 * y formateadores de estado e iconos de marcadores.
 */

import { defaultIcon, createColoredMarkerIcon } from '../../utils/leafletIcons';

/**
 * Coordenadas de referencia geoespacial por defecto centradas en el núcleo urbano de Málaga.
 *
 * @type {[number, number]}
 */
export const DEFAULT_MAP_CENTER = [36.7213, -4.4214];

/**
 * Nivel de aumento (zoom) urbano por defecto para la visualización del callejero.
 *
 * @type {number}
 */
export const DEFAULT_MAP_ZOOM = 13;

/**
 * Nivel máximo de aumento (zoom) permitido en el mapa cartográfico.
 *
 * @type {number}
 */
export const MAP_MAX_ZOOM = 19;

/**
 * Color hexadecimal del marcador temporal utilizado al seleccionar la ubicación de una nueva incidencia.
 *
 * @type {string}
 */
export const SELECTED_LOCATION_MARKER_COLOR = '#aa3bff';

/**
 * Catálogo predefinido y cerrado de categorías de incidencias urbanas.
 *
 * @type {string[]}
 */
export const INCIDENT_CATEGORIES = [
  'Alumbrado',
  'Vías Públicas',
  'Limpieza',
  'Parques y Jardines',
  'Mobiliario Urbano',
];

/**
 * Catálogo exhaustivo de estados del ciclo de vida de incidencias urbanas en UrbanPulse.
 *
 * @type {string[]}
 */
export const INCIDENT_STATUSES = [
  'REPORTED',
  'VALIDATED',
  'ASSIGNED',
  'IN_PROGRESS',
  'RESOLVED',
  'REOPENED',
  'CLOSED',
  'REJECTED',
];

/**
 * Transiciones válidas y permitidas según la máquina de estados del ciclo de vida de incidencias:
 * REPORTED -> VALIDATED, REJECTED
 * VALIDATED -> ASSIGNED
 * ASSIGNED -> IN_PROGRESS
 * IN_PROGRESS -> RESOLVED
 * RESOLVED -> CLOSED, REOPENED
 * REOPENED -> ASSIGNED
 * REJECTED, CLOSED -> terminales (sin transiciones permitidas)
 *
 * @type {Record<string, string[]>}
 */
export const ALLOWED_TRANSITIONS = {
  REPORTED: ['VALIDATED', 'REJECTED'],
  VALIDATED: ['ASSIGNED'],
  ASSIGNED: ['IN_PROGRESS'],
  IN_PROGRESS: ['RESOLVED'],
  RESOLVED: ['CLOSED', 'REOPENED'],
  REOPENED: ['ASSIGNED'],
  REJECTED: [],
  CLOSED: [],
};

/**
 * Obtiene los estados permitidos a los que puede transicionar una incidencia desde su estado actual.
 *
 * @param {string} currentStatus - Estado actual de la incidencia.
 * @returns {string[]} Lista de códigos de estado destino válidos.
 */
export const getNextAllowedStatuses = (currentStatus) => {
  return ALLOWED_TRANSITIONS[currentStatus] || [];
};

/**
 * Mapea el identificador técnico de estado de una incidencia a su etiqueta legible en español.
 *
 * @param {string} status - Código de estado técnico de la incidencia (REPORTED, IN_PROGRESS, etc.).
 * @returns {string} Etiqueta descriptiva para mostrar al usuario en la interfaz.
 */
export const getStatusLabel = (status) => {
  switch (status) {
    case 'REPORTED':
      return 'Reportada';
    case 'VALIDATED':
      return 'Validada';
    case 'ASSIGNED':
      return 'Asignada';
    case 'IN_PROGRESS':
      return 'En progreso';
    case 'RESOLVED':
      return 'Resuelta';
    case 'REOPENED':
      return 'Reabierta';
    case 'CLOSED':
      return 'Cerrada';
    case 'REJECTED':
      return 'Rechazada';
    default:
      return status || 'Desconocido';
  }
};

/**
 * Mapea el nivel de prioridad técnica de una incidencia a su etiqueta legible en español.
 *
 * @param {string} priority - Nivel de prioridad técnico (LOW, MEDIUM, HIGH, CRITICAL).
 * @returns {string} Etiqueta descriptiva en español para mostrar en la interfaz.
 */
export const getPriorityLabel = (priority) => {
  switch (priority) {
    case 'LOW':
      return 'Baja';
    case 'MEDIUM':
      return 'Media';
    case 'HIGH':
      return 'Alta';
    case 'CRITICAL':
      return 'Crítica';
    default:
      return priority || 'Media';
  }
};

/**
 * Obtiene el icono de marcador Leaflet apropiado en función del estado operativo de la incidencia.
 *
 * @param {string} status - Estado operativo de la incidencia.
 * @returns {import('leaflet').Icon|import('leaflet').DivIcon} Icono de marcador Leaflet configurado.
 */
export const getIncidentMarkerIcon = (status) => {
  switch (status) {
    case 'REPORTED':
      return createColoredMarkerIcon('#f59e0b'); // Ámbar / Pendiente de revisión
    case 'IN_PROGRESS':
      return createColoredMarkerIcon('#3b82f6'); // Azul / En proceso de resolución
    case 'RESOLVED':
      return createColoredMarkerIcon('#10b981'); // Verde / Resuelta
    case 'CLOSED':
      return createColoredMarkerIcon('#6b7280'); // Gris / Concluida
    case 'REJECTED':
      return createColoredMarkerIcon('#ef4444'); // Rojo / Descartada
    default:
      return defaultIcon;
  }
};

/**
 * Lista de roles de usuario autorizados para inspeccionar la sección de auditoría e historial.
 * Configuración modular que permite extender la visibilidad a otros roles (como OPERATOR)
 * sin requerir refactorizaciones en la lógica de presentación.
 *
 * @type {string[]}
 */
export const CAN_VIEW_AUDIT_ROLES = ['ADMIN'];

/**
 * Evalúa si el rol proporcionado cuenta con permisos para consultar y visualizar el historial de auditoría.
 *
 * @param {string|null|undefined} role - Rol del usuario a verificar.
 * @returns {boolean} Verdadero si el rol está autorizado en CAN_VIEW_AUDIT_ROLES.
 */
export const canViewAuditHistory = (role) => {
  if (!role || typeof role !== 'string') {
    return false;
  }
  return CAN_VIEW_AUDIT_ROLES.includes(role.trim().toUpperCase());
};
