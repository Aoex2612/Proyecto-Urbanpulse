/**
 * @fileoverview Pruebas unitarias para el componente Navbar de UrbanPulse (RF-19, Feature 016 RF-1, RF-4).
 * Verifica la visualización del enlace "Dashboard Operativo" (/operational-dashboard) para OPERATOR, ADMIN
 * y TECHNICIAN, y la del enlace "Analítica" (/analytics) exclusivamente para ANALYST, ADMIN y OPERATOR,
 * ocultándose para CITIZEN y TECHNICIAN.
 */

import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import Navbar from './Navbar';
import authService from '../services/authService';

vi.mock('../services/authService', () => ({
  default: {
    getUser: vi.fn(),
    hasAnyRole: vi.fn(),
    logout: vi.fn(),
  },
}));

describe('Navbar — Navegación Global y Enlace de Analítica (RF-19)', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  const renderNavbar = (initialEntries = ['/']) =>
    render(
      <MemoryRouter initialEntries={initialEntries}>
        <Navbar />
      </MemoryRouter>
    );

  it('renderiza enlaces comunes para todos los usuarios autenticados', () => {
    authService.getUser.mockReturnValue({ id: 1, role: 'CITIZEN' });
    authService.hasAnyRole.mockReturnValue(false);

    renderNavbar();

    expect(screen.getByText('UrbanPulse')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Inicio' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Mapa' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Mis Incidencias' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Cerrar sesión/i })).toBeInTheDocument();
  });

  it('muestra el enlace "Analítica" hacia /analytics y oculta "Dashboard Operativo" para rol ANALYST (RF-19, RF-1)', () => {
    authService.getUser.mockReturnValue({ id: 2, role: 'ANALYST' });
    authService.hasAnyRole.mockImplementation((roles) => roles.includes('ANALYST'));

    renderNavbar();

    const analyticsLink = screen.getByRole('link', { name: 'Analítica' });
    expect(analyticsLink).toBeInTheDocument();
    expect(analyticsLink).toHaveAttribute('href', '/analytics');
    expect(screen.queryByRole('link', { name: 'Dashboard Operativo' })).not.toBeInTheDocument();
  });

  it('muestra los enlaces "Analítica" y "Dashboard Operativo" para rol ADMIN (RF-19, RF-1)', () => {
    authService.getUser.mockReturnValue({ id: 3, role: 'ADMIN' });
    authService.hasAnyRole.mockImplementation((roles) => roles.includes('ADMIN'));

    renderNavbar();

    const analyticsLink = screen.getByRole('link', { name: 'Analítica' });
    expect(analyticsLink).toBeInTheDocument();
    expect(analyticsLink).toHaveAttribute('href', '/analytics');
    const opDashLink = screen.getByRole('link', { name: 'Dashboard Operativo' });
    expect(opDashLink).toBeInTheDocument();
    expect(opDashLink).toHaveAttribute('href', '/operational-dashboard');
    expect(screen.getByRole('link', { name: 'Panel de Operador' })).toBeInTheDocument();
  });

  it('muestra los enlaces "Analítica" y "Dashboard Operativo" para rol OPERATOR (RF-19, RF-1)', () => {
    authService.getUser.mockReturnValue({ id: 4, role: 'OPERATOR' });
    authService.hasAnyRole.mockImplementation((roles) => roles.includes('OPERATOR'));

    renderNavbar();

    const analyticsLink = screen.getByRole('link', { name: 'Analítica' });
    expect(analyticsLink).toBeInTheDocument();
    expect(analyticsLink).toHaveAttribute('href', '/analytics');
    const opDashLink = screen.getByRole('link', { name: 'Dashboard Operativo' });
    expect(opDashLink).toBeInTheDocument();
    expect(opDashLink).toHaveAttribute('href', '/operational-dashboard');
    expect(screen.getByRole('link', { name: 'Panel de Operador' })).toBeInTheDocument();
  });

  it('oculta los enlaces "Analítica" y "Dashboard Operativo" para rol CITIZEN (RF-19, RF-1)', () => {
    authService.getUser.mockReturnValue({ id: 5, role: 'CITIZEN' });
    authService.hasAnyRole.mockReturnValue(false);

    renderNavbar();

    expect(screen.queryByRole('link', { name: 'Analítica' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Dashboard Operativo' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Panel de Operador' })).not.toBeInTheDocument();
  });

  it('oculta el enlace "Analítica" para rol TECHNICIAN y muestra "Dashboard Operativo" y "Mis Asignaciones" (RF-4, RF-1)', () => {
    authService.getUser.mockReturnValue({ id: 6, role: 'TECHNICIAN' });
    authService.hasAnyRole.mockImplementation((roles) => roles.includes('TECHNICIAN'));

    renderNavbar();

    expect(screen.queryByRole('link', { name: 'Analítica' })).not.toBeInTheDocument();
    const opDashLink = screen.getByRole('link', { name: 'Dashboard Operativo' });
    expect(opDashLink).toBeInTheDocument();
    expect(opDashLink).toHaveAttribute('href', '/operational-dashboard');
    expect(screen.getByRole('link', { name: 'Mis Asignaciones' })).toBeInTheDocument();
  });

  it('muestra el enlace "Auditoría" hacia /audit para rol AUDITOR', () => {
    authService.getUser.mockReturnValue({ id: 7, role: 'AUDITOR' });
    authService.hasAnyRole.mockImplementation((roles) => roles.includes('AUDITOR'));

    renderNavbar();

    const auditLink = screen.getByRole('link', { name: 'Auditoría' });
    expect(auditLink).toBeInTheDocument();
    expect(auditLink).toHaveAttribute('href', '/audit');
    expect(screen.queryByRole('link', { name: 'Analítica' })).not.toBeInTheDocument();
  });

  it('muestra el enlace "Auditoría" hacia /audit para rol ADMIN', () => {
    authService.getUser.mockReturnValue({ id: 8, role: 'ADMIN' });
    authService.hasAnyRole.mockImplementation((roles) => roles.includes('ADMIN'));

    renderNavbar();

    const auditLink = screen.getByRole('link', { name: 'Auditoría' });
    expect(auditLink).toBeInTheDocument();
    expect(auditLink).toHaveAttribute('href', '/audit');
  });

  it('oculta el enlace "Auditoría" para roles sin acceso (CITIZEN, OPERATOR, ANALYST, TECHNICIAN)', () => {
    const rolesWithoutAuditAccess = ['CITIZEN', 'OPERATOR', 'ANALYST', 'TECHNICIAN'];

    rolesWithoutAuditAccess.forEach((role) => {
      authService.getUser.mockReturnValue({ id: 9, role });
      authService.hasAnyRole.mockImplementation((required) => required.includes(role));

      const { unmount } = renderNavbar();
      expect(screen.queryByRole('link', { name: 'Auditoría' })).not.toBeInTheDocument();
      unmount();
    });
  });

  it('invoca authService.logout al hacer clic en Cerrar sesión', () => {
    authService.getUser.mockReturnValue({ id: 1, role: 'CITIZEN' });
    authService.hasAnyRole.mockReturnValue(false);

    renderNavbar();

    const logoutBtn = screen.getByRole('button', { name: /Cerrar sesión/i });
    fireEvent.click(logoutBtn);

    expect(authService.logout).toHaveBeenCalledTimes(1);
  });

  it('marca el enlace de la sección activa con aria-current="page"', () => {
    authService.getUser.mockReturnValue({ id: 1, role: 'CITIZEN' });
    authService.hasAnyRole.mockReturnValue(false);

    renderNavbar(['/map']);

    expect(screen.getByRole('link', { name: 'Mapa' })).toHaveAttribute('aria-current', 'page');
    expect(screen.getByRole('link', { name: 'Inicio' })).not.toHaveAttribute('aria-current');
    expect(screen.getByRole('link', { name: 'Mis Incidencias' })).not.toHaveAttribute('aria-current');
  });

  it('alterna el menú móvil con aria-expanded y aria-controls="navbar-main-menu"', () => {
    authService.getUser.mockReturnValue({ id: 1, role: 'CITIZEN' });
    authService.hasAnyRole.mockReturnValue(false);

    renderNavbar();

    const toggleBtn = screen.getByRole('button', { name: /Abrir menú de navegación/i });
    expect(toggleBtn).toHaveAttribute('aria-expanded', 'false');
    expect(toggleBtn).toHaveAttribute('aria-controls', 'navbar-main-menu');

    fireEvent.click(toggleBtn);
    expect(toggleBtn).toHaveAttribute('aria-expanded', 'true');
    expect(document.getElementById('navbar-main-menu')).toHaveClass('is-open');

    fireEvent.click(toggleBtn);
    expect(toggleBtn).toHaveAttribute('aria-expanded', 'false');
    expect(document.getElementById('navbar-main-menu')).not.toHaveClass('is-open');
  });

  it('cierra el menú móvil al pulsar Escape y devuelve el foco al botón', () => {
    authService.getUser.mockReturnValue({ id: 1, role: 'CITIZEN' });
    authService.hasAnyRole.mockReturnValue(false);

    renderNavbar();

    const toggleBtn = screen.getByRole('button', { name: /Abrir menú de navegación/i });
    fireEvent.click(toggleBtn);
    expect(toggleBtn).toHaveAttribute('aria-expanded', 'true');

    fireEvent.keyDown(document, { key: 'Escape' });

    expect(toggleBtn).toHaveAttribute('aria-expanded', 'false');
    expect(toggleBtn).toHaveFocus();
  });
});
