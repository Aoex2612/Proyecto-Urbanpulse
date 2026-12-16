import { describe, it, expect, beforeEach } from 'vitest';
import {
  CLUSTER_ICON_CACHE_LIMIT,
  clearClusterIconCache,
  filterValidMapIncidents,
  filterValidMapClusters,
  getClusterPriorityMeta,
  createClusterMarkerIcon,
  spreadCoincidentMarkers,
} from './mapClusterUtils';

describe('mapClusterUtils', () => {
  beforeEach(() => {
    clearClusterIconCache();
  });

  describe('filterValidMapIncidents', () => {
    it('conserva incidencias con coordenadas numéricas finitas y descarta nulos o inválidas', () => {
      const input = [
        null,
        undefined,
        { id: 1, latitude: 36.72, longitude: -4.42 },
        { id: 2, latitude: '36.72', longitude: -4.42 },
        { id: 3, latitude: Number.NaN, longitude: -4.42 },
        { id: 4, latitude: 36.72, longitude: Number.POSITIVE_INFINITY },
        { id: 5, latitude: 36.73, longitude: -4.41 },
      ];

      const result = filterValidMapIncidents(input);
      expect(result.map((item) => item.id)).toEqual([1, 5]);
    });

    it('devuelve lista vacía si la entrada no es un array', () => {
      expect(filterValidMapIncidents(null)).toEqual([]);
      expect(filterValidMapIncidents(undefined)).toEqual([]);
    });
  });

  describe('filterValidMapClusters', () => {
    it('descarta clusters malformados o con count < 2', () => {
      const input = [
        null,
        { latitude: 36.72, longitude: -4.42, count: 1, maxPriority: 'HIGH' },
        { latitude: 36.72, longitude: -4.42, count: 0, maxPriority: 'LOW' },
        { latitude: '36.72', longitude: -4.42, count: 5, maxPriority: 'MEDIUM' },
        { latitude: 36.72, longitude: Number.NaN, count: 5, maxPriority: 'MEDIUM' },
        { latitude: 36.72, longitude: -4.42, count: 2, maxPriority: 'CRITICAL' },
        { latitude: 36.73, longitude: -4.41, count: 14, maxPriority: 'LOW' },
      ];

      const result = filterValidMapClusters(input);
      expect(result).toHaveLength(2);
      expect(result.map((c) => c.count)).toEqual([2, 14]);
    });

    it('devuelve lista vacía si la entrada no es un array', () => {
      expect(filterValidMapClusters(null)).toEqual([]);
    });
  });

  describe('getClusterPriorityMeta', () => {
    it('devuelve símbolo, clase y etiqueta para cada prioridad conocida', () => {
      expect(getClusterPriorityMeta('CRITICAL')).toEqual({
        priority: 'CRITICAL',
        label: 'Crítica',
        symbol: '!',
        className: 'cluster-priority-critical',
      });
      expect(getClusterPriorityMeta('high')).toEqual({
        priority: 'HIGH',
        label: 'Alta',
        symbol: '▲',
        className: 'cluster-priority-high',
      });
      expect(getClusterPriorityMeta('MEDIUM')).toEqual({
        priority: 'MEDIUM',
        label: 'Media',
        symbol: '●',
        className: 'cluster-priority-medium',
      });
      expect(getClusterPriorityMeta('LOW')).toEqual({
        priority: 'LOW',
        label: 'Baja',
        symbol: '▼',
        className: 'cluster-priority-low',
      });
    });

    it('aplica MEDIUM como respaldo ante valores nulos o desconocidos', () => {
      expect(getClusterPriorityMeta(null).priority).toBe('MEDIUM');
      expect(getClusterPriorityMeta(undefined).priority).toBe('MEDIUM');
      expect(getClusterPriorityMeta('UNKNOWN').priority).toBe('MEDIUM');
    });
  });

  describe('createClusterMarkerIcon', () => {
    it('incluye contador, símbolo no dependiente solo del color, clase y aria-label', () => {
      const icon = createClusterMarkerIcon(42, 'CRITICAL');

      expect(icon.options.className).toContain('incident-cluster-icon');
      expect(icon.options.className).toContain('cluster-priority-critical');
      expect(icon.options.html).toContain('42');
      expect(icon.options.html).toContain('!');
      expect(icon.options.html).toContain('aria-label="Agrupación de 42 incidencias, prioridad máxima Crítica"');
    });

    it('reutiliza la misma instancia en caché y aplica expulsión FIFO al superar el límite de 200', () => {
      expect(CLUSTER_ICON_CACHE_LIMIT).toBe(200);

      const cachedFirst = createClusterMarkerIcon(2, 'HIGH');
      expect(createClusterMarkerIcon(2, 'HIGH')).toBe(cachedFirst);

      const secondEntry = createClusterMarkerIcon(3, 'HIGH');

      for (let count = 4; count <= CLUSTER_ICON_CACHE_LIMIT + 2; count += 1) {
        createClusterMarkerIcon(count, 'HIGH');
      }

      // Al insertar la entrada 201 (count=202), la primera entrada (count=2) debe haberse expulsado (FIFO)
      // mientras que la segunda (count=3) sigue en caché hasta la siguiente inserción
      expect(createClusterMarkerIcon(3, 'HIGH')).toBe(secondEntry);

      const recreatedFirst = createClusterMarkerIcon(2, 'HIGH');
      expect(recreatedFirst).not.toBe(cachedFirst);
    });
  });

  describe('spreadCoincidentMarkers', () => {
    it('no modifica marcadores con coordenadas únicas', () => {
      const incidents = [
        { id: 1, latitude: 36.7213, longitude: -4.4214 },
        { id: 2, latitude: 36.7313, longitude: -4.4314 },
      ];

      const result = spreadCoincidentMarkers(incidents);
      expect(result).toEqual(incidents);
      expect(result[0]).toBe(incidents[0]);
    });

    it('desplaza marcadores coincidentes sin mutar los objetos originales', () => {
      const firstOriginal = { id: 1, latitude: 36.7213, longitude: -4.4214 };
      const secondOriginal = { id: 2, latitude: 36.7213004, longitude: -4.4214004 };
      const thirdUnique = { id: 3, latitude: 36.75, longitude: -4.45 };

      const result = spreadCoincidentMarkers([firstOriginal, secondOriginal, thirdUnique]);

      // Objetos originales intactos
      expect(firstOriginal.latitude).toBe(36.7213);
      expect(firstOriginal.longitude).toBe(-4.4214);
      expect(secondOriginal.latitude).toBe(36.7213004);

      // Copias desplazadas en coordenadas distintas
      expect(result[0]).not.toBe(firstOriginal);
      expect(result[1]).not.toBe(secondOriginal);
      expect(
        result[0].latitude !== result[1].latitude || result[0].longitude !== result[1].longitude
      ).toBe(true);

      // El marcador único permanece intacto
      expect(result[2]).toBe(thirdUnique);
    });

    it('devuelve lista vacía ante entrada vacía o no array', () => {
      expect(spreadCoincidentMarkers([])).toEqual([]);
      expect(spreadCoincidentMarkers(null)).toEqual([]);
    });
  });
});
