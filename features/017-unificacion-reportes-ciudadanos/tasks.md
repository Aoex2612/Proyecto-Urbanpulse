# 020 — Unificación de reportes ciudadanos en incidencias normalizadas con trazabilidad — Tareas

_Checklist accionable derivada del `plan.md`. Tareas principales y subtareas pequeñas y concretas; marca `[x]` al completarlas._

## [ ] Tarea 01: Modelo de datos y migración SQL — RF: RF-1, RF-2, RF-3 | RNF: Trazabilidad
- [ ] Actualizar `database/diagramUrbanPulse.sql` añadiendo la tabla `citizen_reports` y el campo `report_count` en `incidents`.
- [ ] Añadir script/sentencia de migración para generar el `CitizenReport` inicial de las incidencias existentes y poblar `report_count`.
- [ ] Crear la entidad JPA `CitizenReport` en `Backend/src/main/java/org/bulbaseros/model/` con Javadoc y anotaciones Lombok.
- [ ] Actualizar la entidad `Incident` con `reportCount` y la relación `@OneToMany` hacia `CitizenReport`.
- [ ] Crear `CitizenReportRepository` con consultas paginadas por `incidentId` y por `reporterId`.

## [ ] Tarea 02: DTOs y Mappers — Depende de Tarea 01 — RF: RF-5, RF-8, RF-9 | RNF: Privacidad
- [ ] Crear `CitizenReportDTO` (vista completa para operador) y `MyIncidentDTO` (vista ciudadana sin datos ni evidencias de otros reportantes).
- [ ] Crear `CitizenReportMapper` en `Backend/src/main/java/org/bulbaseros/mappers/` con Javadoc.
- [ ] Actualizar `IncidentMapper` para exponer `reportCount` en el DTO de incidencia normalizada.

## [ ] Tarea 03: Lógica de registro y unificación automática — Depende de Tarea 01, Tarea 02 — RF: RF-1, RF-2, RF-3, RF-4
- [ ] Actualizar el servicio de creación de reportes/incidencias para buscar incidencias normalizadas activas (excluyendo `RESOLVED`, `CLOSED`, `REJECTED`) coincidentes en zona, ventana temporal y categoría.
- [ ] Implementar criterio determinista de desempate si existen múltiples coincidencias activas (menor distancia geográfica y más reciente).
- [ ] Vincular el `CitizenReport` a la `Incident` existente incrementando `reportCount` de forma segura ante concurrencia, o crear una nueva `Incident` si no hay coincidencia.
- [ ] Emitir evento de auditoría cuando se produzca una unificación automática.

## [ ] Tarea 04: Revisión por operador (confirmar y desvincular) — Depende de Tarea 01, Tarea 02, Tarea 03 — RF: RF-5, RF-6, RF-7 | RNF: Trazabilidad, Rendimiento
- [ ] Implementar listado paginado de `CitizenReport` por `incidentId` en el servicio de incidencias.
- [ ] Implementar acción de confirmar unificación de un reporte.
- [ ] Implementar acción de desvincular un reporte (creando nueva `Incident` o moviendo a otra activa, re-asociando sus adjuntos multimedia, actualizando `reportCount`, validando no dejar incidencias activas sin reportes y emitiendo evento de auditoría).

## [ ] Tarea 05: Seguimiento ciudadano ("Mis incidencias") y notificaciones — Depende de Tarea 01, Tarea 02 — RF: RF-8, RF-9, RF-10 | RNF: Privacidad
- [ ] Adaptar el servicio de *"Mis incidencias"* para devolver las `Incident` en las que el usuario tenga al menos un `CitizenReport`, usando `MyIncidentDTO` sin exponer datos de otros reportantes.
- [ ] Adaptar el servicio de notificaciones para enviar avisos de cambio de estado/resolución a todos los reportantes distintos vinculados a la `Incident` (evitando duplicados por usuario).

## [ ] Tarea 06: Controladores REST y seguridad RBAC — Depende de Tarea 03, Tarea 04, Tarea 05 — RF: RF-5, RF-6, RF-7, RF-8, RF-9 | RNF: Privacidad, Rendimiento
- [ ] Exponer endpoint paginado `GET` de reportes vinculados para operador.
- [ ] Exponer endpoints `POST`/`PATCH` de confirmación y desvinculación de reportes para operador.
- [ ] Verificar protección RBAC para que solo operadores accedan al listado completo de reportes.

## [ ] Tarea 07: Tests de backend (unitarios, integración y concurrencia) — Depende de Tarea 03, Tarea 04, Tarea 05, Tarea 06 — RF: RF-1 a RF-10
- [ ] Tests unitarios de unificación automática, exclusión de cerradas/resueltas/rechazadas, desempate, confirmación, desvinculación y auditoría.
- [ ] Tests unitarios de notificaciones sin duplicados y privacidad en *"Mis incidencias"*.
- [ ] Test de concurrencia simulada con reportes simultáneos verificando unicidad y consistencia de `reportCount`.
- [ ] Tests de controlador/seguridad verificando `403 Forbidden` para ciudadanos en endpoints de operador.
- [ ] Ejecutar `cd Backend && mvn clean test` y verificar todo en verde.

## [ ] Tarea 08: Interfaz de usuario (Frontend) y verificación — Depende de Tarea 06 — RF: RF-5, RF-6, RF-7, RF-8, RF-9 | RNF: Privacidad
- [ ] En el detalle de incidencia de operador: mostrar contador `reportCount`, listado paginado de reportes vinculados (autor, fecha, descripción, fotos) y botones de *Confirmar* / *Desvincular*.
- [ ] En *"Mis incidencias"* del ciudadano: mostrar las incidencias normalizadas consolidadas con su estado actual y únicamente el reporte propio.
- [ ] Añadir tests de componentes para la vista de operador (listado y acciones) y *"Mis incidencias"* de ciudadano.
- [ ] Ejecutar `cd frontend && npm test` y `cd frontend && npm run lint`, y validar contra todos los criterios de aceptación de `spec.md`.
