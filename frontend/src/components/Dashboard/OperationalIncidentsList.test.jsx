import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import OperationalIncidentsList from './OperationalIncidentsList';

describe('OperationalIncidentsList', () => {
  const mockIncidents = [
    {
      publicId: 'inc-1',
      title: 'Farola fundida en Alameda Principal',
      status: 'REPORTED',
      priority: 'HIGH',
      category: 'Alumbrado',
      district: 'Centro',
      createdAt: '2026-10-15T10:30:00Z',
    },
    {
      publicId: 'inc-2',
      title: 'Bache profundo en calzada',
      status: 'IN_PROGRESS',
      priority: 'CRITICAL',
      category: 'Vías Públicas',
      district: '',
      createdAt: '2026-10-14T08:15:00Z',
    },
  ];

  it('renderiza las incidencias con badges localizados, categoría, distrito (o "Sin distrito") y fecha', () => {
    render(
      <OperationalIncidentsList
        incidents={mockIncidents}
        page={0}
        totalPages={3}
        totalElements={25}
      />
    );

    expect(screen.getByText('Farola fundida en Alameda Principal')).toBeInTheDocument();
    expect(screen.getByText('Reportada')).toBeInTheDocument();
    expect(screen.getByText('Alta')).toBeInTheDocument();
    expect(screen.getByText('Alumbrado')).toBeInTheDocument();
    expect(screen.getByText('Centro')).toBeInTheDocument();

    expect(screen.getByText('Bache profundo en calzada')).toBeInTheDocument();
    expect(screen.getByText('En progreso')).toBeInTheDocument();
    expect(screen.getByText('Crítica')).toBeInTheDocument();
    expect(screen.getByText('Vías Públicas')).toBeInTheDocument();
    expect(screen.getByText('Sin distrito')).toBeInTheDocument();

    expect(screen.getByText('Página 1 de 3 (25 incidencias)')).toBeInTheDocument();
  });

  it('invoca onSelectIncident al hacer clic y mediante teclado sobre una incidencia', () => {
    const onSelectIncident = vi.fn();

    render(
      <OperationalIncidentsList
        incidents={mockIncidents}
        page={0}
        totalPages={1}
        totalElements={2}
        onSelectIncident={onSelectIncident}
      />
    );

    const firstButton = screen.getByRole('button', {
      name: /Ver detalle de Farola fundida en Alameda Principal/i,
    });
    expect(firstButton.tagName).toBe('BUTTON');
    expect(firstButton).toHaveAttribute('type', 'button');

    fireEvent.click(firstButton);
    expect(onSelectIncident).toHaveBeenCalledTimes(1);
    expect(onSelectIncident).toHaveBeenCalledWith(mockIncidents[0]);

    const secondButton = screen.getByRole('button', {
      name: /Ver detalle de Bache profundo en calzada/i,
    });
    secondButton.focus();
    expect(secondButton).toHaveFocus();
    fireEvent.click(secondButton);
    expect(onSelectIncident).toHaveBeenCalledTimes(2);
    expect(onSelectIncident).toHaveBeenLastCalledWith(mockIncidents[1]);
  });

  it('gestiona correctamente los botones de paginación y sus estados deshabilitados', () => {
    const onPageChange = vi.fn();
    const { rerender } = render(
      <OperationalIncidentsList
        incidents={mockIncidents}
        page={0}
        totalPages={3}
        totalElements={25}
        onPageChange={onPageChange}
      />
    );

    const prevBtn = screen.getByRole('button', { name: 'Página anterior' });
    const nextBtn = screen.getByRole('button', { name: 'Página siguiente' });

    expect(prevBtn).toBeDisabled();
    expect(nextBtn).toBeEnabled();

    fireEvent.click(nextBtn);
    expect(onPageChange).toHaveBeenCalledWith(1);

    rerender(
      <OperationalIncidentsList
        incidents={mockIncidents}
        page={2}
        totalPages={3}
        totalElements={25}
        onPageChange={onPageChange}
      />
    );

    expect(prevBtn).toBeEnabled();
    expect(nextBtn).toBeDisabled();

    fireEvent.click(prevBtn);
    expect(onPageChange).toHaveBeenCalledWith(1);
  });

  it('deshabilita la paginación y marca aria-busy cuando loading es true', () => {
    render(
      <OperationalIncidentsList
        incidents={mockIncidents}
        page={1}
        totalPages={3}
        totalElements={25}
        loading={true}
      />
    );

    const section = screen.getByRole('region', { name: 'Listado operativo de incidencias' });
    expect(section).toHaveAttribute('aria-busy', 'true');
    expect(screen.getByRole('button', { name: 'Página anterior' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Página siguiente' })).toBeDisabled();
  });

  it('muestra el estado vacío explícito cuando no hay incidencias y loading es false', () => {
    render(
      <OperationalIncidentsList
        incidents={[]}
        page={0}
        totalPages={0}
        totalElements={0}
        loading={false}
        emptyMessage="No tienes incidencias asignadas actualmente."
      />
    );

    expect(screen.getByText('No tienes incidencias asignadas actualmente.')).toBeInTheDocument();
    expect(screen.getByText('Página 1 de 1 (0 incidencias)')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Página anterior' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Página siguiente' })).toBeDisabled();
  });
});
