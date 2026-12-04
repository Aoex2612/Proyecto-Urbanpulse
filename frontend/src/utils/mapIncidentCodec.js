/**
 * @fileoverview Decodificador de los valores compactos devueltos por `GET /api/v2/incidents/map`.
 * Complementa el codec del backend descrito en ADR-13: restaura el UUID canónico, los nombres
 * de estado, prioridad y categoría y mantiene los valores ya completos (por ejemplo, los que
 * provienen de `/incidents/search`) sin modificarlos para no romper los filtros de la vista.
 */

/**
 * Longitud de un UUID de 16 bytes codificado en Base64url sin relleno.
 */
const COMPACT_ID_LENGTH = 22;

/**
 * Patrón que identifica un identificador compacto de 22 caracteres Base64url.
 */
const COMPACT_ID_PATTERN = /^[A-Za-z0-9_-]{22}$/;

/**
 * Patrón que identifica una fecha compacta de día en UTC (`yyyy-MM-dd`).
 */
const COMPACT_DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

/**
 * Códigos de categoría del mapa a los nombres completos usados por el backend.
 * Las categorías fuera del diccionario se devuelven tal cual.
 *
 * @type {Record<string, string>}
 */
const CATEGORY_NAMES = Object.freeze({
  AL: 'Alumbrado',
  PV: 'Pavimento y Aceras',
  LB: 'Limpieza y Basuras',
  MU: 'Mobiliario Urbano',
  PJ: 'Parques y Jardines',
  TS: 'Trafico y Senalizacion',
  SA: 'Saneamiento y Alcantarillado',
  PI: 'Pintadas y Vandalismo',
});

/**
 * Códigos de estado del mapa a los nombres del enum consumidos por los filtros.
 *
 * @type {Record<string, string>}
 */
const STATUS_NAMES = Object.freeze({
  R: 'REPORTED',
  V: 'VALIDATED',
  J: 'REJECTED',
  A: 'ASSIGNED',
  I: 'IN_PROGRESS',
  S: 'RESOLVED',
  O: 'REOPENED',
  C: 'CLOSED',
});

/**
 * Códigos de prioridad del mapa a los nombres del enum consumidos por los filtros.
 *
 * @type {Record<string, string>}
 */
const PRIORITY_NAMES = Object.freeze({
  L: 'LOW',
  M: 'MEDIUM',
  H: 'HIGH',
  C: 'CRITICAL',
});

/**
 * Decodifica un identificador UUID compacto en Base64url sin relleno a su forma canónica.
 * Si la entrada no tiene 22 caracteres Base64url, no contiene exactamente 16 bytes o no es una
 * codificación canónica, se devuelve sin cambios: así se conservan los UUID canónicos de otros endpoints.
 *
 * @param {*} value - Identificador devuelto por la API.
 * @returns {*} UUID canónico cuando la entrada es compacta; el valor original en caso contrario.
 */
export const decodeId = (value) => {
  if (typeof value !== 'string' || value.length !== COMPACT_ID_LENGTH || !COMPACT_ID_PATTERN.test(value)) {
    return value;
  }

  try {
    const base64 = `${value.replace(/-/g, '+').replace(/_/g, '/')}==`;
    const binary = atob(base64);
    if (binary.length !== 16) {
      return value;
    }
    const canonical = btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
    if (canonical !== value) {
      return value;
    }
    const hex = Array.from(binary, (byte) => byte.charCodeAt(0).toString(16).padStart(2, '0')).join('');
    return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
  } catch {
    return value;
  }
};

/**
 * Decodifica el código de estado de una letra al nombre del enum.
 *
 * @param {*} value - Código o nombre completo devuelto por la API.
 * @returns {*} Nombre del estado, o el valor original si no es un código conocido.
 */
export const decodeStatus = (value) => (
  typeof value === 'string' && Object.prototype.hasOwnProperty.call(STATUS_NAMES, value)
    ? STATUS_NAMES[value]
    : value
);

/**
 * Decodifica el código de prioridad de una letra al nombre del enum.
 *
 * @param {*} value - Código o nombre completo devuelto por la API.
 * @returns {*} Nombre de la prioridad, o el valor original si no es un código conocido.
 */
export const decodePriority = (value) => (
  typeof value === 'string' && Object.prototype.hasOwnProperty.call(PRIORITY_NAMES, value)
    ? PRIORITY_NAMES[value]
    : value
);

/**
 * Decodifica el código de categoría de dos letras a su nombre completo.
 *
 * @param {*} value - Código o nombre completo devuelto por la API.
 * @returns {*} Nombre de la categoría, o el valor original si no es un código conocido.
 */
export const decodeCategory = (value) => (
  typeof value === 'string' && Object.prototype.hasOwnProperty.call(CATEGORY_NAMES, value)
    ? CATEGORY_NAMES[value]
    : value
);

/**
 * Normaliza la fecha compacta del mapa manteniendo la marca temporal de otros endpoints.
 *
 * @param {*} value - Día `yyyy-MM-dd` o marca temporal ISO devuelta por la API.
 * @returns {*} Valor original, ampliado a ISO UTC solo cuando es una fecha compacta.
 */
export const decodeCreatedAt = (value) => (
  typeof value === 'string' && COMPACT_DATE_PATTERN.test(value)
    ? `${value}T00:00:00.000Z`
    : value
);

/**
 * Aplica todos los decodificadores del mapa a un marcador compacto.
 *
 * @param {Object} incident - Marcador devuelto por `getMapIncidents()` o por la búsqueda.
 * @returns {Object} Marcador con los valores de negocio restaurados y sin datos personales.
 */
export const decodeMapIncident = (incident) => ({
  id: decodeId(incident?.id),
  title: incident?.title ?? '',
  category: decodeCategory(incident?.category) ?? '',
  latitude: incident?.latitude,
  longitude: incident?.longitude,
  status: decodeStatus(incident?.status) ?? '',
  priority: decodePriority(incident?.priority) ?? '',
  createdAt: decodeCreatedAt(incident?.createdAt),
});
