# 017 — Unificación de reportes ciudadanos en incidencias normalizadas con trazabilidad — Tareas

_Checklist accionable derivada del `plan.md`. Tareas principales y subtareas pequeñas y concretas; marca `[x]` al completarlas._

## [x] Tarea 01: Modelo de datos y migración SQL — RF: RF-1, RF-2, RF-3 | RNF: Trazabilidad
- [x] Actualizar `database/init/diagramUrbanPulse.sql` añadiendo la tabla `citizen_reports` y el campo `report_count` en `incidents`.
- [x] Añadir la migración en el propio script de inicialización para generar el `CitizenReport` inicial de las incidencias existentes y poblar `report_count`.
- [x] Añadir migración versionada para bases de datos existentes que cubra el backfill de `citizen_reports`, `report_count` y la reasociación de adjuntos históricos (`attachments.citizen_report_id`). (`database/migrations/V017__unificacion_reportes_ciudadanos.sql`)
- [x] Crear la entidad JPA `CitizenReport` en `Backend/src/main/java/org/bulbaseros/entity/` con Javadoc y anotaciones Lombok (convención real del proyecto).
- [x] Actualizar la entidad `Incidencia` con `reportCount` y la relación `@OneToMany` hacia `CitizenReport`.
- [x] Crear `CitizenReportRepository` con consultas paginadas por `incidentId` y por `reporterId`.

## [x] Tarea 02: DTOs y Mappers — Depende de Tarea 01 — RF: RF-5, RF-8, RF-9 | RNF: Privacidad
- [x] Crear `CitizenReportDTO` (vista completa para operador) y `MyIncidentDTO` (vista ciudadana sin datos ni evidencias de otros reportantes).
- [x] Crear `CitizenReportMapper` en `Backend/src/main/java/org/bulbaseros/mappers/` con Javadoc.
- [x] Actualizar `IncidentMapper` para exponer `reportCount` en el DTO de incidencia normalizada.

## [x] Tarea 03: Lógica de registro y unificación automática — Depende de Tarea 01, Tarea 02 — RF: RF-1, RF-2, RF-3, RF-4
- [x] Actualizar el servicio de creación de reportes/incidencias para buscar incidencias normalizadas activas (excluyendo `RESOLVED`, `CLOSED`, `REJECTED`) coincidentes en zona, ventana temporal y categoría.
- [x] Implementar criterio determinista de desempate si existen múltiples coincidencias activas (menor distancia geográfica y más reciente).
- [x] Vincular el `CitizenReport` a la `Incident` existente incrementando `reportCount` de forma segura ante concurrencia, o crear una nueva `Incident` si no hay coincidencia.
- [x] Reemplazar la sincronización en JVM (`synchronized`) por exclusión mutua a nivel de base de datos (advisory lock transaccional de PostgreSQL por categoría) para soportar múltiples réplicas.
- [x] Emitir evento de auditoría cuando se produzca una unificación automática.

## [x] Tarea 04: Revisión por operador (confirmar y desvincular) — Depende de Tarea 01, Tarea 02, Tarea 03 — RF: RF-5, RF-6, RF-7 | RNF: Trazabilidad, Rendimiento
- [x] Implementar listado paginado de `CitizenReport` por `incidentId` en el servicio de incidencias.
- [x] Implementar acción de confirmar unificación de un reporte.
- [x] Implementar acción de desvincular un reporte (creando nueva `Incident` o moviendo a otra activa, validando no dejar incidencias activas sin reportes y emitiendo evento de auditoría).
- [x] Proteger la desvinculación en `CitizenReportService` mediante bloqueo pesimista sobre la incidencia origen o una operación condicional atómica para evitar que solicitudes concurrentes la dejen sin reportes.

## [x] Tarea 05: Seguimiento ciudadano ("Mis incidencias") y notificaciones — Depende de Tarea 01, Tarea 02 — RF: RF-8, RF-9, RF-10 | RNF: Privacidad
- [x] Adaptar el servicio de *"Mis incidencias"* para devolver las `Incident` en las que el usuario tenga al menos un `CitizenReport`, usando `MyIncidentDTO` sin exponer datos de otros reportantes.
- [x] Adaptar el servicio de notificaciones para enviar avisos de cambio de estado/resolución a todos los reportantes distintos vinculados a la `Incident` (evitando duplicados por usuario).

## [x] Tarea 06: Controladores REST y seguridad RBAC — Depende de Tarea 03, Tarea 04, Tarea 05 — RF: RF-1b, RF-5, RF-6, RF-7, RF-8, RF-9 | RNF: Privacidad, Rendimiento
- [x] Exponer endpoint paginado `GET` de reportes vinculados para operador.
- [x] Exponer endpoints `POST` de confirmación y desvinculación de reportes para operador.
- [x] Verificar protección RBAC para que solo operadores accedan al listado completo de reportes.
- [x] Pasar la autenticación del usuario desde `IncidentControllerV2` a `AttachmentService` cuando se indique `reportId` y validar propiedad del reporte (salvo `OPERATOR`/`ADMIN`).

## [x] Tarea 07: Tests de backend (unitarios, integración y concurrencia) — Depende de Tarea 03, Tarea 04, Tarea 05, Tarea 06 — RF: RF-1 a RF-10
- [x] Tests unitarios de unificación automática, exclusión de cerradas/resueltas/rechazadas, desempate, confirmación, desvinculación y auditoría.
- [x] Tests unitarios de notificaciones sin duplicados y privacidad en *"Mis incidencias"*.
- [x] Test de concurrencia simulada con reportes simultáneos verificando unicidad y consistencia de `reportCount`.
- [x] Tests de controlador/seguridad verificando `403 Forbidden` para ciudadanos en endpoints de operador.
- [x] Añadir tests para desvinculación concurrente (lock pesimista sobre la incidencia origen), exclusión mutua en BD (advisory lock) y rechazo de adjuntos asociados a `reportId` ajeno (salvo `OPERATOR`/`ADMIN`).
- [x] Ejecutar `cd Backend && mvn clean test` y verificar todo en verde. (822 tests, 0 fallos)

## [x] Tarea 08: Interfaz de usuario (Frontend) y verificación — Depende de Tarea 06 — RF: RF-5, RF-6, RF-7, RF-8, RF-9 | RNF: Privacidad
- [x] En el detalle de incidencia de operador: mostrar contador `reportCount`, listado paginado de reportes vinculados (autor, fecha, descripción, fotos) y botones de *Confirmar* / *Desvincular*. (Implementado; cubierto con tests)
- [x] En *"Mis incidencias"* del ciudadano: mostrar las incidencias normalizadas consolidadas con su estado actual y únicamente el reporte propio. (Implementado; cubierto con tests)
- [x] Añadir tests de componentes para la vista de operador (listado y acciones) y *"Mis incidencias"* de ciudadano.
- [x] Ejecutar `cd frontend && npm test` y `cd frontend && npm run lint`, y validar contra todos los criterios de aceptación de `spec.md` (la validación de criterios se reserva a `sdd-validate`).
