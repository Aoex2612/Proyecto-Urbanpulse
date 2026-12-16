import { describe, it, expect, vi, beforeEach } from 'vitest';
import incidentService, {
  searchIncidents,
  getMyIncidents,
  getMapIncidents,
  getMapClusters,
  getIncidentsPage,
  normalizeIncidentPage,
  getAllIncidents,
  reverseGeocode,
  getIncidentPublicComments,
  getIncidentExternalContext,
} from './incidentService';
import api from './api';
import logger from '../utils/logger';

vi.mock('./api', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
    patch: vi.fn(),
  },
}));

vi.mock('../utils/logger', () => ({
  default: {
    error: vi.fn(),
    warn: vi.fn(),
    info: vi.fn(),
  },
}));

describe('incidentService', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  describe('searchIncidents', () => {
    it('realiza una busqueda multicriterio en /api/v2/incidents/search propagando los filtros', async () => {
      const mockResponse = { content: [{ id: 1, title: 'Farola rota' }], totalElements: 1 };
      api.get.mockResolvedValueOnce({ data: mockResponse });

      const params = {
        text: 'farola',
        category: 'Alumbrado',
        start: '2026-01-01',
        end: '2026-02-01',
        status: 'REPORTED',
        district: 'Centro',
        priority: 'HIGH',
        departmentId: 3,
        unassignedDepartment: false,
      };
      const result = await searchIncidents(params);

      expect(api.get).toHaveBeenCalledTimes(1);
      expect(api.get).toHaveBeenCalledWith('/api/v2/incidents/search', { params });
      expect(result).toEqual(mockResponse);
    });

    it('usa un objeto de parametros vacio por defecto y esta disponible en el default export', async () => {
      api.get.mockResolvedValueOnce({ data: [] });

      const result = await incidentService.searchIncidents();

      expect(api.get).toHaveBeenCalledWith('/api/v2/incidents/search', { params: {} });
      expect(result).toEqual([]);
    });
  });

  describe('getIncidentExternalContext', () => {
    it('consulta el contexto externo de la incidencia y devuelve la respuesta', async () => {
      const context = {
        weather: { temperature: 21.4 },
        emt: { stops: [] },
        district: 'Centro',
        neighborhood: 'La Alameda',
      };
      api.get.mockResolvedValueOnce({ data: context });

      const result = await getIncidentExternalContext(42);

      expect(api.get).toHaveBeenCalledWith('/api/v2/incidents/42/external-context');
      expect(result).toEqual(context);
    });
  });

  describe('getMapIncidents', () => {
    it('consulta el endpoint ligero del mapa y devuelve los marcadores sin transformarlos', async () => {
      const markers = [
        {
          id: '38d5a9f2-1e0a-4e8e-9d0b-1c2f3a4b5c6d',
          title: 'Farola rota',
          category: 'ALUMBRADO',
          latitude: 36.7213,
          longitude: -4.4214,
          status: 'REPORTED',
          priority: 'MEDIUM',
          createdAt: '2026-11-28T10:00:00Z',
        },
      ];
      api.get.mockResolvedValueOnce({ data: markers });

      const result = await getMapIncidents();

      expect(api.get).toHaveBeenCalledTimes(1);
      expect(api.get).toHaveBeenCalledWith('/api/v2/incidents/map');
      expect(result).toEqual(markers);
    });

    it('esta disponible mediante la exportacion default', async () => {
      api.get.mockResolvedValueOnce({ data: [] });

      expect(await incidentService.getMapIncidents()).toEqual([]);
    });

    it('envia los filtros al endpoint ligero y jamas a /incidents/search', async () => {
      const lightMarkers = [
        {
          id: 'L1sO4F7a9b2e4c3d8e5f6a7b',
          title: 'Farola filtrada',
          category: 'AL',
          latitude: 36.7213,
          longitude: -4.4214,
          status: 'R',
          priority: 'M',
          createdAt: '2026-11-28',
        },
      ];
      api.get.mockResolvedValueOnce({ data: lightMarkers });

      const filters = {
        text: undefined,
        category: 'Alumbrado',
        status: undefined,
        district: 'Centro',
        priority: undefined,
        departmentId: undefined,
        unassignedDepartment: true,
      };

      expect(await getMapIncidents(filters)).toEqual(lightMarkers);
      expect(api.get).toHaveBeenCalledTimes(1);
      expect(api.get).toHaveBeenCalledWith('/api/v2/incidents/map', {
        params: {
          category: 'Alumbrado',
          district: 'Centro',
          unassignedDepartment: true,
        },
      });
      expect(JSON.stringify(lightMarkers)).not.toContain('citizenEmail');
    });
  });

  describe('getMapClusters', () => {
    it('consulta /api/v2/incidents/map/clusters limpiando parametros vacios/nulos y enviando zoom, fechas y signal', async () => {
      const clusterResponse = {
        mode: 'CLUSTERS',
        totalElements: 120,
        clusters: [
          {
            latitude: 36.721,
            longitude: -4.421,
            count: 85,
            maxPriority: 'CRITICAL',
            minLat: 36.7,
            maxLat: 36.75,
            minLng: -4.45,
            maxLng: -4.4,
          },
        ],
        incidents: [],
        truncated: false,
      };
      api.get.mockResolvedValueOnce({ data: clusterResponse });

      const controller = new AbortController();
      const params = {
        minLat: 36.65,
        maxLat: 36.79,
        minLng: -4.52,
        maxLng: -4.32,
        zoom: 13,
        text: '',
        category: null,
        district: 'Centro',
        priority: undefined,
        unassignedDepartment: true,
        start: '2026-12-09T00:00:00.000Z',
        end: '2026-12-16T23:59:59.999Z',
      };

      const result = await getMapClusters(params, { signal: controller.signal });

      expect(api.get).toHaveBeenCalledTimes(1);
      expect(api.get).toHaveBeenCalledWith('/api/v2/incidents/map/clusters', {
        params: {
          minLat: 36.65,
          maxLat: 36.79,
          minLng: -4.52,
          maxLng: -4.32,
          zoom: 13,
          district: 'Centro',
          unassignedDepartment: true,
          start: '2026-12-09T00:00:00.000Z',
          end: '2026-12-16T23:59:59.999Z',
        },
        signal: controller.signal,
      });
      expect(result).toEqual(clusterResponse);
    });

    it('usa valores por defecto sin parametros y esta disponible en el default export', async () => {
      const emptyResponse = {
        mode: 'MARKERS',
        totalElements: 0,
        clusters: [],
        incidents: [],
        truncated: false,
      };
      api.get.mockResolvedValueOnce({ data: emptyResponse });

      const result = await incidentService.getMapClusters();

      expect(api.get).toHaveBeenCalledWith('/api/v2/incidents/map/clusters', {
        params: {},
        signal: undefined,
      });
      expect(result).toEqual(emptyResponse);
    });

    it('propaga errores de cancelacion cuando AbortController aborta la peticion', async () => {
      const cancelError = Object.assign(new Error('canceled'), {
        code: 'ERR_CANCELED',
        name: 'CanceledError',
      });
      api.get.mockRejectedValueOnce(cancelError);

      const controller = new AbortController();
      await expect(
        getMapClusters({ minLat: 36.65, maxLat: 36.79, minLng: -4.52, maxLng: -4.32, zoom: 12 }, { signal: controller.signal })
      ).rejects.toMatchObject({ code: 'ERR_CANCELED' });
    });
  });

  describe('getIncidentsPage', () => {
    it('sin filtros consulta /incidents con page y size y normaliza la pagina', async () => {
      const pageResponse = {
        content: [{ id: 'abc', title: 'Farola rota' }],
        totalElements: 23,
        totalPages: 3,
        page: 1,
        size: 10,
      };
      api.get.mockResolvedValueOnce({ data: pageResponse });

      const result = await getIncidentsPage({ page: 1, size: 10 });

      expect(api.get).toHaveBeenCalledWith('/api/v2/incidents', {
        params: { page: 1, size: 10 },
      });
      expect(result).toEqual(pageResponse);
    });

    it('con filtros consulta /incidents/search enviando fechas y el resto de criterios', async () => {
      const pageResponse = {
        content: [],
        totalElements: 0,
        totalPages: 0,
        page: 0,
        size: 10,
      };
      api.get.mockResolvedValueOnce({ data: pageResponse });

      const result = await getIncidentsPage({
        page: 0,
        size: 10,
        text: 'farola',
        category: 'ALUMBRADO',
        start: '2026-11-01T00:00:00Z',
        end: '2026-11-28T23:59:59Z',
        status: 'REPORTED',
        district: 'Centro',
        priority: 'HIGH',
        departmentId: '9f1c2d3e-4a5b-4c6d-8e9f-0a1b2c3d4e5f',
        unassignedDepartment: false,
      });

      expect(api.get).toHaveBeenCalledWith('/api/v2/incidents/search', {
        params: {
          page: 0,
          size: 10,
          text: 'farola',
          category: 'ALUMBRADO',
          start: '2026-11-01T00:00:00Z',
          end: '2026-11-28T23:59:59Z',
          status: 'REPORTED',
          district: 'Centro',
          priority: 'HIGH',
          departmentId: '9f1c2d3e-4a5b-4c6d-8e9f-0a1b2c3d4e5f',
          unassignedDepartment: false,
        },
      });
      expect(result).toEqual(pageResponse);
    });

    it('omite filtros vacios y decide el endpoint solo con los criterios con valor', async () => {
      api.get.mockResolvedValueOnce({
        data: { content: [], totalElements: 0, totalPages: 0, page: 2, size: 10 },
      });

      await getIncidentsPage({ page: 2, size: 10, text: '', category: null, start: undefined });

      expect(api.get).toHaveBeenCalledWith('/api/v2/incidents', {
        params: { page: 2, size: 10 },
      });
    });

    it('normaliza una respuesta legacy en forma de lista', async () => {
      const incidents = [{ id: 'a' }, { id: 'b' }];
      api.get.mockResolvedValueOnce({ data: incidents });

      const result = await getIncidentsPage({ page: 0, size: 10 });

      expect(result).toEqual({
        content: incidents,
        totalElements: 2,
        totalPages: 1,
        page: 0,
        size: 10,
      });
    });

    it('esta disponible mediante la exportacion default', async () => {
      api.get.mockResolvedValueOnce({
        data: { content: [], totalElements: 0, totalPages: 0, page: 0, size: 10 },
      });

      expect(await incidentService.getIncidentsPage()).toEqual({
        content: [],
        totalElements: 0,
        totalPages: 0,
        page: 0,
        size: 10,
      });
      expect(api.get).toHaveBeenCalledWith('/api/v2/incidents', { params: {} });
    });
  });

  describe('normalizeIncidentPage', () => {
    it('aporta valores por defecto cuando faltan metadatos', () => {
      expect(normalizeIncidentPage(undefined, 3, 25)).toEqual({
        content: [],
        totalElements: 0,
        totalPages: 0,
        page: 3,
        size: 25,
      });
    });

    it('respeta los metadatos devueltos por el servidor', () => {
      expect(normalizeIncidentPage({
        content: [{ id: 'x' }],
        totalElements: 41,
        totalPages: 5,
        page: 4,
        size: 10,
      })).toEqual({
        content: [{ id: 'x' }],
        totalElements: 41,
        totalPages: 5,
        page: 4,
        size: 10,
      });
    });

    it('trata una lista vacia como pagina sin elementos', () => {
      expect(normalizeIncidentPage([], 0, 10)).toEqual({
        content: [],
        totalElements: 0,
        totalPages: 0,
        page: 0,
        size: 10,
      });
    });
  });

  describe('getAllIncidents', () => {
    it('conserva el contrato legacy sin enviar parametros de paginacion', async () => {
      const incidents = [{ id: 'legacy-1' }];
      api.get.mockResolvedValueOnce({ data: incidents });

      const result = await getAllIncidents();

      expect(api.get).toHaveBeenCalledWith('/api/v2/incidents');
      expect(result).toEqual(incidents);
    });
  });

  describe('getMyIncidents', () => {
    it('realiza una petición GET a /api/v2/incidents/my-incidents con los parámetros adecuados', async () => {
      const mockPageResponse = {
        content: [
          { id: 1, title: 'Farola rota', status: 'REPORTED' },
          { id: 2, title: 'Bache en calzada', status: 'IN_PROGRESS' },
        ],
        totalElements: 2,
        totalPages: 1,
        page: 0,
        size: 10,
      };

      api.get.mockResolvedValueOnce({ data: mockPageResponse });

      const params = { page: 0, size: 10, status: 'REPORTED' };
      const result = await getMyIncidents(params);

      expect(api.get).toHaveBeenCalledTimes(1);
      expect(api.get).toHaveBeenCalledWith('/api/v2/incidents/my-incidents', { params });
      expect(result).toEqual(mockPageResponse);
    });

    it('también está disponible a través del objeto default export', async () => {
      const mockPageResponse = { content: [], totalElements: 0, totalPages: 0, page: 0, size: 10 };
      api.get.mockResolvedValueOnce({ data: mockPageResponse });

      const result = await incidentService.getMyIncidents();
      expect(result).toEqual(mockPageResponse);
    });
  });

  describe('reverseGeocode', () => {
    it('resuelve dirección, distrito y barrio al recibir coordenadas válidas', async () => {
      const mockGeoResponse = {
        address: 'Calle Marqués de Larios, 5',
        district: 'Centro',
        neighborhood: 'Centro Histórico',
      };

      api.get.mockResolvedValueOnce({ data: mockGeoResponse });

      const result = await reverseGeocode(36.7213, -4.4214);

      expect(api.get).toHaveBeenCalledTimes(1);
      expect(api.get).toHaveBeenCalledWith('/api/v2/incidents/geocode/reverse', {
        params: { latitude: 36.7213, longitude: -4.4214 },
      });
      expect(result).toEqual({
        address: 'Calle Marqués de Larios, 5',
        district: 'Centro',
        neighborhood: 'Centro Histórico',
      });
    });

    it('aplica degradación controlada retornando nulls si el servidor falla o hay error de red', async () => {
      const error = new Error('500 Internal Server Error');
      api.get.mockRejectedValueOnce(error);

      const result = await reverseGeocode(36.7213, -4.4214);

      expect(result).toEqual({
        address: null,
        district: null,
        neighborhood: null,
      });

      expect(logger.error).toHaveBeenCalledWith(
        'Error al resolver la geocodificación inversa',
        {
          operation: 'reverseGeocode',
          latitude: 36.7213,
          longitude: -4.4214,
          error,
        }
      );
    });

    it('también está disponible a través del objeto default export', async () => {
      api.get.mockResolvedValueOnce({
        data: { address: 'Calle Granada, 1', district: 'Centro', neighborhood: null },
      });

      const result = await incidentService.reverseGeocode(36.722, -4.42);
      expect(result).toEqual({
        address: 'Calle Granada, 1',
        district: 'Centro',
        neighborhood: null,
      });
    });
  });

  describe('getIncidentPublicComments', () => {
    it('consulta los comentarios de una incidencia mediante GET /api/v2/incidents/{id}/comments', async () => {
      const mockComments = [
        {
          id: 101,
          incidentId: 42,
          authorName: 'Operador Triaje',
          comment: 'Se ha enviado una brigada de mantenimiento.',
          isInternal: false,
          createdAt: '2026-11-06T10:00:00Z',
        },
      ];

      api.get.mockResolvedValueOnce({ data: mockComments });

      const result = await getIncidentPublicComments(42);

      expect(api.get).toHaveBeenCalledTimes(1);
      expect(api.get).toHaveBeenCalledWith('/api/v2/incidents/42/comments');
      expect(result).toEqual(mockComments);
    });

    it('recorre paginas adicionales cuando totalPages > 1 en getMapIncidents y getIncidentPublicComments', async () => {
      api.get
        .mockResolvedValueOnce({
          data: { content: [{ id: 'm1' }], totalPages: 2, size: 100 },
        })
        .mockResolvedValueOnce({
          data: { content: [{ id: 'm2' }], totalPages: 2, size: 100 },
        });

      const mapResult = await getMapIncidents({ minLat: 36.7, maxLat: 36.8, minLng: -4.5, maxLng: -4.4 });
      expect(mapResult).toEqual([{ id: 'm1' }, { id: 'm2' }]);

      api.get
        .mockResolvedValueOnce({
          data: { content: [{ id: 'c1' }], totalPages: 2, size: 20 },
        })
        .mockResolvedValueOnce({
          data: { content: [{ id: 'c2' }], totalPages: 2, size: 20 },
        });

      const commentsResult = await getIncidentPublicComments(42);
      expect(commentsResult).toEqual([{ id: 'c1' }, { id: 'c2' }]);
    });

    it('está accesible mediante la exportación default incidentService.getIncidentPublicComments', async () => {
      api.get.mockResolvedValueOnce({ data: [] });

      const result = await incidentService.getIncidentPublicComments(7);
      expect(api.get).toHaveBeenCalledWith('/api/v2/incidents/7/comments');
      expect(result).toEqual([]);
    });
  });
});
