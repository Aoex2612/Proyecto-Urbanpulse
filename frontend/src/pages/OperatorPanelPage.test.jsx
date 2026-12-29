/**
 * @fileoverview Pruebas de integración del Panel de Operador y Gestión de Triaje (`OperatorPanelPage`).
 * Valida la renderización del panel, cálculo de estadísticas, visualización de badges departamentales
 * y ejecución reactiva de acciones contextuales: validación, rechazo, prioridad asistida, asignación,
 * inicio de trabajo, resolución técnica, cierre, reapertura, reevaluación y muro de comentarios.
 */

import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import OperatorPanelPage from './OperatorPanelPage';
import incidentService from '../services/incidentService';
import operationalDashboardService from '../services/operationalDashboardService';
import triageService from '../services/triageService';
import authService from '../services/authService';
import notificationService from '../services/notificationService';
import logger from '../utils/logger';

vi.mock('../utils/logger', () => ({
  default: {
    error: vi.fn(),
    warn: vi.fn(),
    info: vi.fn(),
  },
}));

vi.mock('../services/notificationService', () => ({
  default: {
    getNotifications: vi.fn(() => Promise.resolve([])),
    markAsRead: vi.fn(() => Promise.resolve()),
  },
}));

vi.mock('../services/analyticsService', () => ({
  default: {
    getDepartmentRecommendation: vi.fn(() => Promise.resolve(null)),
  },
}));

// Mock de servicios
vi.mock('../services/incidentService', () => ({
  default: {
    getAllIncidents: vi.fn(),
    getIncidentsPage: vi.fn(),
    searchIncidents: vi.fn(),
  },
}));

vi.mock('../services/operationalDashboardService', () => ({
  default: {
    getOperationalIncidentsPage: vi.fn(),
  },
}));

vi.mock('../services/authService', () => ({
  default: {
    getUser: vi.fn(() => ({
      id: 99,
      fullName: 'Administrador Test',
      email: 'admin@malaga.es',
      role: 'ADMIN',
    })),
    logout: vi.fn(),
  },
}));

vi.mock('../services/triageService', () => ({
  default: {
    calculatePriority: vi.fn(),
    updatePriority: vi.fn(),
    validateIncident: vi.fn(),
    rejectIncident: vi.fn(),
    reevaluateIncident: vi.fn(),
    startWork: vi.fn(),
    resolveIncident: vi.fn(),
    closeIncident: vi.fn(),
    reopenIncident: vi.fn(),
    assignIncident: vi.fn(),
    deactivateAssignment: vi.fn(),
    getIncidentComments: vi.fn().mockResolvedValue([]),
    createComment: vi.fn(),
    updateComment: vi.fn(),
    getDepartments: vi.fn().mockResolvedValue([]),
    getTechniciansByDepartment: vi.fn().mockResolvedValue([]),
    getIncidentAssignments: vi.fn().mockResolvedValue([]),
  },
}));

describe('OperatorPanelPage — Integración de Triaje Operativo', () => {
  beforeEach(() => {
    if (!HTMLDialogElement.prototype.showModal) {
      HTMLDialogElement.prototype.showModal = function showModal() {
        this.open = true;
      };
    }
    if (!HTMLDialogElement.prototype.close) {
      HTMLDialogElement.prototype.close = function close() {
        this.open = false;
      };
    }
  });

  const PAGE_SIZE = 10;

  /**
   * Construye una respuesta paginada equivalente a la del adaptador del servicio.
   *
   * @param {Array<Object>} content - Contenido de la pagina.
   * @param {Object} [options] - Metadatos opcionales de la pagina.
   * @returns {Object} Respuesta paginada normalizada.
   */
  const asPage = (content, { page = 0, size = PAGE_SIZE, totalElements = content.length } = {}) => ({
    content,
    totalElements,
    totalPages: Math.ceil(totalElements / size),
    page,
    size,
  });

  const mockIncidents = [
    {
      id: 1,
      title: 'Bache profundo en calzada',
      description: 'Hoyo en asfalto que corta carril derecho.',
      category: 'Vías Públicas',
      priority: 'HIGH',
      status: 'REPORTED',
      createdAt: '2026-11-01T10:00:00Z',
      assignments: [],
    },
    {
      id: 2,
      title: 'Farola fundida en parque',
      description: 'Luminaria apagada en zona infantil.',
      category: 'Alumbrado',
      priority: 'MEDIUM',
      status: 'VALIDATED',
      createdAt: '2026-11-01T11:00:00Z',
      assignments: [],
    },
    {
      id: 3,
      title: 'Contenedor quemado',
      description: 'Restos de plástico quemado en acera.',
      category: 'Limpieza',
      priority: 'HIGH',
      status: 'ASSIGNED',
      createdAt: '2026-11-01T12:00:00Z',
      assignments: [
        {
          id: 501,
          departmentId: 10,
          departmentName: 'Limpieza Urbana',
          technicianId: 44,
          technicianName: 'Carlos Técnico',
          isActive: true,
        },
      ],
    },
    {
      id: 4,
      title: 'Fuga de agua en boca de riego',
      description: 'Pérdida continua de agua potable.',
      category: 'Vías Públicas',
      priority: 'CRITICAL',
      status: 'IN_PROGRESS',
      createdAt: '2026-11-01T13:00:00Z',
      assignments: [
        {
          id: 502,
          departmentId: 12,
          departmentName: 'Aguas de Málaga',
          technicianId: 45,
          technicianName: 'Marta Fontanera',
          isActive: true,
        },
      ],
    },
    {
      id: 5,
      title: 'Banco roto en plaza',
      description: 'Listón de madera suelto.',
      category: 'Mobiliario Urbano',
      priority: 'LOW',
      status: 'RESOLVED',
      createdAt: '2026-11-01T14:00:00Z',
      assignments: [],
    },
    {
      id: 6,
      title: 'Pintada en muro histórico',
      description: 'Grafiti en fachada protegida.',
      category: 'Limpieza',
      priority: 'LOW',
      status: 'REJECTED',
      createdAt: '2026-11-01T15:00:00Z',
      assignments: [],
    },
  ];

  beforeEach(() => {
    vi.clearAllMocks();
    authService.getUser.mockReturnValue({
      id: 99,
      fullName: 'Administrador Test',
      email: 'admin@malaga.es',
      role: 'ADMIN',
    });
    incidentService.getIncidentsPage.mockResolvedValue(asPage(mockIncidents));
    operationalDashboardService.getOperationalIncidentsPage.mockResolvedValue(asPage(mockIncidents));
    triageService.getDepartments.mockResolvedValue([]);
    notificationService.getNotifications.mockResolvedValue([]);
  });

  const renderPanel = () =>
    render(
      <MemoryRouter>
        <OperatorPanelPage />
      </MemoryRouter>
    );

  const filterableIncidents = [
    {
      id: 11,
      title: 'Bache en el Centro',
      description: 'Hoyo en calzada del distrito Centro.',
      category: 'Vías Públicas',
      priority: 'HIGH',
      status: 'REPORTED',
      district: 'Centro',
      createdAt: '2026-11-01T10:00:00Z',
      assignments: [],
    },
    {
      id: 12,
      title: 'Farola fundida en el Este',
      description: 'Luminaria apagada en el distrito Este.',
      category: 'Alumbrado',
      priority: 'LOW',
      status: 'VALIDATED',
      district: 'Este',
      createdAt: '2026-11-01T11:00:00Z',
      assignments: [
        {
          id: 601,
          departmentId: 'uuid-limpieza',
          departmentName: 'Limpieza Urbana',
          isActive: true,
        },
      ],
    },
  ];

  it('renderiza la vista con el resumen general, estadísticas y la lista de incidencias', async () => {
    renderPanel();

    expect(await screen.findByText('Centro de Triaje y Operaciones Urbanas')).toBeInTheDocument();
    expect(await screen.findByText('Bache profundo en calzada')).toBeInTheDocument();
    expect(screen.getByText('Farola fundida en parque')).toBeInTheDocument();
    expect(screen.getByText('Contenedor quemado')).toBeInTheDocument();

    // Verificación de estadísticas
    expect(screen.getByText('Pendientes de Triaje')).toBeInTheDocument();
    expect(screen.getByText('En Tramitación')).toBeInTheDocument();
    expect(screen.getByText('Resueltas / Cerradas')).toBeInTheDocument();
    expect(screen.getByText('Total de resultados')).toBeInTheDocument();
    expect(screen.getAllByText('En la página actual')).toHaveLength(3);
  });

  it('muestra badges de departamentos y técnicos asignados o "Sin asignar"', async () => {
    renderPanel();

    await screen.findByText('Contenedor quemado');

    // Incidencia #3 tiene asignación a 'Limpieza Urbana' y técnico 'Carlos Técnico'
    expect(screen.getByText(/Limpieza Urbana/i)).toBeInTheDocument();
    expect(screen.getByText(/Carlos Técnico/i)).toBeInTheDocument();

    // Incidencias sin asignación muestran 'Sin asignar'
    const unassignedBadges = screen.getAllByText('Sin asignar');
    expect(unassignedBadges.length).toBeGreaterThan(0);
  });

  it('permite validar una incidencia en estado REPORTED y actualiza reactivamente a VALIDATED', async () => {
    triageService.validateIncident.mockResolvedValue({
      id: 1,
      status: 'VALIDATED',
    });

    renderPanel();

    const validateBtn = await screen.findByRole('button', { name: 'Validar incidencia #1' });
    fireEvent.click(validateBtn);

    await waitFor(() => {
      expect(triageService.validateIncident).toHaveBeenCalledWith(1);
      expect(
        screen.getByText(/Incidencia #1 validada formalmente en el circuito de operaciones/i)
      ).toBeInTheDocument();
    });
  });

  it('abre el modal de motivo al pulsar Rechazar en una incidencia REPORTED y ejecuta el rechazo', async () => {
    triageService.rejectIncident.mockResolvedValue({
      id: 1,
      status: 'REJECTED',
    });

    renderPanel();

    const rejectBtn = await screen.findByRole('button', { name: 'Rechazar incidencia #1' });
    fireEvent.click(rejectBtn);

    // Modal de motivo visible
    expect(screen.getByText('Rechazar Incidencia #1')).toBeInTheDocument();
    const textarea = screen.getByPlaceholderText(/Detalla el motivo del rechazo/i);

    // Escribir motivo >= 5 caracteres
    fireEvent.change(textarea, { target: { value: 'Reporte improcedente o fuera de término municipal' } });
    const confirmBtn = screen.getByRole('button', { name: 'Confirmar Rechazo' });
    fireEvent.click(confirmBtn);

    await waitFor(() => {
      expect(triageService.rejectIncident).toHaveBeenCalledWith(1, {
        reason: 'Reporte improcedente o fuera de término municipal',
      });
      expect(screen.getByText(/Incidencia #1 rechazada y asignaciones inactivadas/i)).toBeInTheDocument();
    });
  });

  it('abre el PriorityAssistantModal al pulsar el botón del asistente de prioridad', async () => {
    renderPanel();

    const priorityBtn = await screen.findByRole('button', {
      name: 'Prioridad asistida para incidencia #1',
    });
    fireEvent.click(priorityBtn);

    // Modal de cálculo asistido abierto
    expect(await screen.findByText('Asistente de Priorización')).toBeInTheDocument();
    expect(screen.getByText('Factores de Riesgo e Impacto')).toBeInTheDocument();
  });

  it('abre el AssignmentModal al pulsar Asignar Departamentos/Técnicos en estado VALIDATED', async () => {
    renderPanel();

    const assignBtn = await screen.findByRole('button', {
      name: 'Asignar departamentos a #2',
    });
    fireEvent.click(assignBtn);

    // Modal de asignación multidepartamental abierto
    expect(
      await screen.findByText('Asignación de Departamentos y Técnicos')
    ).toBeInTheDocument();
  });

  it('permite iniciar trabajo técnico en incidencias ASSIGNED transicionando a IN_PROGRESS', async () => {
    triageService.startWork.mockResolvedValue({
      id: 3,
      status: 'IN_PROGRESS',
    });

    renderPanel();

    const startBtn = await screen.findByRole('button', {
      name: 'Iniciar trabajo en incidencia #3',
    });
    fireEvent.click(startBtn);

    await waitFor(() => {
      expect(triageService.startWork).toHaveBeenCalledWith(3);
      expect(
        screen.getByText(/Trabajos de campo iniciados sobre la incidencia #3/i)
      ).toBeInTheDocument();
    });
  });

  it('abre el ResolveIncidentModal al pulsar Resolver en una incidencia IN_PROGRESS', async () => {
    renderPanel();

    const resolveBtn = await screen.findByRole('button', {
      name: 'Resolver incidencia #4',
    });
    fireEvent.click(resolveBtn);

    // Modal de resolución técnica abierto
    expect(await screen.findByText('Reportar Resolución de Incidencia')).toBeInTheDocument();
    expect(screen.getByText(/Memoria de Actuaciones Realizadas/i)).toBeInTheDocument();
  });

  it('permite cerrar una incidencia RESOLVED llamando al endpoint closeIncident', async () => {
    triageService.closeIncident.mockResolvedValue({
      id: 5,
      status: 'CLOSED',
    });

    renderPanel();

    const closeBtn = await screen.findByRole('button', {
      name: 'Cerrar incidencia #5',
    });
    fireEvent.click(closeBtn);

    await waitFor(() => {
      expect(triageService.closeIncident).toHaveBeenCalledWith(5);
      expect(screen.getByText(/Incidencia #5 cerrada formal y administrativamente/i)).toBeInTheDocument();
    });
  });

  it('permite reabrir una incidencia RESOLVED abriendo el ReasonModal y enviando la justificación', async () => {
    triageService.reopenIncident.mockResolvedValue({
      id: 5,
      status: 'REOPENED',
    });

    renderPanel();

    const reopenBtn = await screen.findByRole('button', {
      name: 'Reabrir incidencia #5',
    });
    fireEvent.click(reopenBtn);

    // Modal de reapertura abierto
    expect(screen.getByText('Reabrir Incidencia #5')).toBeInTheDocument();
    const textarea = screen.getByPlaceholderText(/Explica por qué la resolución fue insuficiente/i);

    fireEvent.change(textarea, { target: { value: 'La reparación se soltó a las pocas horas' } });
    const confirmBtn = screen.getByRole('button', { name: 'Confirmar Reapertura' });
    fireEvent.click(confirmBtn);

    await waitFor(() => {
      expect(triageService.reopenIncident).toHaveBeenCalledWith(5, {
        reason: 'La reparación se soltó a las pocas horas',
      });
      expect(screen.getByText(/Incidencia #5 reabierta para nuevas actuaciones/i)).toBeInTheDocument();
    });
  });

  it('permite reevaluar una incidencia REJECTED seleccionando targetStatus y enviando motivo', async () => {
    triageService.reevaluateIncident.mockResolvedValue({
      id: 6,
      status: 'VALIDATED',
    });

    renderPanel();

    const reevaluateBtn = await screen.findByRole('button', {
      name: 'Reevaluar incidencia rechazada #6',
    });
    fireEvent.click(reevaluateBtn);

    expect(screen.getByText('Reevaluar Incidencia Rechazada #6')).toBeInTheDocument();
    const textarea = screen.getByPlaceholderText(/Justifica la rectificación/i);
    fireEvent.change(textarea, { target: { value: 'Se aporta informe que demuestra competencia municipal' } });

    const confirmBtn = screen.getByRole('button', { name: 'Confirmar Reevaluación' });
    fireEvent.click(confirmBtn);

    await waitFor(() => {
      expect(triageService.reevaluateIncident).toHaveBeenCalledWith(6, {
        targetStatus: 'VALIDATED',
        reason: 'Se aporta informe que demuestra competencia municipal',
      });
      expect(screen.getByText(/Incidencia #6 reevaluada y reactivada en estado 'Validada'/i)).toBeInTheDocument();
    });
  });

  it('abre el modal de comentarios al pulsar el botón Comentarios', async () => {
    renderPanel();

    const commentsBtn = await screen.findByRole('button', {
      name: 'Ver y redactar comentarios de la incidencia #1',
    });
    fireEvent.click(commentsBtn);

    expect(screen.getByText(/Muro de Comentarios — Incidencia #1/i)).toBeInTheDocument();
  });

  it('renderiza cabecera y cuerpo como hijos directos del dialog de comentarios sin wrapper intermedio', async () => {
    renderPanel();

    const commentsBtn = await screen.findByRole('button', {
      name: 'Ver y redactar comentarios de la incidencia #1',
    });
    fireEvent.click(commentsBtn);

    const modalTitle = screen.getByText(/Muro de Comentarios — Incidencia #1/i);
    const dialog = modalTitle.closest('dialog');

    expect(dialog).not.toBeNull();
    expect(dialog.children).toHaveLength(2);
    expect(dialog.children[0]).toHaveClass('modal-header', 'comments-modal-header');
    expect(dialog.children[1]).toHaveClass('comments-modal-body');
    expect(dialog.querySelector(':scope > div')).toBe(dialog.children[1]);
  });

  it('cierra el modal de comentarios al pulsar el backdrop y no al hacer clic en la cabecera', async () => {
    renderPanel();

    const commentsBtn = await screen.findByRole('button', {
      name: 'Ver y redactar comentarios de la incidencia #1',
    });
    fireEvent.click(commentsBtn);

    const modalTitle = screen.getByText(/Muro de Comentarios — Incidencia #1/i);
    const dialog = modalTitle.closest('dialog');
    fireEvent.click(dialog.querySelector('.comments-modal-header'));
    expect(screen.getByText(/Muro de Comentarios — Incidencia #1/i)).toBeInTheDocument();

    fireEvent.click(dialog);
    expect(screen.queryByText(/Muro de Comentarios — Incidencia #1/i)).not.toBeInTheDocument();
  });

  it('para rol TECHNICIAN adapta el encabezado a Mis Asignaciones Técnicas y oculta acciones de triaje exclusivo', async () => {
    authService.getUser.mockReturnValue({
      id: 44,
      fullName: 'Carlos Técnico',
      email: 'carlos.tech@malaga.es',
      role: 'TECHNICIAN',
    });

    renderPanel();

    expect(await screen.findByText('Mis Asignaciones Técnicas')).toBeInTheDocument();
    expect(
      screen.getByText('Incidencias asignadas para intervención y resolución técnica en campo.')
    ).toBeInTheDocument();
    expect(screen.getByText('Técnico de Campo')).toBeInTheDocument();

    // Verificación de estadísticas específicas de técnico
    expect(screen.getByText('Pendientes de Inicio')).toBeInTheDocument();
    expect(screen.getByText('En Intervención')).toBeInTheDocument();
    expect(screen.getByText('Total de resultados')).toBeInTheDocument();

    // Botones de técnico presentes para su incidencia asignada y en progreso
    expect(await screen.findByRole('button', { name: 'Iniciar trabajo en incidencia #3' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Resolver incidencia #4' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Ver y redactar comentarios de la incidencia #3' })).toBeInTheDocument();

    // Debe consultar el endpoint acotado al técnico, mostrar "Mis asignadas" y ocultar Departamento
    expect(operationalDashboardService.getOperationalIncidentsPage).toHaveBeenCalledWith(
      expect.any(Object),
      0,
      PAGE_SIZE
    );
    expect(incidentService.getIncidentsPage).not.toHaveBeenCalled();
    expect(screen.getByText('Mis asignadas')).toBeInTheDocument();
    expect(screen.queryByLabelText(/Departamento:/i)).not.toBeInTheDocument();

    // Acciones de operador ocultas para técnico
    expect(screen.queryByRole('button', { name: 'Validar incidencia #1' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Rechazar incidencia #1' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Asignar departamentos a #2' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Cerrar incidencia #5' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Reabrir incidencia #5' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Prioridad asistida para incidencia #1' })).not.toBeInTheDocument();
  });

  it('muestra correctamente departamento y tecnico cuando el backend v2 devuelve activeAssignments', async () => {
    authService.getUser.mockReturnValue({
      id: 44,
      fullName: 'Alvaro Gomez',
      email: 'tech.obras1@urbanpulse.es',
      role: 'TECHNICIAN',
    });
    operationalDashboardService.getOperationalIncidentsPage.mockResolvedValueOnce(
      asPage([
        {
          id: 'uuid-inc-v2',
          title: 'Socavon en calzada',
          description: 'Deterioro grave en via publica.',
          category: 'Pavimento y Aceras',
          priority: 'HIGH',
          status: 'ASSIGNED',
          createdAt: '2026-12-19T10:00:00Z',
          activeAssignments: [
            {
              id: 'uuid-asg-1',
              departmentId: 'uuid-dept-1',
              departmentName: 'Vias y Obras',
              technicianId: 'uuid-tech-1',
              technicianName: 'Alvaro Gomez',
              isActive: true,
            },
          ],
        },
      ])
    );

    renderPanel();

    expect(await screen.findByText('Socavon en calzada')).toBeInTheDocument();
    const table = screen.getByRole('table');
    expect(within(table).getByText(/Vias y Obras/i)).toBeInTheDocument();
    expect(within(table).getByText(/Alvaro Gomez/i)).toBeInTheDocument();
    expect(within(table).queryByText('Sin asignar')).not.toBeInTheDocument();
  });

  it('para rol OPERATOR oculta botones de campo (iniciar trabajo y resolver) mostrando únicamente triaje', async () => {
    authService.getUser.mockReturnValue({
      id: 20,
      fullName: 'Operador Municipal',
      email: 'operador@malaga.es',
      role: 'OPERATOR',
    });

    renderPanel();

    expect(await screen.findByText('Centro de Triaje y Operaciones Urbanas')).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: 'Validar incidencia #1' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Asignar departamentos a #2' })).toBeInTheDocument();

    // No debe mostrar Iniciar Trabajo ni Resolver a operadores
    expect(screen.queryByRole('button', { name: 'Iniciar trabajo en incidencia #3' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Resolver incidencia #4' })).not.toBeInTheDocument();
  });

  it('carga el catalogo de departamentos y muestra todos los selectores para roles internos', async () => {
    triageService.getDepartments.mockResolvedValue([
      { id: 'uuid-limpieza', name: 'Limpieza Urbana', description: 'Limpieza viaria' },
    ]);

    renderPanel();

    await screen.findByText('Centro de Triaje y Operaciones Urbanas');

    expect(screen.getByLabelText(/Distrito:/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/Prioridad:/i)).toBeInTheDocument();
    const departmentSelect = screen.getByLabelText(/Departamento:/i);
    expect(departmentSelect).toBeInTheDocument();

    await waitFor(() => {
      expect(triageService.getDepartments).toHaveBeenCalled();
      expect(departmentSelect).toContainElement(
        screen.getByRole('option', { name: 'Limpieza Urbana' })
      );
    });
  });

  it('envia los criterios de servidor en la consulta paginada tras el debounce', async () => {
    triageService.getDepartments.mockResolvedValue([
      { id: 'uuid-limpieza', name: 'Limpieza Urbana' },
    ]);
    incidentService.getIncidentsPage.mockResolvedValue(asPage(filterableIncidents));

    renderPanel();

    await screen.findByText('Bache en el Centro');

    fireEvent.change(screen.getByLabelText(/Distrito:/i), { target: { value: 'Centro' } });
    fireEvent.change(screen.getByLabelText(/Prioridad:/i), { target: { value: 'HIGH' } });
    const departmentSelect = screen.getByLabelText(/Departamento:/i);
    fireEvent.change(departmentSelect, { target: { value: 'uuid-limpieza' } });

    await waitFor(
      () => {
        expect(incidentService.getIncidentsPage).toHaveBeenLastCalledWith(
          expect.objectContaining({
            page: 0,
            size: PAGE_SIZE,
            district: 'Centro',
            priority: 'HIGH',
            departmentId: 'uuid-limpieza',
            unassignedDepartment: undefined,
          })
        );
      },
      { timeout: 3000 }
    );

    fireEvent.change(departmentSelect, { target: { value: 'unassigned' } });

    await waitFor(
      () => {
        expect(incidentService.getIncidentsPage).toHaveBeenLastCalledWith(
          expect.objectContaining({
            page: 0,
            size: PAGE_SIZE,
            district: 'Centro',
            priority: 'HIGH',
            departmentId: undefined,
            unassignedDepartment: true,
          })
        );
      },
      { timeout: 3000 }
    );
  });

  it('registra el fallo al cargar notificaciones sin silenciarlo y mantiene la vista operativa', async () => {
    const error = new Error('Notificaciones no disponibles');
    notificationService.getNotifications.mockRejectedValue(error);

    renderPanel();

    expect(await screen.findByText('Bache profundo en calzada')).toBeInTheDocument();

    await waitFor(() => {
      expect(logger.error).toHaveBeenCalledWith(
        expect.stringContaining('notificaciones'),
        expect.objectContaining({
          operation: 'getNotifications',
          error,
        })
      );
    });
  });

  it('registra en el logger el fallo al cargar el catalogo de departamentos', async () => {
    const error = new Error('Catalogo no disponible');
    triageService.getDepartments.mockRejectedValue(error);

    renderPanel();

    await waitFor(() => {
      expect(logger.error).toHaveBeenCalledWith(
        expect.stringContaining('departamentos'),
        expect.objectContaining({
          operation: 'getDepartments',
          error,
        })
      );
    });
  });

  it('registra en el logger el fallo al cargar una pagina filtrada', async () => {
    const error = new Error('Pagina no disponible');
    incidentService.getIncidentsPage
      .mockResolvedValueOnce(asPage(mockIncidents))
      .mockRejectedValueOnce(error);

    renderPanel();

    await screen.findByText('Bache profundo en calzada');
    fireEvent.change(screen.getByLabelText(/Distrito:/i), { target: { value: 'Centro' } });

    await waitFor(
      () => {
        expect(logger.error).toHaveBeenCalledWith(
          expect.stringContaining('pagina de incidencias'),
          expect.objectContaining({
            operation: 'getIncidentsPage',
            page: 0,
            error,
          })
        );
      },
      { timeout: 3000 }
    );
  });

  it('conserva los filtros activos al abrir y cerrar el modal de comentarios (RF-15)', async () => {
    incidentService.getIncidentsPage.mockResolvedValue(asPage(filterableIncidents));

    renderPanel();

    await screen.findByText('Bache en el Centro');

    const districtSelect = screen.getByLabelText(/Distrito:/i);
    fireEvent.change(districtSelect, { target: { value: 'Centro' } });
    expect(districtSelect).toHaveValue('Centro');

    fireEvent.click(
      await screen.findByRole('button', {
        name: 'Ver y redactar comentarios de la incidencia #11',
      })
    );
    expect(screen.getByText(/Muro de Comentarios — Incidencia #11/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Cerrar muro de comentarios' }));

    expect(screen.queryByText(/Muro de Comentarios — Incidencia #11/i)).not.toBeInTheDocument();
    expect(screen.getByLabelText(/Distrito:/i)).toHaveValue('Centro');
  });

  it('muestra el aviso de RF-14 cuando la pagina filtrada no devuelve resultados', async () => {
    incidentService.getIncidentsPage.mockImplementation(({ district }) =>
      Promise.resolve(asPage(district ? [] : filterableIncidents))
    );

    renderPanel();

    await screen.findByText('Bache en el Centro');

    fireEvent.change(screen.getByLabelText(/Distrito:/i), { target: { value: 'Centro' } });

    expect(
      await screen.findByText(/No se encontraron incidencias con los filtros aplicados/i)
    ).toBeInTheDocument();
  });

  it('muestra estado visual de carga y descarta respuestas de pagina desfasadas', async () => {
    let resolveFirst;
    let resolveSecond;
    const firstPromise = new Promise((resolve) => {
      resolveFirst = resolve;
    });
    const secondPromise = new Promise((resolve) => {
      resolveSecond = resolve;
    });

    incidentService.getIncidentsPage
      .mockResolvedValueOnce(asPage(filterableIncidents))
      .mockImplementationOnce(() => firstPromise)
      .mockImplementationOnce(() => secondPromise);

    renderPanel();

    await screen.findByText('Bache en el Centro');
    const districtSelect = screen.getByLabelText(/Distrito:/i);

    // Primer filtro: Centro
    fireEvent.change(districtSelect, { target: { value: 'Centro' } });
    expect(screen.getByText(/Buscando incidencias.../i)).toBeInTheDocument();

    await waitFor(() => {
      expect(incidentService.getIncidentsPage).toHaveBeenCalledTimes(2);
    });

    // Segundo filtro mientras la primera pagina está en curso: Este
    fireEvent.change(districtSelect, { target: { value: 'Este' } });
    expect(screen.getByText(/Buscando incidencias.../i)).toBeInTheDocument();

    await waitFor(() => {
      expect(incidentService.getIncidentsPage).toHaveBeenCalledTimes(3);
    });

    resolveSecond(asPage([filterableIncidents[1]]));
    await waitFor(() => {
      expect(screen.queryByText(/Buscando incidencias.../i)).not.toBeInTheDocument();
    });
    expect(screen.getByText('Farola fundida en el Este')).toBeInTheDocument();
    expect(screen.queryByText('Bache en el Centro')).not.toBeInTheDocument();

    // Llega tarde la respuesta del primer filtro y no debe reemplazar a la vigente
    resolveFirst(asPage([filterableIncidents[0]]));
    await waitFor(() => {
      expect(screen.queryByText('Bache en el Centro')).not.toBeInTheDocument();
    });
    expect(screen.getByText('Farola fundida en el Este')).toBeInTheDocument();
  });

  it('muestra diez filas por pagina, el total del servidor e indicadores accesibles', async () => {
    const allIncidents = Array.from({ length: 25 }, (_, index) => ({
      ...mockIncidents[0],
      id: 100 + index,
      title: `Incidencia de prueba ${100 + index}`,
    }));
    incidentService.getIncidentsPage.mockImplementation(({ page, size }) =>
      Promise.resolve(
        asPage(allIncidents.slice(page * size, (page + 1) * size), {
          page,
          size,
          totalElements: allIncidents.length,
        })
      )
    );

    const loading = renderPanel();

    expect(
      screen.getByText(/Cargando página 1 de 1 de incidencias/i).closest('[role="status"]')
    ).toHaveAttribute('aria-live', 'polite');

    expect(await screen.findByText('Incidencia de prueba 100')).toBeInTheDocument();
    expect(screen.getAllByRole('row')).toHaveLength(PAGE_SIZE + 1);
    expect(screen.queryByText('Incidencia de prueba 110')).not.toBeInTheDocument();
    expect(screen.getByText('25')).toBeInTheDocument();
    expect(loading.container.querySelectorAll('tbody tr')).toHaveLength(PAGE_SIZE);

    const indicator = screen.getByText('Página 1 de 3 · 25 resultados');
    expect(indicator).toHaveAttribute('aria-live', 'polite');
    expect(incidentService.getIncidentsPage).toHaveBeenCalledWith(
      expect.objectContaining({ page: 0, size: PAGE_SIZE })
    );
  });

  it('cambia de pagina sin descargar el catalogo completo', async () => {
    const allIncidents = Array.from({ length: 21 }, (_, index) => ({
      ...mockIncidents[0],
      id: 200 + index,
      title: `Incidencia paginada ${200 + index}`,
    }));
    incidentService.getIncidentsPage.mockImplementation(({ page, size }) =>
      Promise.resolve(
        asPage(allIncidents.slice(page * size, (page + 1) * size), {
          page,
          size,
          totalElements: allIncidents.length,
        })
      )
    );

    renderPanel();

    expect(await screen.findByText('Incidencia paginada 200')).toBeInTheDocument();
    const pagination = screen.getByRole('navigation', { name: 'Paginación de incidencias' });
    fireEvent.click(within(pagination).getByRole('button', { name: 'Página siguiente' }));

    expect(await screen.findByText('Incidencia paginada 210')).toBeInTheDocument();
    expect(screen.queryByText('Incidencia paginada 200')).not.toBeInTheDocument();
    expect(screen.getByText('Página 2 de 3 · 21 resultados')).toBeInTheDocument();
    expect(incidentService.getIncidentsPage).toHaveBeenLastCalledWith(
      expect.objectContaining({ page: 1, size: PAGE_SIZE })
    );

    fireEvent.click(within(pagination).getByRole('button', { name: 'Página anterior' }));

    expect(await screen.findByText('Incidencia paginada 200')).toBeInTheDocument();
    expect(incidentService.getIncidentsPage).toHaveBeenLastCalledWith(
      expect.objectContaining({ page: 0, size: PAGE_SIZE })
    );
    expect(incidentService.getAllIncidents).not.toHaveBeenCalled();
    expect(incidentService.searchIncidents).not.toHaveBeenCalled();
    for (const call of incidentService.getIncidentsPage.mock.calls) {
      expect(call[0].size).toBe(PAGE_SIZE);
    }
  });

  it('envia el rango de fechas al servidor y reinicia la pagina al filtrar', async () => {
    const allIncidents = Array.from({ length: 15 }, (_, index) => ({
      ...mockIncidents[0],
      id: 300 + index,
      title: `Incidencia fechada ${300 + index}`,
    }));
    incidentService.getIncidentsPage.mockImplementation(({ page, size }) =>
      Promise.resolve(
        asPage(allIncidents.slice(page * size, (page + 1) * size), {
          page,
          size,
          totalElements: allIncidents.length,
        })
      )
    );

    renderPanel();

    expect(await screen.findByText('Incidencia fechada 300')).toBeInTheDocument();
    fireEvent.click(
      within(screen.getByRole('navigation', { name: 'Paginación de incidencias' })).getByRole(
        'button',
        { name: 'Página siguiente' }
      )
    );
    expect(await screen.findByText('Incidencia fechada 310')).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText(/Desde:/i), {
      target: { value: '2026-11-01' },
    });
    fireEvent.change(screen.getByLabelText(/Hasta:/i), {
      target: { value: '2026-11-30' },
    });

    await waitFor(
      () => {
        expect(incidentService.getIncidentsPage).toHaveBeenLastCalledWith(
          expect.objectContaining({
            page: 0,
            size: PAGE_SIZE,
            start: '2026-11-01',
            end: '2026-11-30',
          })
        );
      },
      { timeout: 3000 }
    );
    expect(screen.getByText('Página 1 de 2 · 15 resultados')).toBeInTheDocument();
  });
});
