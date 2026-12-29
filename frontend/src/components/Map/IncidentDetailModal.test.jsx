import { describe, it, expect, vi, beforeEach } from 'vitest'
import { render, screen, fireEvent, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import IncidentDetailModal from './IncidentDetailModal'
import incidentService from '../../services/incidentService'
import authService from '../../services/authService'
import triageService from '../../services/triageService'
import logger from '../../utils/logger'

vi.mock('../../services/incidentService', () => ({
  default: {
    getIncidentAttachments: vi.fn(),
    getIncidentHistory: vi.fn(),
    getIncidentExternalContext: vi.fn(),
    getIncidentReports: vi.fn(),
    confirmIncidentReport: vi.fn(),
    unlinkIncidentReport: vi.fn(),
  },
}))

vi.mock('../../services/authService', () => ({
  default: {
    getCurrentUser: vi.fn(),
    getUser: vi.fn(),
  },
}))

vi.mock('../../services/triageService', () => ({
  default: {
    getIncidentComments: vi.fn(),
    addIncidentComment: vi.fn(),
    updateIncidentComment: vi.fn(),
  },
}))

vi.mock('../../utils/logger', () => ({
  default: {
    error: vi.fn(),
    warn: vi.fn(),
    info: vi.fn(),
  },
}))

describe('IncidentDetailModal', () => {
  const mockIncident = {
    id: 42,
    title: 'Farola con cables expuestos',
    description: 'En el cruce de calle Larios con Alameda.',
    category: 'Alumbrado',
    status: 'REPORTED',
    priority: 'HIGH',
    latitude: 36.7213,
    longitude: -4.4214,
    createdAt: '2026-10-31T09:00:00Z',
    updatedAt: '2026-10-31T09:30:00Z',
    address: 'Calle Larios, 10',
    district: 'Centro',
    citizenName: 'Juan Pérez',
  }

  beforeEach(() => {
    vi.clearAllMocks()
    HTMLDialogElement.prototype.showModal = vi.fn(function () {
      this.open = true
    })
    HTMLDialogElement.prototype.close = vi.fn(function () {
      this.open = false
    })
    incidentService.getIncidentAttachments.mockResolvedValue([])
    incidentService.getIncidentHistory.mockResolvedValue([])
    incidentService.getIncidentExternalContext.mockResolvedValue(null)
    incidentService.getIncidentReports.mockResolvedValue({
      content: [],
      totalElements: 0,
      totalPages: 1,
      page: 0,
      size: 5,
    })
    triageService.getIncidentComments.mockResolvedValue([])
    authService.getCurrentUser.mockReturnValue({ role: 'CITIZEN' })
  })

  it('no renderiza nada si isOpen es falso o la incidencia es nula', () => {
    const { container: container1 } = render(
      <IncidentDetailModal isOpen={false} incident={mockIncident} />
    )
    expect(container1.firstChild).toBeNull()

    const { container: container2 } = render(
      <IncidentDetailModal isOpen={true} incident={null} />
    )
    expect(container2.firstChild).toBeNull()
  })

  it('registra el fallo al recuperar adjuntos con contexto de incidencia', async () => {
    const attachmentsError = new Error('Servicio no disponible')
    incidentService.getIncidentAttachments.mockRejectedValueOnce(attachmentsError)

    render(<IncidentDetailModal isOpen={true} incident={mockIncident} />)

    await waitFor(() => {
      expect(logger.error).toHaveBeenCalledWith(
        'Error al recuperar adjuntos de la incidencia',
        {
          operation: 'getIncidentAttachments',
          incidentId: 42,
          error: attachmentsError,
        }
      )
    })
  })

  it('muestra la información y metadatos básicos de la incidencia', async () => {
    render(<IncidentDetailModal isOpen={true} incident={mockIncident} />)

    await waitFor(() => {
      expect(screen.getByText('Farola con cables expuestos')).toBeInTheDocument()
    })
    expect(screen.getByText('En el cruce de calle Larios con Alameda.')).toBeInTheDocument()
    expect(screen.getByText('Alumbrado')).toBeInTheDocument()
    expect(screen.getByText('Calle Larios, 10')).toBeInTheDocument()
    expect(screen.getByText('Juan Pérez')).toBeInTheDocument()
  })

  it('no muestra el historial de auditoría si el usuario tiene rol CITIZEN (RBAC)', async () => {
    render(
      <IncidentDetailModal
        isOpen={true}
        incident={mockIncident}
        currentUser={{ role: 'CITIZEN' }}
      />
    )

    await waitFor(() => {
      expect(screen.getByText('Farola con cables expuestos')).toBeInTheDocument()
    })
    expect(screen.queryByText(/Historial de Auditoría/i)).not.toBeInTheDocument()
    expect(incidentService.getIncidentHistory).not.toHaveBeenCalled()
  })

  it('muestra el historial de auditoría y consulta el servicio si el usuario es ADMIN (RBAC)', async () => {
    render(
      <IncidentDetailModal
        isOpen={true}
        incident={mockIncident}
        currentUser={{ role: 'ADMIN' }}
      />
    )

    await waitFor(() => {
      expect(screen.getByText(/Historial de Auditoría/i)).toBeInTheDocument()
    })
    expect(screen.getByText('Vista Administrador')).toBeInTheDocument()
    expect(incidentService.getIncidentHistory).toHaveBeenCalledWith(42)
  })

  it('integra el muro de comentarios consultando los comentarios de la incidencia', async () => {
    triageService.getIncidentComments.mockResolvedValueOnce([
      {
        id: 1,
        authorName: 'Técnico Manuel',
        authorRole: 'TECHNICIAN',
        comment: 'Aviso público de inspección técnica en curso',
        isInternal: false,
        createdAt: '2026-10-31T10:00:00Z',
      },
    ])

    render(
      <IncidentDetailModal
        isOpen={true}
        incident={mockIncident}
        currentUser={{ role: 'CITIZEN' }}
      />
    )

    await waitFor(() => {
      expect(screen.getByText(/Comentarios y Actuaciones/i)).toBeInTheDocument()
    })

    expect(triageService.getIncidentComments).toHaveBeenCalledWith(42)
    await waitFor(() => {
      expect(screen.getByText('Aviso público de inspección técnica en curso')).toBeInTheDocument()
    })
  })

  it('carga y muestra el contexto externo de la incidencia', async () => {
    incidentService.getIncidentExternalContext.mockResolvedValueOnce({
      weather: { temperature: 21.4, precipitation: 0, windSpeed: 10 },
      emt: { stops: [] },
      district: 'Centro',
      neighborhood: 'La Alameda',
    })

    render(
      <IncidentDetailModal
        isOpen={true}
        incident={mockIncident}
        currentUser={{ role: 'CITIZEN' }}
      />
    )

    await waitFor(() => {
      expect(incidentService.getIncidentExternalContext).toHaveBeenCalledWith(42)
    })
    expect(await screen.findByText(/Entorno y Transporte Público/i)).toBeInTheDocument()
    expect(screen.getByText('21.4 °C')).toBeInTheDocument()
  })

  it('degrada silenciosamente el contexto externo ante un error de red', async () => {
    incidentService.getIncidentExternalContext.mockRejectedValueOnce(new Error('Network Error'))

    render(
      <IncidentDetailModal
        isOpen={true}
        incident={mockIncident}
        currentUser={{ role: 'CITIZEN' }}
      />
    )

    expect(await screen.findByText(/Sin datos de EMT disponibles/i)).toBeInTheDocument()
    expect(screen.getByText(/Sin datos meteorológicos disponibles/i)).toBeInTheDocument()
  })

  it('llama a la función onClose al hacer clic en el botón de cerrar', async () => {
    const handleClose = vi.fn()

    render(
      <IncidentDetailModal
        isOpen={true}
        incident={mockIncident}
        onClose={handleClose}
      />
    )

    await waitFor(() => {
      expect(screen.getByRole('button', { name: /Cerrar modal de detalle/i })).toBeInTheDocument()
    })

    const closeBtn = screen.getByRole('button', { name: /Cerrar modal de detalle/i })
    fireEvent.click(closeBtn)

    expect(handleClose).toHaveBeenCalledTimes(1)
  })

  it('llama a onClose al pulsar la tecla Escape', async () => {
    const handleClose = vi.fn()

    render(
      <IncidentDetailModal
        isOpen={true}
        incident={mockIncident}
        onClose={handleClose}
      />
    )

    await waitFor(() => {
      expect(screen.getByText('Farola con cables expuestos')).toBeInTheDocument()
    })

    const dialog = screen.getByRole('dialog')
    fireEvent(dialog, new Event('cancel', { bubbles: false, cancelable: true }))

    expect(handleClose).toHaveBeenCalledTimes(1)
  })

  it('muestra el contador de reportes ciudadanos consolidados', async () => {
    render(
      <IncidentDetailModal
        isOpen={true}
        incident={{ ...mockIncident, reportCount: 3 }}
        currentUser={{ role: 'CITIZEN' }}
      />
    )

    const reportCountLabel = await screen.findByText('Reportes Ciudadanos')
    expect(reportCountLabel.parentElement.textContent).toContain('3')
  })

  it('muestra unicamente el reporte propio del ciudadano sin consultar adjuntos ajenos', async () => {
    const citizenReport = {
      id: 'report-propio',
      description: 'Mi aviso personal sobre la farola.',
      address: 'Calle Larios, 10',
      createdAt: '2026-10-31T09:00:00Z',
      attachments: [
        { id: 'att-1', fileName: 'foto-propia.jpg', fileUrl: '/files/foto-propia.jpg' },
      ],
    }

    render(
      <IncidentDetailModal
        isOpen={true}
        incident={mockIncident}
        citizenReport={citizenReport}
        currentUser={{ role: 'CITIZEN' }}
      />
    )

    await waitFor(() => {
      expect(screen.getByText('Mi Reporte')).toBeInTheDocument()
    })
    expect(screen.getByText('Mi aviso personal sobre la farola.')).toBeInTheDocument()
    expect(screen.getByText('Fotografías Adjuntas (1)')).toBeInTheDocument()
    expect(screen.queryByText(/Reportes Ciudadanos Vinculados/i)).not.toBeInTheDocument()
    expect(incidentService.getIncidentAttachments).not.toHaveBeenCalled()
  })

  it('muestra la seccion de reportes vinculados para un usuario OPERATOR', async () => {
    incidentService.getIncidentReports.mockResolvedValueOnce({
      content: [
        {
          id: 'report-1',
          reporterName: 'Otro Ciudadano',
          reviewStatus: 'CONFIRMED',
          description: 'Aviso consolidado en la incidencia.',
          latitude: 36.7213,
          longitude: -4.4214,
          address: 'Calle Larios, 10',
          createdAt: '2026-10-31T09:10:00Z',
          attachments: [],
        },
      ],
      totalElements: 1,
      totalPages: 1,
      page: 0,
      size: 5,
    })

    render(
      <IncidentDetailModal
        isOpen={true}
        incident={mockIncident}
        currentUser={{ role: 'OPERATOR' }}
      />
    )

    await waitFor(() => {
      expect(screen.getByText(/Reportes Ciudadanos Vinculados \(1\)/i)).toBeInTheDocument()
    })
    expect(screen.getByText('Otro Ciudadano')).toBeInTheDocument()
    expect(incidentService.getIncidentReports).toHaveBeenCalledWith(42, { page: 0, size: 5 })
  })

  it('cierra el modal al hacer clic en el backdrop y no al pulsar dentro del contenido', async () => {
    const handleClose = vi.fn()

    render(
      <IncidentDetailModal
        isOpen={true}
        incident={mockIncident}
        currentUser={{ role: 'CITIZEN' }}
        onClose={handleClose}
      />
    )

    await waitFor(() => {
      expect(incidentService.getIncidentAttachments).toHaveBeenCalled()
    })

    const dialog = screen.getByRole('dialog')
    fireEvent.click(dialog.querySelector('.modal-header'))
    expect(handleClose).not.toHaveBeenCalled()

    fireEvent.click(dialog)
    expect(handleClose).toHaveBeenCalledTimes(1)
  })

  it('en modo readOnly oculta acciones mutables de activos, reportes y comentarios preservando el contexto externo', async () => {
    const incidentWithAssets = {
      ...mockIncident,
      urbanAssets: [
        {
          assetId: 100,
          assetCode: 'LUM-100',
          type: 'FAROLA',
          name: 'Farola Larios',
          distanceMeters: 12,
          confidenceScore: 0.9,
          isConfirmed: false,
        },
      ],
    }

    incidentService.getIncidentReports.mockResolvedValueOnce({
      content: [
        {
          id: 'report-1',
          reporterName: 'Ciudadano Uno',
          reviewStatus: 'PENDING',
          description: 'Reporte pendiente de revisión.',
          latitude: 36.7213,
          longitude: -4.4214,
          createdAt: '2026-10-31T09:10:00Z',
          attachments: [],
        },
      ],
      totalElements: 1,
      totalPages: 1,
      page: 0,
      size: 5,
    })
    triageService.getIncidentComments.mockResolvedValueOnce([
      {
        id: 1,
        authorId: 99,
        authorName: 'Carlos Operador',
        authorRole: 'OPERATOR',
        comment: 'Comentario de seguimiento',
        isInternal: false,
        createdAt: '2026-10-31T10:00:00Z',
      },
    ])
    incidentService.getIncidentExternalContext.mockResolvedValueOnce({
      weather: { temperature: 22.5, precipitation: 0, windSpeed: 8 },
      emt: { stops: [] },
      district: 'Centro',
      neighborhood: 'La Alameda',
    })

    render(
      <IncidentDetailModal
        isOpen={true}
        incident={incidentWithAssets}
        currentUser={{ id: 99, role: 'OPERATOR' }}
        readOnly={true}
      />
    )

    expect(await screen.findByText('Farola Larios')).toBeInTheDocument()
    expect(await screen.findByText('Ciudadano Uno')).toBeInTheDocument()
    expect(await screen.findByText('Comentario de seguimiento')).toBeInTheDocument()
    expect(await screen.findByText('22.5 °C')).toBeInTheDocument()

    expect(screen.queryByRole('button', { name: /Confirmar/i })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Desvincular/i })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Publicar comentario/i })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Editar/i })).not.toBeInTheDocument()
    expect(screen.queryByLabelText(/Añadir Comentario o Nota Operativa/i)).not.toBeInTheDocument()
  })

  it('renderiza managementLink en el pie del modal cuando se proporciona', async () => {
    render(
      <MemoryRouter>
        <IncidentDetailModal
          isOpen={true}
          incident={mockIncident}
          currentUser={{ role: 'OPERATOR' }}
          readOnly={true}
          managementLink={{ to: '/operator-panel', label: 'Ir al Panel de Operador' }}
        />
      </MemoryRouter>
    )

    const link = await screen.findByRole('link', { name: 'Ir al Panel de Operador' })
    expect(link).toHaveAttribute('href', '/operator-panel')
    expect(screen.getByRole('button', { name: 'Cerrar' })).toBeInTheDocument()
  })
})
