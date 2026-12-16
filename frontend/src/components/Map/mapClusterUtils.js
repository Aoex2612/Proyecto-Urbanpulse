/**
 * @fileoverview Utilidades puras para validación, representación y caché de agrupaciones
 * y marcadores individuales en el mapa de incidencias de UrbanPulse.
 */

import L from 'leaflet';

/**
 * Límite máximo de entradas almacenadas en la caché FIFO de iconos de cluster.
 *
 * @type {number}
 */
export const CLUSTER_ICON_CACHE_LIMIT = 200;

/**
 * Desplazamiento radial en grados (~4 metros) para separar marcadores individuales
 * que comparten exactamente las mismas coordenadas geográficas.
 *
 * @type {number}
 */
const COINCIDENT_MARKER_SPREAD_RADIUS = 0.00004;

/**
 * Caché acotada FIFO en memoria para instancias compartidas e inmutables de `L.DivIcon` de clusters.
 *
 * @type {Map<string, L.DivIcon>}
 */
const clusterIconCache = new Map();

/**
 * Limpia la caché de iconos de agrupación.
 * Pensada principalmente para aislar el estado entre pruebas unitarias.
 *
 * @returns {void}
 */
export const clearClusterIconCache = () => {
  clusterIconCache.clear();
};

/**
 * Filtra una colección de incidencias conservando únicamente aquellas con
 * coordenadas numéricas finitas válidas para su representación cartográfica.
 *
 * @param {Array<Object>} [incidents=[]] - Lista de incidencias recibidas para el mapa.
 * @returns {Array<Object>} Colección depurada de incidencias con coordenadas válidas.
 */
export const filterValidMapIncidents = (incidents = []) => {
  if (!Array.isArray(incidents)) {
    return [];
  }

  return incidents.filter(
    (incident) =>
      incident != null &&
      typeof incident === 'object' &&
      typeof incident.latitude === 'number' &&
      Number.isFinite(incident.latitude) &&
      typeof incident.longitude === 'number' &&
      Number.isFinite(incident.longitude)
  );
};

/**
 * Filtra una colección de agrupaciones conservando únicamente clusters bien formados
 * con coordenadas numéricas finitas y un mínimo de 2 incidencias agrupadas.
 *
 * @param {Array<Object>} [clusters=[]] - Lista de agrupaciones recibidas del servidor.
 * @returns {Array<Object>} Colección depurada de clusters válidos (`count >= 2`).
 */
export const filterValidMapClusters = (clusters = []) => {
  if (!Array.isArray(clusters)) {
    return [];
  }

  return clusters.filter(
    (cluster) =>
      cluster != null &&
      typeof cluster === 'object' &&
      typeof cluster.latitude === 'number' &&
      Number.isFinite(cluster.latitude) &&
      typeof cluster.longitude === 'number' &&
      Number.isFinite(cluster.longitude) &&
      typeof cluster.count === 'number' &&
      Number.isFinite(cluster.count) &&
      cluster.count >= 2
  );
};

/**
 * Metadatos visuales y accesibles asociados a cada nivel de prioridad de un cluster.
 *
 * @type {Record<string, { priority: string, label: string, symbol: string, className: string }>}
 */
const CLUSTER_PRIORITY_META = {
  CRITICAL: {
    priority: 'CRITICAL',
    label: 'Crítica',
    symbol: '!',
    className: 'cluster-priority-critical',
  },
  HIGH: {
    priority: 'HIGH',
    label: 'Alta',
    symbol: '▲',
    className: 'cluster-priority-high',
  },
  MEDIUM: {
    priority: 'MEDIUM',
    label: 'Media',
    symbol: '●',
    className: 'cluster-priority-medium',
  },
  LOW: {
    priority: 'LOW',
    label: 'Baja',
    symbol: '▼',
    className: 'cluster-priority-low',
  },
};

/**
 * Obtiene los metadatos de representación (etiqueta, símbolo y clase CSS) para la prioridad máxima
 * de una agrupación, aplicando `MEDIUM` como respaldo ante valores ausentes o desconocidos.
 *
 * @param {string|null|undefined} priority - Prioridad máxima del cluster (`CRITICAL`, `HIGH`, `MEDIUM`, `LOW`).
 * @returns {{ priority: string, label: string, symbol: string, className: string }} Metadatos de prioridad.
 */
export const getClusterPriorityMeta = (priority) => {
  if (typeof priority !== 'string') {
    return CLUSTER_PRIORITY_META.MEDIUM;
  }

  const normalized = priority.trim().toUpperCase();
  return CLUSTER_PRIORITY_META[normalized] || CLUSTER_PRIORITY_META.MEDIUM;
};

/**
 * Construye y almacena en caché FIFO (máximo 200 entradas) un icono `L.DivIcon` para
 * representar una agrupación de incidencias con contador centrado, símbolo diferenciador
 * independiente del color y atributo `aria-label` descriptivo.
 * Las instancias devueltas son compartidas e inmutables.
 *
 * @param {number} count - Número total de incidencias agrupadas.
 * @param {string|null|undefined} [maxPriority='MEDIUM'] - Prioridad más alta presente en la agrupación.
 * @returns {L.DivIcon} Instancia compartida e inmutable de `L.DivIcon` para el cluster.
 */
export const createClusterMarkerIcon = (count, maxPriority = 'MEDIUM') => {
  const safeCount = Number.isFinite(Number(count)) ? Math.max(0, Math.trunc(Number(count))) : 0;
  const meta = getClusterPriorityMeta(maxPriority);
  const cacheKey = `${safeCount}:${meta.priority}`;

  if (clusterIconCache.has(cacheKey)) {
    return clusterIconCache.get(cacheKey);
  }

  if (clusterIconCache.size >= CLUSTER_ICON_CACHE_LIMIT) {
    const oldestKey = clusterIconCache.keys().next().value;
    clusterIconCache.delete(oldestKey);
  }

  const ariaLabel = `Agrupación de ${safeCount} incidencias, prioridad máxima ${meta.label}`;
  const html = `
    <div class="incident-cluster-badge" role="img" aria-label="${ariaLabel}">
      <span class="incident-cluster-priority" aria-hidden="true">${meta.symbol}</span>
      <span class="incident-cluster-count">${safeCount}</span>
    </div>
  `;

  const icon = L.divIcon({
    className: `incident-cluster-icon ${meta.className}`,
    html,
    iconSize: [44, 44],
    iconAnchor: [22, 22],
  });

  clusterIconCache.set(cacheKey, icon);
  return icon;
};

/**
 * Desplaza levemente en círculo (~0.00004°) las incidencias individuales que comparten
 * exactamente las mismas coordenadas (redondeadas a 6 decimales) para que puedan distinguirse
 * y seleccionarse individualmente sin mutar los objetos originales.
 *
 * @param {Array<Object>} [incidents=[]] - Lista de incidencias individuales.
 * @returns {Array<Object>} Nueva lista con copias desplazadas únicamente en coordenadas coincidentes.
 */
export const spreadCoincidentMarkers = (incidents = []) => {
  if (!Array.isArray(incidents) || incidents.length === 0) {
    return [];
  }

  const coordGroups = new Map();

  incidents.forEach((incident, index) => {
    if (
      incident != null &&
      typeof incident === 'object' &&
      typeof incident.latitude === 'number' &&
      Number.isFinite(incident.latitude) &&
      typeof incident.longitude === 'number' &&
      Number.isFinite(incident.longitude)
    ) {
      const key = `${incident.latitude.toFixed(6)},${incident.longitude.toFixed(6)}`;
      if (!coordGroups.has(key)) {
        coordGroups.set(key, []);
      }
      coordGroups.get(key).push(index);
    }
  });

  const indexOffsetMap = new Map();
  coordGroups.forEach((indices) => {
    if (indices.length > 1) {
      indices.forEach((originalIndex, positionInGroup) => {
        indexOffsetMap.set(originalIndex, {
          position: positionInGroup,
          total: indices.length,
        });
      });
    }
  });

  return incidents.map((incident, index) => {
    const groupInfo = indexOffsetMap.get(index);
    if (!groupInfo) {
      return incident;
    }

    const angle = (2 * Math.PI * groupInfo.position) / groupInfo.total;
    const latOffset = COINCIDENT_MARKER_SPREAD_RADIUS * Math.cos(angle);
    const lngOffset = COINCIDENT_MARKER_SPREAD_RADIUS * Math.sin(angle);

    return {
      ...incident,
      latitude: Number((incident.latitude + latOffset).toFixed(6)),
      longitude: Number((incident.longitude + lngOffset).toFixed(6)),
    };
  });
};
