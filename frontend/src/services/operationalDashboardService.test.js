import { describe, it, expect, vi, beforeEach } from 'vitest';
import operationalDashboardService, {
  getOperationalKpis,
  getOperationalMapClusters,
  getOperationalIncidentsPage,
  getOperationalIncidentById,
} from './operationalDashboardService';
import api from './api';

vi.mock('./api', () => ({
  default: {
    get: vi.fn(),
  },
}));

describe('operationalDashboardService', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  describe('getOperationalKpis', () => {
    it('consulta /api/v2/dashboard/operational/kpis limpiando params vacios, traduciendo department y propagando signal', async () => {
      const kpisMock = {
        activeIncidents: 14,
        pendingValidation: 3,
        assignedOrInProgress: 7,
        criticalOrSlaAtRisk: 2,
        recentlyResolved: 5,
        slaComplianceRate: 87.5,
        evaluableSlaCount: 8,
        totalFilteredIncidents: 19,
        generatedAt: '2026-12-19T11:00:00Z',
      };
      api.get.mockResolvedValueOnce({ data: kpisMock });

      const controller = new AbortController();
      const result = await getOperationalKpis(
        {
          text: '',
          category: 'ALUMBRADO',
          start: null,
          end: undefined,
          status: 'ASSIGNED',
          district: 'Centro',
          priority: '',
          department: 'unassigned',
        },
        { signal: controller.signal }
      );

      expect(api.get).toHaveBeenCalledTimes(1);
      expect(api.get).toHaveBeenCalledWith('/api/v2/dashboard/operational/kpis', {
        params: {
          category: 'ALUMBRADO',
          status: 'ASSIGNED',
          district: 'Centro',
          unassignedDepartment: true,
        },
        signal: controller.signal,
      });
      expect(result).toEqual(kpisMock);
    });

    it('traduce department UUID a departmentId y respeta departmentId si ya viene mapeado', async () => {
      api.get.mockResolvedValueOnce({ data: {} });
      await getOperationalKpis({ department: '9f1c2d3e-4a5b-4c6d-8e9f-0a1b2c3d4e5f' });

      expect(api.get).toHaveBeenCalledWith('/api/v2/dashboard/operational/kpis', {
        params: {
          departmentId: '9f1c2d3e-4a5b-4c6d-8e9f-0a1b2c3d4e5f',
        },
        signal: undefined,
      });

      api.get.mockResolvedValueOnce({ data: {} });
      await operationalDashboardService.getOperationalKpis({
        departmentId: '11111111-2222-3333-4444-555555555555',
        unassignedDepartment: false,
      });

      expect(api.get).toHaveBeenLastCalledWith('/api/v2/dashboard/operational/kpis', {
        params: {
          departmentId: '11111111-2222-3333-4444-555555555555',
          unassignedDepartment: false,
        },
        signal: undefined,
      });
    });
  });

  describe('getOperationalMapClusters', () => {
    it('consulta /api/v2/dashboard/operational/map/clusters enviando viewport, filtros limpios y signal', async () => {
      const clustersMock = {
        mode: 'CLUSTERS',
        totalElements: 42,
        clusters: [{ latitude: 36.72, longitude: -4.42, count: 42, maxPriority: 'HIGH' }],
        incidents: [],
        truncated: false,
      };
      api.get.mockResolvedValueOnce({ data: clustersMock });

      const controller = new AbortController();
      const viewport = {
        minLat: 36.65,
        maxLat: 36.79,
        minLng: -4.52,
        maxLng: -4.32,
        zoom: 0,
      };
      const filters = {
        text: 'farola',
        category: '',
        priority: 'HIGH',
        department: 'dept-uuid-1',
        status: null,
      };

      const result = await getOperationalMapClusters(viewport, filters, {
        signal: controller.signal,
      });

      expect(api.get).toHaveBeenCalledTimes(1);
      expect(api.get).toHaveBeenCalledWith('/api/v2/dashboard/operational/map/clusters', {
        params: {
          minLat: 36.65,
          maxLat: 36.79,
          minLng: -4.52,
          maxLng: -4.32,
          zoom: 0,
          text: 'farola',
          priority: 'HIGH',
          departmentId: 'dept-uuid-1',
        },
        signal: controller.signal,
      });
      expect(result).toEqual(clustersMock);
    });

    it('funciona sin argumentos mediante el export por defecto', async () => {
      const emptyClusters = {
        mode: 'MARKERS',
        totalElements: 0,
        clusters: [],
        incidents: [],
        truncated: false,
      };
      api.get.mockResolvedValueOnce({ data: emptyClusters });

      const result = await operationalDashboardService.getOperationalMapClusters();

      expect(api.get).toHaveBeenCalledWith('/api/v2/dashboard/operational/map/clusters', {
        params: {},
        signal: undefined,
      });
      expect(result).toEqual(emptyClusters);
    });
  });

  describe('getOperationalIncidentsPage', () => {
    it('consulta /api/v2/dashboard/operational/incidents con page=0 y size=10 por defecto y normaliza la pagina', async () => {
      const pageResponse = {
        content: [{ id: 'inc-1', title: 'Semaforo apagado' }],
        totalElements: 1,
        totalPages: 1,
        page: 0,
        size: 10,
      };
      api.get.mockResolvedValueOnce({ data: pageResponse });

      const result = await getOperationalIncidentsPage();

      expect(api.get).toHaveBeenCalledTimes(1);
      expect(api.get).toHaveBeenCalledWith('/api/v2/dashboard/operational/incidents', {
        params: {
          page: 0,
          size: 10,
        },
        signal: undefined,
      });
      expect(result).toEqual(pageResponse);
    });

    it('envia paginacion explicita, filtros limpios, signal y normaliza respuestas incompletas o en array', async () => {
      api.get.mockResolvedValueOnce({
        data: [{ id: 'inc-legacy', title: 'Bache en calzada' }],
      });

      const controller = new AbortController();
      const result = await operationalDashboardService.getOperationalIncidentsPage(
        {
          text: 'bache',
          district: '',
          start: '2026-12-01T00:00:00.000Z',
          end: undefined,
          department: 'unassigned',
        },
        2,
        25,
        { signal: controller.signal }
      );

      expect(api.get).toHaveBeenCalledWith('/api/v2/dashboard/operational/incidents', {
        params: {
          page: 2,
          size: 25,
          text: 'bache',
          start: '2026-12-01T00:00:00.000Z',
          unassignedDepartment: true,
        },
        signal: controller.signal,
      });
      expect(result).toEqual({
        content: [{ id: 'inc-legacy', title: 'Bache en calzada' }],
        totalElements: 1,
        totalPages: 1,
        page: 2,
        size: 25,
      });
    });
  });

  describe('getOperationalIncidentById', () => {
    it('consulta /api/v2/dashboard/operational/incidents/{id} propagando signal', async () => {
      const detailMock = {
        id: '38d5a9f2-1e0a-4e8e-9d0b-1c2f3a4b5c6d',
        title: 'Contenedor desbordado',
        status: 'IN_PROGRESS',
      };
      api.get.mockResolvedValueOnce({ data: detailMock });

      const controller = new AbortController();
      const result = await getOperationalIncidentById('38d5a9f2-1e0a-4e8e-9d0b-1c2f3a4b5c6d', {
        signal: controller.signal,
      });

      expect(api.get).toHaveBeenCalledTimes(1);
      expect(api.get).toHaveBeenCalledWith(
        '/api/v2/dashboard/operational/incidents/38d5a9f2-1e0a-4e8e-9d0b-1c2f3a4b5c6d',
        { signal: controller.signal }
      );
      expect(result).toEqual(detailMock);
    });

    it('propaga errores de cancelacion de AbortController y esta disponible en el export default', async () => {
      const cancelError = Object.assign(new Error('canceled'), {
        code: 'ERR_CANCELED',
        name: 'CanceledError',
      });
      api.get.mockRejectedValueOnce(cancelError);

      const controller = new AbortController();
      await expect(
        operationalDashboardService.getOperationalIncidentById('inc-404', {
          signal: controller.signal,
        })
      ).rejects.toMatchObject({ code: 'ERR_CANCELED' });
    });
  });
});
