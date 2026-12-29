import { describe, it, expect, beforeEach } from 'vitest';
import {
  defaultIcon,
  createColoredMarkerIcon,
  clearColoredMarkerIconCache,
} from './leafletIcons';
import {
  getIncidentMarkerIcon,
  MAP_MAX_ZOOM,
  SELECTED_LOCATION_MARKER_COLOR,
} from '../components/Map/mapConstants';

describe('leafletIcons y mapConstants', () => {
  beforeEach(() => {
    clearColoredMarkerIconCache();
  });

  describe('createColoredMarkerIcon', () => {
    it('reutiliza exactamente la misma instancia cacheada para el mismo color', () => {
      const first = createColoredMarkerIcon('#E53E3E');
      const second = createColoredMarkerIcon('#E53E3E');

      expect(first).toBe(second);
      expect(first.options.html).toContain('#E53E3E');
    });

    it('comparte la instancia por defecto cuando no se pasa color y cuando se pasa #3182CE', () => {
      const defaultCall = createColoredMarkerIcon();
      const explicitCall = createColoredMarkerIcon('#3182CE');

      expect(defaultCall).toBe(explicitCall);
    });

    it('devuelve instancias distintas para colores diferentes', () => {
      const red = createColoredMarkerIcon('#E53E3E');
      const green = createColoredMarkerIcon('#10B981');

      expect(red).not.toBe(green);
    });

    it('limpia la caché al invocar clearColoredMarkerIconCache', () => {
      const beforeClear = createColoredMarkerIcon('#0284c7');
      clearColoredMarkerIconCache();
      const afterClear = createColoredMarkerIcon('#0284c7');

      expect(beforeClear).not.toBe(afterClear);
    });
  });

  describe('mapConstants', () => {
    it('exporta MAP_MAX_ZOOM = 19 y SELECTED_LOCATION_MARKER_COLOR = #0284c7', () => {
      expect(MAP_MAX_ZOOM).toBe(19);
      expect(SELECTED_LOCATION_MARKER_COLOR).toBe('#0284c7');
    });

    it('getIncidentMarkerIcon reutiliza la misma instancia por estado entre llamadas sucesivas', () => {
      const statuses = ['REPORTED', 'IN_PROGRESS', 'RESOLVED', 'CLOSED', 'REJECTED'];

      statuses.forEach((status) => {
        const first = getIncidentMarkerIcon(status);
        const second = getIncidentMarkerIcon(status);
        expect(first).toBe(second);
      });

      expect(getIncidentMarkerIcon('VALIDATED')).toBe(defaultIcon);
      expect(getIncidentMarkerIcon('UNKNOWN')).toBe(defaultIcon);
    });
  });
});
