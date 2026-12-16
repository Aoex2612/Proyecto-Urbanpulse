/**
 * @fileoverview Pruebas de integración del enrutamiento principal en App.jsx.
 * Verifica la protección de rutas RBAC para /operator-panel permitiendo acceso
 * a OPERATOR, ADMIN y TECHNICIAN, y bloqueando el acceso a perfiles no autorizados.
 */

import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, act } from '@testing-library/react';
import App from './App';

let shouldSuspendMap = false;
let pendingMapResolve = null;

// Mocks de vistas hijas para aislar la validación de enrutamiento y guardas de seguridad
vi.mock('./pages/HomePage', () => ({
  default: () => <div data-testid="page-home">Vista HomePage</div>,
}));

vi.mock('./pages/OperatorPanelPage', () => ({
  default: () => <div data-testid="page-operator-panel">Vista OperatorPanelPage</div>,
}));

vi.mock('./pages/LoginPage', () => ({
  default: () => <div data-testid="page-login">Vista LoginPage</div>,
}));

vi.mock('./pages/RegisterPage', () => ({
  default: () => <div data-testid="page-register">Vista RegisterPage</div>,
}));

vi.mock('./pages/MapPage', () => ({
  default: () => {
    if (shouldSuspendMap) {
      throw new Promise((resolve) => {
        pendingMapResolve = resolve;
      });
    }
    return <div data-testid="page-map">Vista MapPage</div>;
  },
}));

vi.mock('./pages/MyIncidentsPage', () => ({
  default: () => <div data-testid="page-my-incidents">Vista MyIncidentsPage</div>,
}));

vi.mock('./pages/AnalyticsPage', () => ({
  default: () => <div data-testid="page-analytics">Vista AnalyticsPage</div>,
}));

describe('App — Enrutamiento y Protección RBAC', () => {
  beforeEach(() => {
    localStorage.clear();
    window.history.pushState({}, '', '/');
    shouldSuspendMap = false;
    pendingMapResolve = null;
  });

  it('permite acceder a /operator-panel cuando el usuario tiene rol TECHNICIAN', async () => {
    localStorage.setItem('token', 'valid-tech-token');
    localStorage.setItem('user', JSON.stringify({ id: 10, role: 'TECHNICIAN' }));
    window.history.pushState({}, '', '/operator-panel');

    render(<App />);

    expect(await screen.findByTestId('page-operator-panel')).toBeInTheDocument();
  });

  it('permite acceder a /operator-panel cuando el usuario tiene rol OPERATOR', async () => {
    localStorage.setItem('token', 'valid-operator-token');
    localStorage.setItem('user', JSON.stringify({ id: 20, role: 'OPERATOR' }));
    window.history.pushState({}, '', '/operator-panel');

    render(<App />);

    expect(await screen.findByTestId('page-operator-panel')).toBeInTheDocument();
  });

  it('permite acceder a /operator-panel cuando el usuario tiene rol ADMIN', async () => {
    localStorage.setItem('token', 'valid-admin-token');
    localStorage.setItem('user', JSON.stringify({ id: 30, role: 'ADMIN' }));
    window.history.pushState({}, '', '/operator-panel');

    render(<App />);

    expect(await screen.findByTestId('page-operator-panel')).toBeInTheDocument();
  });

  it('redirige a / cuando un usuario con rol CITIZEN intenta acceder a /operator-panel', async () => {
    localStorage.setItem('token', 'valid-citizen-token');
    localStorage.setItem('user', JSON.stringify({ id: 40, role: 'CITIZEN' }));
    window.history.pushState({}, '', '/operator-panel');

    render(<App />);

    expect(await screen.findByTestId('page-home')).toBeInTheDocument();
    expect(screen.queryByTestId('page-operator-panel')).not.toBeInTheDocument();
  });

  it('redirige a /login cuando un usuario no autenticado intenta acceder a /operator-panel', async () => {
    window.history.pushState({}, '', '/operator-panel');

    render(<App />);

    expect(await screen.findByTestId('page-login')).toBeInTheDocument();
    expect(screen.queryByTestId('page-operator-panel')).not.toBeInTheDocument();
  });

  // Tests de protección de ruta /analytics (RF-20, RF-21)
  it('permite acceder a /analytics cuando el usuario tiene rol ANALYST (RF-20)', async () => {
    localStorage.setItem('token', 'valid-analyst-token');
    localStorage.setItem('user', JSON.stringify({ id: 50, role: 'ANALYST' }));
    window.history.pushState({}, '', '/analytics');

    render(<App />);

    expect(await screen.findByTestId('page-analytics')).toBeInTheDocument();
  });

  it('permite acceder a /analytics cuando el usuario tiene rol ADMIN (RF-20)', async () => {
    localStorage.setItem('token', 'valid-admin-token');
    localStorage.setItem('user', JSON.stringify({ id: 51, role: 'ADMIN' }));
    window.history.pushState({}, '', '/analytics');

    render(<App />);

    expect(await screen.findByTestId('page-analytics')).toBeInTheDocument();
  });

  it('permite acceder a /analytics cuando el usuario tiene rol OPERATOR (RF-20)', async () => {
    localStorage.setItem('token', 'valid-operator-token');
    localStorage.setItem('user', JSON.stringify({ id: 52, role: 'OPERATOR' }));
    window.history.pushState({}, '', '/analytics');

    render(<App />);

    expect(await screen.findByTestId('page-analytics')).toBeInTheDocument();
  });

  it('deniega acceso y redirige a / cuando un usuario con rol CITIZEN intenta acceder a /analytics (RF-21)', async () => {
    localStorage.setItem('token', 'valid-citizen-token');
    localStorage.setItem('user', JSON.stringify({ id: 53, role: 'CITIZEN' }));
    window.history.pushState({}, '', '/analytics');

    render(<App />);

    expect(await screen.findByTestId('page-home')).toBeInTheDocument();
    expect(screen.queryByTestId('page-analytics')).not.toBeInTheDocument();
  });

  it('deniega acceso y redirige a / cuando un usuario con rol TECHNICIAN intenta acceder a /analytics (RF-21)', async () => {
    localStorage.setItem('token', 'valid-tech-token');
    localStorage.setItem('user', JSON.stringify({ id: 54, role: 'TECHNICIAN' }));
    window.history.pushState({}, '', '/analytics');

    render(<App />);

    expect(await screen.findByTestId('page-home')).toBeInTheDocument();
    expect(screen.queryByTestId('page-analytics')).not.toBeInTheDocument();
  });

  it('redirige a /login cuando un usuario no autenticado intenta acceder a /analytics (RF-21)', async () => {
    window.history.pushState({}, '', '/analytics');

    render(<App />);

    expect(await screen.findByTestId('page-login')).toBeInTheDocument();
    expect(screen.queryByTestId('page-analytics')).not.toBeInTheDocument();
  });

  it('muestra el fallback accesible mientras carga una ruta diferida y luego renderiza la vista', async () => {
    localStorage.setItem('token', 'valid-citizen-token');
    localStorage.setItem('user', JSON.stringify({ id: 60, role: 'CITIZEN' }));
    window.history.pushState({}, '', '/map');
    shouldSuspendMap = true;

    render(<App />);

    const fallback = await screen.findByRole('status');
    expect(fallback).toHaveAttribute('aria-live', 'polite');
    expect(fallback).toHaveTextContent('Cargando vista...');
    expect(fallback).toHaveClass('route-loading');

    await act(async () => {
      shouldSuspendMap = false;
      pendingMapResolve?.();
    });

    expect(await screen.findByTestId('page-map')).toBeInTheDocument();
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });
});
