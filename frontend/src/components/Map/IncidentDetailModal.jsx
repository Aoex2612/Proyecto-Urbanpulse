/**
 * @fileoverview Modal de detalle exhaustivo de incidencia urbana para UrbanPulse.
 * Despliega la información completa de la incidencia seleccionada (título, categoría,
 * descripción, estado, prioridad, coordenadas, fecha de reporte y galería de fotografías adjuntas),
 * integra el muro interactivo de comentarios y avisos públicos para seguimiento ciudadano y personal municipal,
 * y, si el usuario en sesión dispone de rol administrativo (ADMIN), consulta e integra de forma condicional
 * la línea temporal de auditoría (StatusTimeline) con las transiciones históricas de estado.
 */

import { useState, useEffect, useCallback, useRef } from 'react';
import { Link } from 'react-router-dom';
import authService from '../../services/authService';
import incidentService from '../../services/incidentService';
import {
  getStatusLabel,
  getPriorityLabel,
  canViewAuditHistory,
} from './mapConstants';
import { formatDate } from '../../utils/dateUtils';
import { restoreFocusOrFallback } from '../../utils/dialogFocus';
import logger from '../../utils/logger';
import { getApiUrl } from '../../config/runtimeConfig';
import StatusTimeline from '../Timeline/StatusTimeline';
import { IncidentCommentsSection } from '../Comments';
import IncidentAssetCard from './IncidentAssetCard';
import IncidentContextCard from './IncidentContextCard';
import ExternalContextCard from './ExternalContextCard';
import IncidentReportsSection from './IncidentReportsSection';
import './Map.css';

/**
 * Componente modal accesible para la visualización detallada de incidencias y su trazabilidad.
 *
 * @param {Object} props - Propiedades del componente modal.
 * @param {Object|null} props.incident - Objeto con los datos detallados de la incidencia.
 * @param {boolean} [props.isOpen=true] - Bandera para controlar la apertura o cierre del modal.
 * @param {Function} [props.onClose] - Callback ejecutado al solicitar el cierre del modal.
 * @param {Object|null} [props.currentUser=null] - Usuario autenticado opcional (por defecto consulta authService).
 * @param {Object|null} [props.citizenReport=null] - Reporte propio del ciudadano, para la vista privada de "Mis incidencias".
 * @param {boolean} [props.readOnly=false] - Modo solo lectura: deshabilita la gestión de activos, comentarios y reportes vinculados.
 * @param {{ to: string, label: string }|null} [props.managementLink=null] - Enlace directo opcional en el pie del modal hacia la vista de gestión (Panel de Operador o Mis Asignaciones).
 * @returns {import('react').JSX.Element|null} Elemento JSX del modal de detalle o null si está cerrado.
 */
export default function IncidentDetailModal({
  incident,
  isOpen = true,
  onClose,
  currentUser = null,
  citizenReport = null,
  readOnly = false,
  managementLink = null,
}) {
  const [history, setHistory] = useState([]);
  const [loadingHistory, setLoadingHistory] = useState(false);
  const [historyError, setHistoryError] = useState(null);

  const [attachments, setAttachments] = useState([]);
  const [externalContext, setExternalContext] = useState(null);

  const closeButtonRef = useRef(null);
  const dialogRef = useRef(null);
  const previousFocusRef = useRef(null);

  // Obtener el usuario activo en sesión (prop o fallback de servicio de autenticación)
  const effectiveUser =
    currentUser ||
    (typeof authService.getCurrentUser === 'function'
      ? authService.getCurrentUser()
      : authService.getUser());
  const isAuditAllowed = canViewAuditHistory(effectiveUser?.role);
  const canManageAssets =
    effectiveUser?.role === 'OPERATOR' || effectiveUser?.role === 'ADMIN';

  // Cierre memorizado para su invocación en eventos de teclado y clics
  const handleDismiss = useCallback(() => {
    if (onClose) {
      onClose();
    }
  }, [onClose]);

  // Manejo de pulsación en el fondo oscuro exterior (backdrop nativo de <dialog>) para descartar el modal
  const handleBackdropClick = (e) => {
    if (e.target === e.currentTarget) {
      handleDismiss();
    }
  };

  // Manejo del evento nativo cancel (tecla Escape) del elemento <dialog>
  const handleCancel = useCallback(
    (e) => {
      e.preventDefault();
      handleDismiss();
    },
    [handleDismiss]
  );

  // Ciclo de vida del <dialog> nativo: apertura, bloqueo de scroll, autofoco y restauración de foco
  useEffect(() => {
    if (!isOpen) {
      return;
    }

    const dialog = dialogRef.current;
    if (!dialog) {
      return;
    }
    previousFocusRef.current = document.activeElement;
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';

    if (!dialog.open && typeof dialog.showModal === 'function') {
      dialog.showModal();
    }

    const timer = setTimeout(() => {
      closeButtonRef.current?.focus();
    }, 50);

    return () => {
      clearTimeout(timer);
      if (dialog.open && typeof dialog.close === 'function') {
        dialog.close();
      }
      document.body.style.overflow = previousOverflow;

      restoreFocusOrFallback(previousFocusRef.current);
      previousFocusRef.current = null;
    };
  }, [isOpen]);

  // Consulta asíncrona de archivos multimedia adjuntos
  useEffect(() => {
    if (!isOpen || !incident?.id) {
      return;
    }

    // En la vista ciudadana solo se muestran las evidencias del reporte propio.
    if (citizenReport) {
      return;
    }

    let isMounted = true;

    incidentService
      .getIncidentAttachments(incident.id)
      .then((data) => {
        if (isMounted) {
          setAttachments(Array.isArray(data) ? data : []);
        }
      })
      .catch((err) => {
        logger.error('Error al recuperar adjuntos de la incidencia', {
          operation: 'getIncidentAttachments',
          incidentId: incident.id,
          error: err,
        });
        if (isMounted) {
          setAttachments([]);
        }
      });

    return () => {
      isMounted = false;
    };
  }, [isOpen, incident?.id, citizenReport]);

  // Consulta asíncrona del contexto externo (AEMET, EMT y territorio)
  useEffect(() => {
    if (
      !isOpen ||
      !incident?.id ||
      typeof incidentService.getIncidentExternalContext !== 'function'
    ) {
      return;
    }

    let isMounted = true;

    incidentService
      .getIncidentExternalContext(incident.id)
      .then((data) => {
        if (isMounted) {
          setExternalContext(data ?? null);
        }
      })
      .catch((err) => {
        logger.error('Error al recuperar el contexto externo de la incidencia', {
          operation: 'getIncidentExternalContext',
          incidentId: incident.id,
          error: err,
        });
        if (isMounted) {
          setExternalContext(null);
        }
      });

    return () => {
      isMounted = false;
    };
  }, [isOpen, incident?.id]);

  // Consulta asíncrona del historial de auditoría restringida a usuarios con rol autorizado
  useEffect(() => {
    if (!isOpen || !incident?.id || !isAuditAllowed) {
      return;
    }

    let isMounted = true;

    Promise.resolve().then(() => {
      if (!isMounted) return;
      setLoadingHistory(true);
      setHistoryError(null);

      incidentService
        .getIncidentHistory(incident.id)
        .then((data) => {
          if (isMounted) {
            setHistory(Array.isArray(data) ? data : []);
            setLoadingHistory(false);
          }
        })
        .catch((err) => {
          if (isMounted) {
            const errorMsg =
              err?.response?.data?.message ||
              'No se pudo recuperar el registro cronológico de auditoría.';
            setHistoryError(errorMsg);
            setLoadingHistory(false);
          }
        });
    });

    return () => {
      isMounted = false;
    };
  }, [isOpen, incident?.id, isAuditAllowed]);

  // Si el modal está cerrado o no hay datos de incidencia, no renderizar nada
  if (!isOpen || !incident) {
    return null;
  }

  const latNumber = Number(incident.latitude);
  const lngNumber = Number(incident.longitude);
  const formattedLatitude = !Number.isNaN(latNumber)
    ? latNumber.toFixed(6)
    : 'No disponible';
  const formattedLongitude = !Number.isNaN(lngNumber)
    ? lngNumber.toFixed(6)
    : 'No disponible';

  const statusClass = incident.status
    ? `status-${incident.status.toLowerCase()}`
    : 'status-reported';

  const priorityClass = incident.priority
    ? `priority-${incident.priority.toLowerCase()}`
    : 'priority-medium';

  const reporterName =
    incident.citizenName || incident.citizenEmail || 'Ciudadano de UrbanPulse';

  const baseUrl = getApiUrl();

  const displayedAttachments = citizenReport
    ? (Array.isArray(citizenReport.attachments) ? citizenReport.attachments : [])
    : attachments;

  return (
    <dialog
      ref={dialogRef}
      className="modal-card incident-detail-modal-card"
      aria-labelledby="incident-detail-modal-title"
      onCancel={handleCancel}
      onClick={handleBackdropClick}
    >
        {/* Cabecera del Modal */}
        <header className="modal-header">
          <div className="modal-header-text">
            <span className="modal-eyebrow">
              Detalle de Incidencia Urbana #{incident.id}
            </span>
            <h2 id="incident-detail-modal-title" className="modal-title">
              Información del Reporte
            </h2>
          </div>
          <button
            ref={closeButtonRef}
            type="button"
            className="modal-close-btn"
            onClick={handleDismiss}
            aria-label="Cerrar modal de detalle"
          >
            &times;
          </button>
        </header>

        {/* Cuerpo del Modal con Información, Adjuntos y Auditoría */}
        <div className="modal-body incident-detail-body">
          {/* Título y Badges Principales */}
          <section className="incident-detail-header-card">
            <h3 className="incident-detail-title">{incident.title}</h3>

            <div className="detail-badges-row">
              <span className={`status-badge ${statusClass}`}>
                {getStatusLabel(incident.status)}
              </span>

              <span className={`priority-badge ${priorityClass}`}>
                Prioridad: {getPriorityLabel(incident.priority)}
              </span>

              {incident.category && (
                <span className="category-badge">{incident.category}</span>
              )}
            </div>
          </section>

          {/* Rejilla de Metadatos de la Incidencia */}
          <section
            className="detail-meta-grid"
            aria-label="Metadatos de la incidencia"
          >
            <div className="detail-meta-item">
              <span className="detail-meta-label">Fecha de Reporte</span>
              <span className="detail-meta-value">
                {formatDate(incident.createdAt)}
              </span>
            </div>

            <div className="detail-meta-item">
              <span className="detail-meta-label">Última Actualización</span>
              <span className="detail-meta-value">
                {formatDate(incident.updatedAt || incident.createdAt)}
              </span>
            </div>

            <div className="detail-meta-item">
              <span className="detail-meta-label">Dirección</span>
              <span className="detail-meta-value">{incident.address || 'Sin asignar'}</span>
            </div>

            <div className="detail-meta-item">
              <span className="detail-meta-label">Distrito</span>
              <span className="detail-meta-value">{incident.district || 'Sin asignar'}</span>
            </div>

            <div className="detail-meta-item">
              <span className="detail-meta-label">Reportado por</span>
              <span className="detail-meta-value">{reporterName}</span>
            </div>

            <div className="detail-meta-item">
              <span className="detail-meta-label">Reportes Ciudadanos</span>
              <span className="detail-meta-value">{incident.reportCount ?? 1}</span>
            </div>

            <div className="detail-meta-item detail-meta-span-2">
              <span className="detail-meta-label">Coordenadas Geográficas</span>
              <span className="detail-meta-value coordinates-font">
                Lat: {formattedLatitude} | Long: {formattedLongitude}
              </span>
            </div>
          </section>

          {/* Descripción Completa (oculta en vista privada de "Mis incidencias") */}
          {!citizenReport && (
            <section className="incident-detail-section">
              <h4 className="detail-section-heading">Descripción</h4>
              <p className="detail-description-text">
                {incident.description || 'Sin descripción detallada proporcionada.'}
              </p>
            </section>
          )}

          {/* Reporte propio del ciudadano (vista privada de "Mis incidencias") */}
          {citizenReport && (
            <section className="incident-detail-section" aria-labelledby="my-report-heading">
              <h4 id="my-report-heading" className="detail-section-heading">
                Mi Reporte
              </h4>
              <p className="detail-description-text">
                {citizenReport.description || 'Sin descripción detallada proporcionada.'}
              </p>
              <div className="detail-meta-grid">
                <div className="detail-meta-item">
                  <span className="detail-meta-label">Fecha de mi reporte</span>
                  <span className="detail-meta-value">{formatDate(citizenReport.createdAt)}</span>
                </div>
                <div className="detail-meta-item">
                  <span className="detail-meta-label">Dirección de mi reporte</span>
                  <span className="detail-meta-value">{citizenReport.address || 'Sin asignar'}</span>
                </div>
              </div>
            </section>
          )}

          {/* Galería de Fotografías Multimedia Adjuntas */}
          {displayedAttachments && displayedAttachments.length > 0 && (
            <section className="incident-detail-section">
              <h4 className="detail-section-heading">
                Fotografías Adjuntas ({displayedAttachments.length})
              </h4>
              <div className="detail-attachments-grid">
                {displayedAttachments.map((att) => {
                  const imageUrl = att.fileUrl?.startsWith('http')
                    ? att.fileUrl
                    : `${baseUrl}${att.fileUrl}`;
                  return (
                    <a
                      key={att.id}
                      href={imageUrl}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="detail-attachment-item"
                      title={att.fileName}
                    >
                      <img
                        src={imageUrl}
                        alt={att.fileName || 'Fotografía de la incidencia'}
                        className="detail-attachment-thumb"
                      />
                      <span className="detail-attachment-caption">
                        {att.fileName}
                      </span>
                    </a>
                  );
                })}
              </div>
            </section>
          )}

          {/* Activos Urbanos Vinculados (HU16) */}
          <IncidentAssetCard
            incidentId={incident.id}
            assets={incident.urbanAssets || []}
            canManage={canManageAssets && !readOnly}
          />

          {/* Contexto Ambiental y de Tráfico (HU17) */}
          <IncidentContextCard
            observations={incident.urbanContext || []}
          />

          {/* Contexto Externo: AEMET, EMT y territorio (feature 019) */}
          <ExternalContextCard context={externalContext} />

          {/* Reportes ciudadanos vinculados y revision de unificaciones (operadores) */}
          {canManageAssets && !citizenReport && (
            <IncidentReportsSection incidentId={incident.id} readOnly={readOnly} />
          )}

          {/* Muro de Comentarios, Notas Internas y Avisos Públicos */}
          <IncidentCommentsSection
            incidentId={incident.id}
            incidentStatus={incident.status}
            isClosedOrRejected={
              incident.status === 'CLOSED' || incident.status === 'REJECTED'
            }
            currentUser={effectiveUser}
            readOnly={readOnly}
          />

          {/* Sección de Auditoría Transversal (Visualización Condicional por Rol) */}
          {isAuditAllowed && (
            <section
              className="incident-detail-audit-section"
              aria-labelledby="audit-section-heading"
            >
              <div className="audit-section-header">
                <h4 id="audit-section-heading" className="detail-section-heading">
                  <span className="audit-header-icon" aria-hidden="true">
                    📋
                  </span>
                  Historial de Auditoría
                </h4>
                <span className="audit-role-tag">Vista Administrador</span>
              </div>

              <StatusTimeline
                history={history}
                loading={loadingHistory}
                error={historyError}
              />
            </section>
          )}
        </div>

        {/* Pie del Modal */}
        <footer className="modal-footer">
          {managementLink?.to && managementLink?.label && (
            <Link
              to={managementLink.to}
              className="btn-primary modal-management-link"
            >
              {managementLink.label}
            </Link>
          )}
          <button
            type="button"
            className="btn-secondary"
            onClick={handleDismiss}
          >
            Cerrar
          </button>
        </footer>
    </dialog>
  );
}
