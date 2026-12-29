/**
 * @fileoverview Barra de navegación principal y transversal para UrbanPulse (RF-19).
 * Proporciona acceso a las secciones clave de la plataforma según el rol del usuario autenticado (RBAC).
 * Incluye enlace a "Dashboard Operativo" (/operational-dashboard) para OPERATOR, ADMIN y TECHNICIAN,
 * enlace a "Analítica" (/analytics) exclusivamente para ANALYST, ADMIN y OPERATOR,
 * enlace de Auditoría para AUDITOR y ADMIN, soporte de menú móvil colapsable
 * y atributos de accesibilidad ARIA (RF-11..RF-14).
 */

import { useState, useEffect, useRef } from 'react';
import { Link, useNavigate, useLocation } from 'react-router-dom';
import authService from '../services/authService';
import NotificationBell from './Notifications/NotificationBell';
import './Navbar.css';

/**
 * Componente Navbar reutilizable con control de acceso RBAC y menú móvil accesible.
 *
 * @param {Object} props - Propiedades del componente.
 * @param {Function} [props.onNavClick] - Callback opcional al hacer clic en un enlace de navegación.
 * @returns {import('react').JSX.Element} Elemento JSX de la barra de navegación.
 */
export default function Navbar({ onNavClick }) {
  const navigate = useNavigate();
  const location = useLocation();
  const user = authService.getUser();

  const [openPath, setOpenPath] = useState(null);
  const isMenuOpen = openPath === location.pathname;
  const menuButtonRef = useRef(null);

  const hasOperatorAccess = authService.hasAnyRole(['OPERATOR', 'ADMIN', 'TECHNICIAN']);
  const hasAnalyticsAccess = authService.hasAnyRole(['ANALYST', 'ADMIN', 'OPERATOR']);
  const hasAuditAccess = authService.hasAnyRole(['AUDITOR', 'ADMIN']);
  const isTechnician = user?.role === 'TECHNICIAN';
  const operatorPanelLabel = isTechnician ? 'Mis Asignaciones' : 'Panel de Operador';

  /**
   * Cierra el menú móvil cuando la ventana se redimensiona a >= 768px.
   */
  useEffect(() => {
    const handleResize = () => {
      if (window.innerWidth >= 768) {
        setOpenPath(null);
      }
    };

    window.addEventListener('resize', handleResize);
    return () => window.removeEventListener('resize', handleResize);
  }, []);

  /**
   * Cierra el menú móvil al pulsar Escape y devuelve el foco al botón del menú.
   */
  useEffect(() => {
    if (!isMenuOpen) return undefined;

    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        setOpenPath(null);
        menuButtonRef.current?.focus();
      }
    };

    document.addEventListener('keydown', handleKeyDown);
    return () => document.removeEventListener('keydown', handleKeyDown);
  }, [isMenuOpen]);

  /**
   * Manejador para el cierre de sesión del usuario.
   */
  const handleLogout = () => {
    setOpenPath(null);
    authService.logout();
    navigate('/login', { replace: true });
  };

  /**
   * Cierra el menú móvil y ejecuta el callback opcional al navegar.
   */
  const handleLinkClick = () => {
    setOpenPath(null);
    if (onNavClick) {
      onNavClick();
    }
  };

  /**
   * Alterna la visibilidad del menú móvil.
   */
  const handleToggleMenu = () => {
    setOpenPath((prev) => (prev === location.pathname ? null : location.pathname));
  };

  const isActive = (path) => location.pathname === path;

  return (
    <nav className="navbar" aria-label="Navegación principal">
      <div className="navbar-container">
        <div className="navbar-brand">
          <Link to="/" className="navbar-logo" onClick={handleLinkClick}>
            <span className="navbar-logo-text">UrbanPulse</span>
          </Link>
          {user?.role && (
            <span className="navbar-role-badge" title={`Rol de usuario: ${user.role}`}>
              {user.role}
            </span>
          )}
        </div>

        <button
          ref={menuButtonRef}
          type="button"
          className="navbar-toggle"
          aria-expanded={isMenuOpen}
          aria-controls="navbar-main-menu"
          aria-label={isMenuOpen ? 'Cerrar menú de navegación' : 'Abrir menú de navegación'}
          onClick={handleToggleMenu}
        >
          <span className="navbar-toggle-icon" aria-hidden="true">
            {isMenuOpen ? '✕' : '☰'}
          </span>
        </button>

        <div
          id="navbar-main-menu"
          className={`navbar-links ${isMenuOpen ? 'is-open' : ''}`}
        >
          <Link
            to="/"
            className={`navbar-link ${isActive('/') ? 'active' : ''}`}
            aria-current={isActive('/') ? 'page' : undefined}
            onClick={handleLinkClick}
          >
            Inicio
          </Link>
          <Link
            to="/map"
            className={`navbar-link ${isActive('/map') ? 'active' : ''}`}
            aria-current={isActive('/map') ? 'page' : undefined}
            onClick={handleLinkClick}
          >
            Mapa
          </Link>
          <Link
            to="/my-incidents"
            className={`navbar-link ${isActive('/my-incidents') ? 'active' : ''}`}
            aria-current={isActive('/my-incidents') ? 'page' : undefined}
            onClick={handleLinkClick}
          >
            Mis Incidencias
          </Link>

          {hasOperatorAccess && (
            <>
              <Link
                to="/operational-dashboard"
                className={`navbar-link operational-dashboard-link ${
                  isActive('/operational-dashboard') ? 'active' : ''
                }`}
                aria-current={isActive('/operational-dashboard') ? 'page' : undefined}
                onClick={handleLinkClick}
              >
                Dashboard Operativo
              </Link>
              <Link
                to="/operator-panel"
                className={`navbar-link operator-link ${isActive('/operator-panel') ? 'active' : ''}`}
                aria-current={isActive('/operator-panel') ? 'page' : undefined}
                onClick={handleLinkClick}
              >
                {operatorPanelLabel}
              </Link>
            </>
          )}

          {hasAnalyticsAccess && (
            <Link
              to="/analytics"
              className={`navbar-link analytics-link ${isActive('/analytics') ? 'active' : ''}`}
              aria-current={isActive('/analytics') ? 'page' : undefined}
              onClick={handleLinkClick}
            >
              Analítica
            </Link>
          )}

          {hasAuditAccess && (
            <Link
              to="/audit"
              className={`navbar-link audit-link ${isActive('/audit') ? 'active' : ''}`}
              aria-current={isActive('/audit') ? 'page' : undefined}
              onClick={handleLinkClick}
            >
              Auditoría
            </Link>
          )}

          <div className="navbar-actions">
            <NotificationBell />

            <button
              type="button"
              className="navbar-logout-btn"
              onClick={handleLogout}
              aria-label="Cerrar sesión"
            >
              Cerrar sesión
            </button>
          </div>
        </div>
      </div>
    </nav>
  );
}
