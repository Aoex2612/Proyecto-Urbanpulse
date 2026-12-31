# Tarea 03 — Migracion de superficies, textos y bordes a tokens semanticos con modo oscuro

## Objetivo
Migrar los colores principales de superficie, texto, borde, foco, acento y elevacion a los tokens semanticos definidos en `frontend/src/index.css`, garantizando soporte consistente de modo claro y modo oscuro (`@media (prefers-color-scheme: dark)`).

## Requisitos cubiertos
- **RF-5 / RF-6**: Migracion de superficies (`--surface`, `--surface-muted`, `--surface-raised`), textos (`--text-primary`, `--text-secondary`, `--text-inverse`) y bordes (`--border-subtle`, `--border-strong`).
- **RF-7**: Uso consistente de tokens de acento (`--accent-primary`, `--accent-primary-hover`, `--accent-soft`) y anillo de foco (`--focus-ring`).
- **RF-8**: Uso de tokens de estado y elevacion (`--status-*`, `--shadow-sm`, `--shadow-md`, `--shadow-lg`).
- **NFR-5 / NFR-6**: Coherencia visual y contraste adecuado en modo oscuro en componentes de formularios, modales, listados y alertas.

## Ficheros migrados
- `frontend/src/pages/MyIncidentsPage.css`
- `frontend/src/pages/OperatorPanelPage.css`
- `frontend/src/pages/Auth.css`
- `frontend/src/components/Filters/IncidentFilterBar.css`
- `frontend/src/components/Notifications/NotificationBell.css`
- `frontend/src/components/Comments/IncidentCommentsSection.css`
- `frontend/src/components/Triage/AssignmentModal.css`
- `frontend/src/components/Triage/PriorityAssistantModal.css`
- `frontend/src/components/Triage/ReasonModal.css`
- `frontend/src/components/Triage/ResolveIncidentModal.css`
- `frontend/src/components/Map/Map.css`

## Verificacion
- `cd frontend && npm run lint`: **OK** (sin errores ni advertencias).
