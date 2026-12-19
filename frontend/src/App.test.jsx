/**
 * @fileoverview Pruebas de integración del enrutamiento principal en App.jsx.
 * Verifica la protección de rutas RBAC para /operator-panel, /operational-dashboard y /analytics
 * permitiendo acceso a los roles autorizados y bloqueando el acceso a perfiles no autorizados.
 */

import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, act } from '@testing-library/react';
import App from './App';

let shouldSuspendMap = false;
let pendingMapResolve = null;

// Mocks de vistas hijas para aislar la validación de enrutamiento y guardas de seguridad
vi.mock('./pages/HomePage', async () => {
  const { useLocation } = await import('react-router-dom');
  function MockHomePage() {
    const location = useLocation();
    return (
      <div data-testid="page-home">
        Vista HomePage
        {location.state?.accessDenied && (
          <span role="alert">{location.state.message}</span>
        )}
      </div>
    );
  }
  return { default: MockHomePage };
});

vi.mock('./pages/OperatorPanelPage', () => ({
  default: () => <div data-testid="page-operator-panel">Vista OperatorPanelPage</div>,
}));

vi.mock('./pages/OperationalDashboardPage', () => ({
  default: () => <div data-testid="page-operational-dashboard">Vista OperationalDashboardPage</div>,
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

  // Tests de protección de ruta /operational-dashboard (RF-1, RF-2, RF-3)
  it('permite acceder a /operational-dashboard cuando el usuario tiene rol OPERATOR (RF-1)', async () => {
    localStorage.setItem('token', 'valid-operator-token');
    localStorage.setItem('user', JSON.stringify({ id: 70, role: 'OPERATOR' }));
    window.history.pushState({}, '', '/operational-dashboard');

    render(<App />);

    expect(await screen.findByTestId('page-operational-dashboard')).toBeInTheDocument();
  });

  it('permite acceder a /operational-dashboard cuando el usuario tiene rol ADMIN (RF-1)', async () => {
    localStorage.setItem('token', 'valid-admin-token');
    localStorage.setItem('user', JSON.stringify({ id: 71, role: 'ADMIN' }));
    window.history.pushState({}, '', '/operational-dashboard');

    render(<App />);

    expect(await screen.findByTestId('page-operational-dashboard')).toBeInTheDocument();
  });

  it('permite acceder a /operational-dashboard cuando el usuario tiene rol TECHNICIAN (RF-1)', async () => {
    localStorage.setItem('token', 'valid-tech-token');
    localStorage.setItem('user', JSON.stringify({ id: 72, role: 'TECHNICIAN' }));
    window.history.pushState({}, '', '/operational-dashboard');

    render(<App />);

    expect(await screen.findByTestId('page-operational-dashboard')).toBeInTheDocument();
  });

  it('redirige a /login cuando un usuario no autenticado intenta acceder a /operational-dashboard (RF-2)', async () => {
    window.history.pushState({}, '', '/operational-dashboard');

    render(<App />);

    expect(await screen.findByTestId('page-login')).toBeInTheDocument();
    expect(screen.queryByTestId('page-operational-dashboard')).not.toBeInTheDocument();
  });

  it('deniega acceso con aviso explícito y redirige a / cuando CITIZEN intenta acceder a /operational-dashboard (RF-3)', async () => {
    localStorage.setItem('token', 'valid-citizen-token');
    localStorage.setItem('user', JSON.stringify({ id: 73, role: 'CITIZEN' }));
    window.history.pushState({}, '', '/operational-dashboard');

    render(<App />);

    expect(await screen.findByTestId('page-home')).toBeInTheDocument();
    expect(screen.getByRole('alert')).toHaveTextContent(
      'Acceso denegado: no dispones de permisos de operador, técnico o administrador'
    );
    expect(screen.queryByTestId('page-operational-dashboard')).not.toBeInTheDocument();
  });

  it('deniega acceso con aviso explícito y redirige a / cuando ANALYST intenta acceder a /operational-dashboard (RF-3)', async () => {
    localStorage.setItem('token', 'valid-analyst-token');
    localStorage.setItem('user', JSON.stringify({ id: 74, role: 'ANALYST' }));
    window.history.pushState({}, '', '/operational-dashboard');

    render(<App />);

    expect(await screen.findByTestId('page-home')).toBeInTheDocument();
    expect(screen.getByRole('alert')).toHaveTextContent(
      'Acceso denegado: no dispones de permisos de operador, técnico o administrador'
    );
    expect(screen.queryByTestId('page-operational-dashboard')).not.toBeInTheDocument();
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
