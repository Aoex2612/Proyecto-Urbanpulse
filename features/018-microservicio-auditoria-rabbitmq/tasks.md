# 018 — Servicio de auditoría, broker RabbitMQ, rol AUDITOR y dashboard — Tareas

_Checklist accionable derivada del [plan.md](plan.md) y la [spec.md](spec.md). Tareas principales y subtareas pequeñas y concretas; marca `[x]` al completarlas._

## [x] Tarea 01: Infraestructura Docker y variables de entorno — RNF: Seguridad, Observabilidad
- [x] Añadir servicios `rabbitmq` (con plugin de management), `mongo-audit` y `audit-service` a `docker-compose.yml` con red interna compartida y volúmenes persistentes para `rabbitmq` y `mongo-audit`.
- [x] Documentar todas las credenciales, URLs de conexión y `JWT_SECRET` en `.env.example` (sin hardcodear secretos).
- [x] Verificar que `docker compose config` valida correctamente la configuración.

## [x] Tarea 02: Rol `AUDITOR` y permisos de solo lectura en el Core — RF: 11, 12 — RNF: Seguridad
- [x] Añadir el valor `AUDITOR` al enum de roles en `Backend/` y actualizar el script/migración SQL en `database/`.
- [x] Actualizar `SecurityConfig` y las anotaciones `@PreAuthorize` en los controladores de incidencias para permitir `GET` (listado, mapa, detalle) al rol `AUDITOR` y devolver `403` en `POST`/`PUT`/`PATCH`/`DELETE`.
- [x] Añadir tests unitarios de seguridad RBAC verificando `GET` permitido y escritura denegada (`403`) para `AUDITOR`.

## [x] Tarea 03: Tabla `audit_outbox` y configuración RabbitMQ en el Core — Depende de Tarea 01 — RF: 1, 2, 3, 4, 5, 18 — RNF: Trazabilidad
- [x] Crear la tabla `audit_outbox` (`event_id` UUID único, `incident_public_id` UUID, `event_type`, `payload_json`, `status`, `created_at`, `sent_at`) y su entidad/repositorio JPA (`AuditOutboxEvent`, `AuditOutboxRepository`).
- [x] Añadir `spring-boot-starter-amqp` al `pom.xml` del Core y crear `RabbitConfig` con exchange topic durable (`urbanpulse.audit.exchange`) y `Jackson2JsonMessageConverter`.
- [x] Definir el DTO explícito de evento de auditoría con lista blanca de campos (`actorId`, `actorEmail`, `actorRole`, sin contraseñas, tokens ni datos de otros ciudadanos).

## [x] Tarea 04: Publicador outbox y los 5 disparadores de negocio en el Core — Depende de Tarea 03 — RF: 1, 2, 3, 4, 5, 16, 18 — RNF: Seguridad, Trazabilidad
- [x] Implementar `AuditEventPublisher` (`@Scheduled`) que envíe los eventos `PENDING` a `urbanpulse.audit.exchange` y los marque `SENT`, manteniendo `PENDING` si RabbitMQ falla sin bloquear la transacción de negocio.
- [x] Registrar el evento en `audit_outbox` en los 5 puntos de negocio: creación de incidencia (RF-1), cambio de estado (RF-2), cambio de prioridad (RF-3), asignación/reasignación (RF-4) y unificación de reportes (RF-5).
- [x] Añadir tests unitarios para los 5 disparadores (comprobando UUID y ausencia de datos confidenciales) y para `AuditEventPublisher` ante fallo de RabbitMQ.

## [x] Tarea 05: Estructura base, topología RabbitMQ y MongoDB en `audit-service` — Depende de Tarea 01 — RF: 7, 17 — RNF: Trazabilidad, Observabilidad
- [x] Crear el módulo Spring Boot 3 (Java 21) `audit-service/` con dependencias: `web`, `data-mongodb`, `amqp`, `security`, `actuator`, `micrometer-registry-prometheus` y `lombok`.
- [x] Declarar la topología RabbitMQ: cola durable `urbanpulse.audit.queue`, `DLX` (`urbanpulse.audit.dlx`) y `DLQ` (`urbanpulse.audit.dlq`) con `default-requeue-rejected: false`.
- [x] Crear `AuditEventDocument` en MongoDB con índice único en `eventId` (idempotencia) e índice compuesto `(incidentPublicId, occurredAt)`, y su repositorio correspondiente.

## [x] Tarea 06: Consumidor idempotente y manejo de errores hacia DLQ — Depende de Tarea 05 — RF: 7, 16, 17 — RNF: Observabilidad
- [x] Implementar `AuditEventListener` que valide los campos obligatorios del evento entrante, persista eventos válidos, ignore duplicados (`DuplicateKeyException`) y envíe eventos malformados a `urbanpulse.audit.dlq`.
- [x] Configurar logs estructurados en JSON incluyendo `incidentPublicId` y `eventId`.
- [x] Añadir tests unitarios de `AuditEventListener`: evento válido persistido, evento duplicado descartado idempotentemente y evento inválido rechazado hacia DLQ.

## [x] Tarea 07: Seguridad JWT, RBAC y endpoints REST de solo lectura en `audit-service` — Depende de Tarea 05 — RF: 6, 8, 9, 10, 13, 14, 15 — RNF: Seguridad, Trazabilidad
- [x] Implementar `JwtAuthenticationFilter` *stateless* compartiendo `JWT_SECRET` por variable de entorno, `SecurityConfig` con `hasAnyRole("AUDITOR", "ADMIN")`, respuestas `401`/`403` y CORS restringido.
- [x] Crear DTOs y mapper (`AuditEventDto`, `AuditSummaryDto`, `AuditEventMapper`) siguiendo la convención de desacoplamiento de entidades.
- [x] Exponer únicamente endpoints `GET`: `/api/v2/audit/events` (paginado y filtrable por `incidentPublicId`, actor, `eventType`, `from`, `to`), `/api/v2/audit/incidents/{publicId}/timeline` y `/api/v2/audit/summary` (sin endpoints de edición ni borrado).
- [x] Añadir tests `MockMvc` verificando `401` sin token, `403` para otros roles, `200` paginado/filtrado para `AUDITOR`/`ADMIN` y rechazo (`404`/`405`) en escritura.

## [x] Tarea 08: Frontend — Cliente API y permisos de solo lectura para `AUDITOR` — Depende de Tarea 02, Tarea 07 — RF: 8, 9, 11, 12 — RNF: Seguridad, Idioma
- [x] Crear `frontend/src/services/auditService.js` consumiendo `VITE_AUDIT_API_URL` y enviando el JWT en cada petición.
- [x] Añadir soporte del rol `AUDITOR` en rutas y navegación: permitir acceso de solo lectura al mapa/listado/detalle de incidencias, ocultar acciones de escritura y restringir la ruta del dashboard de auditoría a `AUDITOR` y `ADMIN`.
- [x] Añadir tests de visibilidad de rutas y navegación para `AUDITOR`, `ADMIN` y roles no autorizados.

## [x] Tarea 09: Frontend — `AuditDashboardPage.jsx` — Depende de Tarea 08 — RF: 6, 13, 14, 15 — RNF: Idioma
- [x] Crear `AuditDashboardPage.jsx` con textos íntegramente en español y mismo contenido para `AUDITOR` y `ADMIN` (sin acciones de edición ni borrado).
- [x] Implementar tarjetas resumen (total de eventos y desglose por tipo), tabla paginada con filtros (UUID de incidencia, actor, tipo de evento, rango de fechas) y estado vacío limpio (`total: 0`).
- [x] Implementar panel lateral/drawer de timeline cronológico al seleccionar una incidencia.
- [x] Añadir tests de componente cubriendo resumen, filtros, paginación y timeline, y pasar `npm run lint`.

## [x] Tarea 10: Observabilidad, verificación integral y resiliencia — Depende de Tarea 04, Tarea 06, Tarea 07, Tarea 09 — RF: 16, 17, 18 — RNF: Observabilidad
- [x] Exponer `/actuator/prometheus` en `audit-service` y configurar scraping de `audit-service` y métricas de RabbitMQ en `monitoring/` (si aplica).
- [ ] Ejecutar suites de tests del Core (`mvn test`), `audit-service` (`mvn test`) y Frontend (`npm test` y `npm run lint`).
- [ ] Realizar verificación manual con Docker Compose: parar `audit-service`, crear/actualizar una incidencia, volver a levantar `audit-service` y confirmar que el evento aparece en el dashboard.
- [x] Validar todos los criterios de aceptación de [spec.md](spec.md).

---
## Mantenimiento (checklist recurrente)

- [ ] Al añadir un nuevo tipo de evento auditable en el futuro, actualizar simultáneamente el DTO/outbox en el Core, la validación/mapeo en `audit-service` y los filtros del dashboard en frontend.
