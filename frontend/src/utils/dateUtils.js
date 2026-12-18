/**
 * @fileoverview Funciones utilitarias para el formateo y manipulacion de fechas en la interfaz de UrbanPulse.
 */

/**
 * Constantes de configuracion para los filtros temporales de incidencias.
 */
export const DATE_FILTER_PRESETS = Object.freeze({
  ALL: 'all',
  TODAY: 'today',
  WEEK: 'week',
  MONTH: 'month',
  CUSTOM: 'custom',
});

/**
 * Formatea una marca temporal ISO 8601 o fecha a un formato localizado en espanol legible para el usuario.
 * Permite opcionalmente incluir o excluir la hora (por defecto incluye fecha y hora).
 *
 * @param {string|Date} dateValue - Marca temporal ISO o instancia Date a formatear.
 * @param {boolean} [includeTime=true] - Indica si se incluye la hora en el formateo localizado.
 * @returns {string} Fecha formateada (ej. "25/10/2026, 15:30" o "25/10/2026") o texto alternativo si es invalida.
 */
export const formatDate = (dateValue, includeTime = true) => {
  if (!dateValue) {
    return 'Fecha no disponible';
  }
  try {
    const date = new Date(dateValue);
    if (Number.isNaN(date.getTime())) {
      return String(dateValue);
    }
    const options = {
      day: '2-digit',
      month: '2-digit',
      year: 'numeric',
    };
    if (includeTime) {
      options.hour = '2-digit';
      options.minute = '2-digit';
    }
    return new Intl.DateTimeFormat('es-ES', options).format(date);
  } catch {
    return String(dateValue);
  }
};

/**
 * Formatea una marca temporal ISO 8601 o fecha a un formato localizado en espanol legible para el usuario.
 *
 * @param {string|Date} dateValue - Marca temporal ISO o instancia Date a formatear.
 * @returns {string} Fecha y hora formateadas (ej. "25/10/2026, 15:30") o texto alternativo si es invalida.
 */
export const formatDateTime = (dateValue) => {
  return formatDate(dateValue, true);
};

/**
 * Evalua si una fecha se encuentra dentro de un rango temporal delimitado por fechas de inicio y fin.
 *
 * @param {string|Date} targetDate - Fecha objetivo a evaluar.
 * @param {string|Date|null} [startDate=null] - Fecha inicial inclusiva (a partir de las 00:00:00.000).
 * @param {string|Date|null} [endDate=null] - Fecha final inclusiva (hasta las 23:59:59.999).
 * @returns {boolean} True si la fecha se encuentra dentro de los limites establecidos.
 */
export const isWithinDateRange = (targetDate, startDate = null, endDate = null) => {
  if (!targetDate) return false;

  const target = new Date(targetDate);
  if (Number.isNaN(target.getTime())) return false;

  if (startDate) {
    let start;
    if (typeof startDate === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(startDate)) {
      start = new Date(`${startDate}T00:00:00.000Z`);
    } else {
      start = new Date(startDate);
      if (!Number.isNaN(start.getTime())) {
        start.setHours(0, 0, 0, 0);
      }
    }
    if (!Number.isNaN(start.getTime()) && target.getTime() < start.getTime()) {
      return false;
    }
  }

  if (endDate) {
    let end;
    if (typeof endDate === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(endDate)) {
      end = new Date(`${endDate}T23:59:59.999Z`);
    } else {
      end = new Date(endDate);
      if (!Number.isNaN(end.getTime())) {
        end.setHours(23, 59, 59, 999);
      }
    }
    if (!Number.isNaN(end.getTime()) && target.getTime() > end.getTime()) {
      return false;
    }
  }

  return true;
};

/**
 * Filtra una coleccion de incidencias segun el criterio temporal configurado.
 *
 * @param {Array<Object>} incidents - Lista de incidencias a filtrar.
 * @param {Object} filterConfig - Parametros del filtro.
 * @param {string} [filterConfig.preset='week'] - Clave del preset ('all', 'today', 'week', 'month', 'custom').
 * @param {string} [filterConfig.startDate=''] - Cadena de fecha 'YYYY-MM-DD' inicial (para preset 'custom').
 * @param {string} [filterConfig.endDate=''] - Cadena de fecha 'YYYY-MM-DD' final (para preset 'custom').
 * @param {Date} [referenceDate=new Date()] - Fecha base de referencia para el calculo relativo de dias.
 * @returns {Array<Object>} Lista filtrada de incidencias que cumplen con la condicion temporal.
 */
export const filterIncidentsByDate = (
  incidents = [],
  filterConfig = {},
  referenceDate = new Date()
) => {
  if (!Array.isArray(incidents)) return [];

  const { preset = DATE_FILTER_PRESETS.WEEK, startDate = '', endDate = '' } = filterConfig;

  if (preset === DATE_FILTER_PRESETS.ALL) {
    return incidents;
  }

  const now = referenceDate instanceof Date ? referenceDate : new Date(referenceDate);

  if (preset === DATE_FILTER_PRESETS.TODAY) {
    const startOfToday = new Date(now);
    startOfToday.setHours(0, 0, 0, 0);

    return incidents.filter((incident) => {
      if (!incident?.createdAt) return false;
      const created = new Date(incident.createdAt);
      return !Number.isNaN(created.getTime()) && created.getTime() >= startOfToday.getTime();
    });
  }

  if (preset === DATE_FILTER_PRESETS.WEEK) {
    const sevenDaysAgo = new Date(now.getTime() - 7 * 24 * 60 * 60 * 1000);

    return incidents.filter((incident) => {
      if (!incident?.createdAt) return false;
      const created = new Date(incident.createdAt);
      return !Number.isNaN(created.getTime()) && created.getTime() >= sevenDaysAgo.getTime();
    });
  }

  if (preset === DATE_FILTER_PRESETS.MONTH) {
    const thirtyDaysAgo = new Date(now.getTime() - 30 * 24 * 60 * 60 * 1000);

    return incidents.filter((incident) => {
      if (!incident?.createdAt) return false;
      const created = new Date(incident.createdAt);
      return !Number.isNaN(created.getTime()) && created.getTime() >= thirtyDaysAgo.getTime();
    });
  }

  if (preset === DATE_FILTER_PRESETS.CUSTOM) {
    if (!startDate && !endDate) {
      return incidents;
    }
    return incidents.filter((incident) => {
      return isWithinDateRange(incident?.createdAt, startDate, endDate);
    });
  }

  return incidents;
};

/**
 * Normaliza un límite temporal de entrada a formato ISO 8601 UTC.
 * Si recibe una fecha en formato 'YYYY-MM-DD', aplica inicio o fin de día en UTC.
 *
 * @param {string|Date|null|undefined} value - Valor de fecha o marca temporal a normalizar.
 * @param {'start'|'end'} boundType - Indica si corresponde al inicio o al fin del intervalo.
 * @returns {string|null} Marca temporal ISO 8601 UTC o null si no es válida o está vacía.
 */
const normalizeDateBoundToIsoUtc = (value, boundType) => {
  if (!value) return null;

  if (typeof value === 'string') {
    const trimmed = value.trim();
    if (!trimmed) return null;

    if (/^\d{4}-\d{2}-\d{2}$/.test(trimmed)) {
      const suffix = boundType === 'end' ? 'T23:59:59.999Z' : 'T00:00:00.000Z';
      const parsed = new Date(`${trimmed}${suffix}`);
      return Number.isNaN(parsed.getTime()) ? null : parsed.toISOString();
    }

    const parsed = new Date(trimmed);
    return Number.isNaN(parsed.getTime()) ? null : parsed.toISOString();
  }

  if (value instanceof Date) {
    return Number.isNaN(value.getTime()) ? null : value.toISOString();
  }

  return null;
};

/**
 * Resuelve un filtro temporal rápido (`all`, `today`, `week`, `month`, `custom`)
 * en límites `{ start, end }` expresados en formato ISO 8601 UTC consistente.
 *
 * @param {Object} [dateFilter={}] - Configuración del filtro temporal.
 * @param {string} [dateFilter.preset='week'] - Clave del preset ('all', 'today', 'week', 'month', 'custom').
 * @param {string} [dateFilter.startDate=''] - Fecha inicial ('YYYY-MM-DD' o ISO) para preset 'custom'.
 * @param {string} [dateFilter.endDate=''] - Fecha final ('YYYY-MM-DD' o ISO) para preset 'custom'.
 * @param {Date|string|number} [referenceDate=new Date()] - Fecha de referencia para cálculos relativos.
 * @returns {{ start: string|null, end: string|null }} Límites temporales en ISO 8601 UTC.
 */
export const resolveDateFilterBounds = (dateFilter = {}, referenceDate = new Date()) => {
  const { preset = DATE_FILTER_PRESETS.WEEK, startDate = '', endDate = '' } = dateFilter || {};

  if (preset === DATE_FILTER_PRESETS.ALL) {
    return { start: null, end: null };
  }

  const parsedRef = referenceDate instanceof Date ? referenceDate : new Date(referenceDate);
  const now = Number.isNaN(parsedRef.getTime()) ? new Date() : parsedRef;

  if (preset === DATE_FILTER_PRESETS.TODAY) {
    const utcStartOfDay = new Date(
      Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate(), 0, 0, 0, 0)
    );
    return { start: utcStartOfDay.toISOString(), end: null };
  }

  if (preset === DATE_FILTER_PRESETS.WEEK) {
    const sevenDaysAgo = new Date(now.getTime() - 7 * 24 * 60 * 60 * 1000);
    return { start: sevenDaysAgo.toISOString(), end: null };
  }

  if (preset === DATE_FILTER_PRESETS.MONTH) {
    const thirtyDaysAgo = new Date(now.getTime() - 30 * 24 * 60 * 60 * 1000);
    return { start: thirtyDaysAgo.toISOString(), end: null };
  }

  if (preset === DATE_FILTER_PRESETS.CUSTOM) {
    return {
      start: normalizeDateBoundToIsoUtc(startDate, 'start'),
      end: normalizeDateBoundToIsoUtc(endDate, 'end'),
    };
  }

  return { start: null, end: null };
};

/**
 * Calcula la intersección de dos rangos temporales (`[max(start), min(end)]`)
 * y detecta si el rango resultante está invertido (`start > end`).
 *
 * @param {Object} [quickRange={}] - Rango procedente del filtro rápido.
 * @param {string|Date|null} [quickRange.start=null] - Límite inicial del rango rápido.
 * @param {string|Date|null} [quickRange.end=null] - Límite final del rango rápido.
 * @param {Object} [advancedRange={}] - Rango procedente de los filtros avanzados.
 * @param {string|Date|null} [advancedRange.start=null] - Límite inicial del rango avanzado.
 * @param {string|Date|null} [advancedRange.end=null] - Límite final del rango avanzado.
 * @returns {{ start: string|null, end: string|null, isInvalidRange: boolean }} Intersección normalizada en ISO UTC y bandera de validez.
 */
export const combineDateRanges = (quickRange = {}, advancedRange = {}) => {
  const qStart = normalizeDateBoundToIsoUtc(quickRange?.start, 'start');
  const aStart = normalizeDateBoundToIsoUtc(advancedRange?.start, 'start');
  const qEnd = normalizeDateBoundToIsoUtc(quickRange?.end, 'end');
  const aEnd = normalizeDateBoundToIsoUtc(advancedRange?.end, 'end');

  const start =
    qStart && aStart
      ? new Date(qStart).getTime() >= new Date(aStart).getTime()
        ? qStart
        : aStart
      : qStart || aStart;

  const end =
    qEnd && aEnd
      ? new Date(qEnd).getTime() <= new Date(aEnd).getTime()
        ? qEnd
        : aEnd
      : qEnd || aEnd;

  const isInvalidRange = Boolean(
    start && end && new Date(start).getTime() > new Date(end).getTime()
  );

  return { start, end, isInvalidRange };
};
