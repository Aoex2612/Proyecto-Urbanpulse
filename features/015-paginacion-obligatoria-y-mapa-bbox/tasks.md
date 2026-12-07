# 015 — Paginación obligatoria en servicios REST masivos y mapa por área visible (Bounding Box) — Tareas

_Checklist accionable derivada del `plan.md`. Tareas principales y subtareas pequeñas y concretas; marca `[x]` al completarlas._

## [ ] T1: Índice geográfico en PostgreSQL — `NFR-1`
- [ ] Añadir índice compuesto sobre `(latitude, longitude)` en la tabla de incidencias en `database/diagramUrbanPulse.sql`.
- [ ] Validar contra los criterios de aceptación de `spec.md`.

## [ ] T2: Paginación por defecto en `/api/v2/incidents` y `/api/v2/incidents/search` — `RF-1, RF-2, RF-3, RF-4, NFR-2`
- [ ] Actualizar `IncidentService` para aplicar `page = 0` y `size = 20` por defecto cuando se omitan, validando `page >= 0` y `1 <= size <= 100` (HTTP 400 si es inválido).
- [ ] Actualizar `IncidentControllerV2` para devolver siempre `ResponseEntity<PageResponse<IncidentResponseV2>>` en ambos endpoints.
- [ ] Actualizar/añadir tests unitarios y de controlador para verificar paginación por defecto y errores 400.
- [ ] Validar contra los criterios de aceptación de `spec.md`.

## [ ] T3: Paginación por defecto en `/api/v2/notifications` — `RF-1, RF-2, RF-3, RF-4, NFR-2`
- [ ] Añadir consulta paginada en el repositorio y servicio de notificaciones con defecto `page = 0`, `size = 20` y validación `[1, 100]`.
- [ ] Actualizar `NotificationControllerV2` para aceptar `page` y `size` y devolver `PageResponse`.
- [ ] Añadir tests unitarios/MockMvc de paginación por defecto y validación.
- [ ] Validar contra los criterios de aceptación de `spec.md`.

## [ ] T4: Paginación por defecto en `/api/v2/incidents/{uuid}/comments` — `RF-1, RF-2, RF-3, RF-4, NFR-2`
- [ ] Añadir consulta paginada en el repositorio y servicio de comentarios con defecto `page = 0`, `size = 20` y validación `[1, 100]`.
- [ ] Actualizar `IncidentTriageControllerV2` para aceptar `page` y `size` y devolver `PageResponse`.
- [ ] Añadir tests unitarios/MockMvc de paginación por defecto y validación.
- [ ] Validar contra los criterios de aceptación de `spec.md`.

## [ ] T5: Mapa por *Bounding Box* + paginación en Backend — Depende de T1 — `RF-5, RF-6, RF-7, RF-8, RF-9, NFR-1, NFR-2`
- [ ] Añadir consulta paginada por *Bounding Box* (`minLat <= latitude <= maxLat`, `minLng <= longitude <= maxLng`, excluyendo coordenadas nulas) en `IncidenciaRepository`.
- [ ] Implementar `getActiveIncidentsMapV2` en `IncidentService` validando presencia y rangos de `minLat`, `maxLat`, `minLng`, `maxLng` (`[-90, 90]`, `[-180, 180]`, `min <= max`) y paginación por defecto (`page = 0`, `size = 100`, máximo `100`).
- [ ] Actualizar `GET /api/v2/incidents/map` en `IncidentControllerV2` para exigir los 4 parámetros de *Bounding Box* y devolver `PageResponse<IncidentMapResponseV2>`.
- [ ] Añadir tests unitarios/MockMvc para coordenadas faltantes/inválidas (HTTP 400), filtrado geográfico y paginación por defecto.
- [ ] Validar contra los criterios de aceptación de `spec.md`.

## [ ] T6: Adaptación del Frontend (mapa por *Bounding Box* + *debounce* y consumidores de `PageResponse`) — Depende de T2, T3, T4, T5 — `RF-10, RF-11`
- [ ] Actualizar `frontend/src/services/incidentService.js` para enviar `minLat`, `maxLat`, `minLng`, `maxLng`, `page` y `size` en `getMapIncidents` y extraer `content` de `PageResponse`.
- [ ] Conectar los eventos de carga, desplazamiento y zoom del mapa con un *debounce* para solicitar el área visible actual manteniendo el *clustering*.
- [ ] Verificar y adaptar los consumidores frontend de `/api/v2/notifications` y `/api/v2/incidents/{uuid}/comments` a `PageResponse`.
- [ ] Actualizar/añadir tests en Vitest (`npm test`) y verificar `npm run lint`.
- [ ] Validar contra los criterios de aceptación de `spec.md`.
