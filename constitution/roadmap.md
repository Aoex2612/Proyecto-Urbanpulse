# Roadmap — UrbanPulse

_Orden y estado de las features. Es la vista de "qué hay hecho, qué toca ahora y qué viene". Cada entrada apunta a su carpeta en `features/`._

## Hecho ✅

1. **000 · Configuración base de infraestructura y persistencia** — Estructura inicial del repositorio, contenedor Docker Compose de PostgreSQL 16 y esquema relacional con tablas y enumerados en `database/init/diagramUrbanPulse.sql`.
2. **001 · Registro e inicio de sesión de ciudadanos** (`HU01`) — Endpoints de registro y login (`/api/auth/register`, `/api/auth/login`), autenticación con BCrypt y JWT, pantallas frontend de `/login` y `/register`, almacenamiento seguro en cliente, enrutamiento protegido y configuración del interceptor de Axios (`features/001-registro-e-inicio-de-sesion-de-ciudadanos/`).
3. **002 · Autenticación y control de acceso por roles (RBAC)** (`HU02`) — Filtro de autenticación JWT backend (`JwtAuthenticationFilter`), manejadores estructurados de errores 401/403 (`ErrorResponse`), restricción de operaciones de triaje por rol (`OPERATOR` / `ADMIN`), endpoint `PATCH /api/incidents/{id}/status`, componentes frontend `ProtectedRoute` y `RoleGuard`, panel de operador y notificación de acceso denegado (`features/002-autenticacion-y-control-de-acceso-rbac/`).
4. **003 · Mapa interactivo de incidencias con Leaflet, reporte geolocalizado y auditoría transversal** (`HU03`) — Visualización cartográfica con Leaflet de incidencias urbanas, creación ágil de incidencias marcando coordenadas en el mapa y registro inmutable de auditoría de cambios de estado (`status_changes`) con visualización de línea temporal (`features/003-mapa-incidencias-y-auditoria-transversal/`).
5. **006 · Adjuntos multimedia en incidencias** (`HU05`) — Subida y asociación de fotos/evidencias a las incidencias reportadas con previsualización reactiva, almacenamiento en disco y galería en detalle (`features/006-adjuntos-multimedia-en-incidencias/`).
6. **004 · Reporte y seguimiento de incidencias con detección territorial** (`HU04`, `HU06`, `HU15`) — Implementado y validado exitosamente.
7. **005 · Gestión y triaje operativo de incidencias** (`HU07`–`HU12`) — Validación y rechazo con motivo auditable, asignación multidepartamental y técnica (`assignments`), máquina de estados del ciclo de vida, muro de comentarios (`incident_comments`) y priorización asistida (`features/005-gestion-y-triaje-operativo-de-incidencias/`).
8. **009 · Analítica urbana y reportes** (`HU22`–`HU25`) — Métricas operativas (MTTT, MTTR, evaluación de SLAs con umbrales 3d/7d/15d/30d), análisis territorial y temporal con gráficos visuales SVG, exportación de informes oficiales en PDF y recomendación asistida con grado de confianza (`features/009-analitica-urbana-y-reportes/`).
9. **008 · Búsqueda, Notificaciones y Duplicados** (`HU19`–`HU21`) — Filtrado multicriterio con JPA Specifications y RBAC, motor de detección de duplicados espaciotemporales ($\le 60\text{ m}$, $\le 48\text{ h}$, categoría y Jaccard $\ge 0.3$) con confirmación a `REJECTED`, y centro de notificaciones in-app con campana en navbar, badge numérico, lectura individual y apertura de detalle de incidencias (`features/008-busqueda-notificaciones-y-duplicados/`).
10. **012 · Rendimiento del mapa de incidencias** (Issue #60) — Agrupación espacial en servidor por cuadrícula determinista (`GET /api/v2/incidents/map/clusters`, `ADR-11`), caché de iconos `L.divIcon`, memoización (`React.memo`/`useMemo`/`useCallback`), cancelación en vuelo (`AbortController`), popup ligero con cierre automático, filtros temporales en servidor y carga diferida por ruta sin `jspdf` en `/map` (`features/012-mapa-rendimiento/`).
11. **016 · Dashboard operativo para operadores y técnicos** (Issue #100, `DD-013` `RF-1`/`O1`) — API v2 dedicada (`/api/v2/dashboard/operational/{kpis,map/clusters,incidents,incidents/{id}}`, `ADR-022`) con aislamiento RBAC de técnicos, 6 KPIs informativos con reglas SLA vigentes, mapa con clustering por área visible, listado paginado de solo consulta, filtros multicriterio con debounce de 300 ms y detalle en modo solo lectura con contexto externo AEMET/EMT (`features/016-dashboard-operativo-operadores-tecnicos/`).
12. **022 · Caché de KPIs del dashboard operativo** (Issue #131, Tarjeta Trello `#51`, `ADR-023`) — Capa de caché local con Spring Cache y Caffeine (`TTL 60 s`, `maxSize 500`, configurable 12-Factor) para los indicadores generales del Dashboard Operativo con carga atómica `cache.get(key, Callable)` (mitigación de *thundering herd*, consistencia eventual de 60 s), aislamiento RBAC (`GLOBAL` para `OPERATOR`/`ADMIN` y `TECH:<id>` para `TECHNICIAN`), exclusión de texto libre, invalidación `afterCommit` en escrituras de incidencias, fallback transparente ante fallos/desactivación y métricas Micrometer/Actuator. Cobertura verificada: **23/23 RF (100%)**, 941 tests Backend en verde, JaCoCo 91,9%–100% en las clases de caché y 84,2% líneas global (`features/022-cache-kpis-dashboard-operativo/`).

## En mejora 🛠️

## En curso 🔄

- **010 · Filtros avanzados de incidencias con control de acceso RBAC** (`HU19` ampliación) — Filtros de distrito, prioridad y departamento con protección RBAC en UI y API, combinación multicriterio y limpieza integral (`features/010-filtros-avanzados-de-incidencias-rbac/`).
- **013 · Lectura paginada y respuesta ligera de incidencias** (Issue #60) — Endpoint ligero para el mapa sin datos personales, paginación aditiva en `/incidents` y `/search`, paginación de servidor en el panel de operador y eliminación del N+1 de asignaciones (`features/013-listados-paginados/`).

## Siguiente 🔜

- **Gestión e inventario de activos urbanos** — Consulta, alta y vinculación de elementos de mobiliario e infraestructura urbana con incidencias.

## Backlog / ideas 💡

- **Enriquecimiento contextual externo** — Integración de observaciones ambientales, climáticas o de tráfico asociadas a la zona de la incidencia.
- **Notificaciones externas multicanal** — Notificaciones vía email, SMS o push móviles nativas (APNs/FCM).

> Cada feature nueva se crea como `features/NNN-nombre-feature/` con `spec.md`, `plan.md` y `tasks.md` antes de tocar código.
