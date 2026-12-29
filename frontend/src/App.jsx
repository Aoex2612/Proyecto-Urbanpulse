/**
 * @fileoverview Componente principal de la aplicación UrbanPulse.
 * Configura el enrutamiento con React Router, estableciendo las rutas públicas de autenticación
 * (/login, /register), la ruta protegida del portal ciudadano (/), la ruta protegida del mapa
 * interactivo (/map), la ruta de triaje operativo (/operator-panel), el Dashboard Operativo
 * (/operational-dashboard) protegidos con RBAC, analítica (/analytics)
 * y el redireccionamiento para rutas desconocidas.
 */

import { Suspense, lazy } from 'react';
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import ProtectedRoute from './components/ProtectedRoute';

const LoginPage = lazy(() => import('./pages/LoginPage'));
const RegisterPage = lazy(() => import('./pages/RegisterPage'));
const HomePage = lazy(() => import('./pages/HomePage'));
const OperatorPanelPage = lazy(() => import('./pages/OperatorPanelPage'));
const OperationalDashboardPage = lazy(() => import('./pages/OperationalDashboardPage'));
const MapPage = lazy(() => import('./pages/MapPage'));
const MyIncidentsPage = lazy(() => import('./pages/MyIncidentsPage'));
const AnalyticsPage = lazy(() => import('./pages/AnalyticsPage'));
const AuditDashboardPage = lazy(() => import('./pages/AuditDashboardPage'));

/**
 * Componente raíz de la aplicación con la jerarquía de rutas y carga diferida por ruta.
 *
 * @returns {import('react').JSX.Element} Árbol de navegación y vistas de la aplicación.
 */
function App() {
  return (
    <BrowserRouter>
      <Suspense fallback={<div className="route-loading" role="status" aria-live="polite">Cargando vista...</div>}>
        <Routes>
          <Route
            path="/"
            element={
              <ProtectedRoute>
                <HomePage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/map"
            element={
              <ProtectedRoute>
                <MapPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/my-incidents"
            element={
              <ProtectedRoute>
                <MyIncidentsPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/operator-panel"
            element={
              <ProtectedRoute allowedRoles={['OPERATOR', 'ADMIN', 'TECHNICIAN']}>
                <OperatorPanelPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/operational-dashboard"
            element={
              <ProtectedRoute
                allowedRoles={['OPERATOR', 'ADMIN', 'TECHNICIAN']}
                deniedMessage="Acceso denegado: no dispones de permisos de operador, técnico o administrador"
              >
                <OperationalDashboardPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/analytics"
            element={
              <ProtectedRoute allowedRoles={['ANALYST', 'ADMIN', 'OPERATOR']}>
                <AnalyticsPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/audit"
            element={
              <ProtectedRoute allowedRoles={['AUDITOR', 'ADMIN']}>
                <AuditDashboardPage />
              </ProtectedRoute>
            }
          />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </Suspense>
    </BrowserRouter>
  );
}

export default App;
