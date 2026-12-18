# 018 — Servicio de auditoría, broker RabbitMQ, rol AUDITOR y dashboard — Tareas

_Checklist accionable derivada del [plan.md](plan.md) y la [spec.md](spec.md). Tareas principales y subtareas pequeñas y concretas; marca `[x]` al completarlas._

## [x] Tarea 01: Infraestructura Docker y variables de entorno — RNF: Seguridad, Observabilidad
- [x] Añadir servicios `rabbitmq` (con plugin de management), `mongo-audit` y `audit-service` a `docker-compose.yml` con red interna compartida y volúmenes persistentes para `rabbitmq` y `mongo-audit`.
- [x] Documentar todas las credenciales, URLs de conexión y `JWT_SECRET` en `.env.example` (sin hardcodear secretos).
- [x] Verificar que `docker compose config` valida correctamente la configuración.

## [ ] Tarea 02: Rol `AUDITOR` y permisos de solo lectura en el Core — RF: 11, 12 — RNF: Seguridad
- [ ] Añadir el valor `AUDITOR` al enum de roles en `Backend/` y actualizar el script/migración SQL en `database/`.
- [ ] Actualizar `SecurityConfig` y las anotaciones `@PreAuthorize` en los controladores de incidencias para permitir `GET` (listado, mapa, detalle) al rol `AUDITOR` y devolver `403` en `POST`/`PUT`/`PATCH`/`DELETE`.
- [ ] Añadir tests unitarios de seguridad RBAC verificando `GET` permitido y escritura denegada (`403`) para `AUDITOR`.

## [ ] Tarea 03: Tabla `audit_outbox` y configuración RabbitMQ en el Core — Depende de Tarea 01 — RF: 1, 2, 3, 4, 5, 18 — RNF: Trazabilidad
- [ ] Crear la tabla `audit_outbox` (`event_id` UUID único, `incident_public_id` UUID, `event_type`, `payload_json`, `status`, `created_at`, `sent_at`) y su entidad/repositorio JPA (`AuditOutboxEvent`, `AuditOutboxRepository`).
- [ ] Añadir `spring-boot-starter-amqp` al `pom.xml` del Core y crear `RabbitConfig` con exchange topic durable (`urbanpulse.audit.exchange`) y `Jackson2JsonMessageConverter`.
- [ ] Definir el DTO explícito de evento de auditoría con lista blanca de campos (`actorId`, `actorEmail`, `actorRole`, sin contraseñas, tokens ni datos de otros ciudadanos).

## [ ] Tarea 04: Publicador outbox y los 5 disparadores de negocio en el Core — Depende de Tarea 03 — RF: 1, 2, 3, 4, 5, 16, 18 — RNF: Seguridad, Trazabilidad
- [ ] Implementar `AuditEventPublisher` (`@Scheduled`) que envíe los eventos `PENDING` a `urbanpulse.audit.exchange` y los marque `SENT`, manteniendo `PENDING` si RabbitMQ falla sin bloquear la transacción de negocio.
- [ ] Registrar el evento en `audit_outbox` en los 5 puntos de negocio: creación de incidencia (RF-1), cambio de estado (RF-2), cambio de prioridad (RF-3), asignación/reasignación (RF-4) y unificación de reportes (RF-5).
- [ ] Añadir tests unitarios para los 5 disparadores (comprobando UUID y ausencia de datos confidenciales) y para `AuditEventPublisher` ante fallo de RabbitMQ.

## [ ] Tarea 05: Estructura base, topología RabbitMQ y MongoDB en `audit-service` — Depende de Tarea 01 — RF: 7, 17 — RNF: Trazabilidad, Observabilidad
- [ ] Crear el módulo Spring Boot 3 (Java 21) `audit-service/` con dependencias: `web`, `data-mongodb`, `amqp`, `security`, `actuator`, `micrometer-registry-prometheus` y `lombok`.
- [ ] Declarar la topología RabbitMQ: cola durable `urbanpulse.audit.queue`, `DLX` (`urbanpulse.audit.dlx`) y `DLQ` (`urbanpulse.audit.dlq`) con `default-requeue-rejected: false`.
- [ ] Crear `AuditEventDocument` en MongoDB con índice único en `eventId` (idempotencia) e índice compuesto `(incidentPublicId, occurredAt)`, y su repositorio correspondiente.

## [ ] Tarea 06: Consumidor idempotente y manejo de errores hacia DLQ — Depende de Tarea 05 — RF: 7, 16, 17 — RNF: Observabilidad
- [ ] Implementar `AuditEventListener` que valide los campos obligatorios del evento entrante, persista eventos válidos, ignore duplicados (`DuplicateKeyException`) y envíe eventos malformados a `urbanpulse.audit.dlq`.
- [ ] Configurar logs estructurados en JSON incluyendo `incidentPublicId` y `eventId`.
- [ ] Añadir tests unitarios de `AuditEventListener`: evento válido persistido, evento duplicado descartado idempotentemente y evento inválido rechazado hacia DLQ.

## [ ] Tarea 07: Seguridad JWT, RBAC y endpoints REST de solo lectura en `audit-service` — Depende de Tarea 05 — RF: 6, 8, 9, 10, 13, 14, 15 — RNF: Seguridad, Trazabilidad
- [ ] Implementar `JwtAuthenticationFilter` *stateless* compartiendo `JWT_SECRET` por variable de entorno, `SecurityConfig` con `hasAnyRole("AUDITOR", "ADMIN")`, respuestas `401`/`403` y CORS restringido.
- [ ] Crear DTOs y mapper (`AuditEventDto`, `AuditSummaryDto`, `AuditEventMapper`) siguiendo la convención de desacoplamiento de entidades.
- [ ] Exponer únicamente endpoints `GET`: `/api/v2/audit/events` (paginado y filtrable por `incidentPublicId`, actor, `eventType`, `from`, `to`), `/api/v2/audit/incidents/{publicId}/timeline` y `/api/v2/audit/summary` (sin endpoints de edición ni borrado).
- [ ] Añadir tests `MockMvc` verificando `401` sin token, `403` para otros roles, `200` paginado/filtrado para `AUDITOR`/`ADMIN` y rechazo (`404`/`405`) en escritura.

## [ ] Tarea 08: Frontend — Cliente API y permisos de solo lectura para `AUDITOR` — Depende de Tarea 02, Tarea 07 — RF: 8, 9, 11, 12 — RNF: Seguridad, Idioma
- [ ] Crear `frontend/src/services/auditService.js` consumiendo `VITE_AUDIT_API_URL` y enviando el JWT en cada petición.
- [ ] Añadir soporte del rol `AUDITOR` en rutas y navegación: permitir acceso de solo lectura al mapa/listado/detalle de incidencias, ocultar acciones de escritura y restringir la ruta del dashboard de auditoría a `AUDITOR` y `ADMIN`.
- [ ] Añadir tests de visibilidad de rutas y navegación para `AUDITOR`, `ADMIN` y roles no autorizados.

## [ ] Tarea 09: Frontend — `AuditDashboardPage.jsx` — Depende de Tarea 08 — RF: 6, 13, 14, 15 — RNF: Idioma
- [ ] Crear `AuditDashboardPage.jsx` con textos íntegramente en español y mismo contenido para `AUDITOR` y `ADMIN` (sin acciones de edición ni borrado).
- [ ] Implementar tarjetas resumen (total de eventos y desglose por tipo), tabla paginada con filtros (UUID de incidencia, actor, tipo de evento, rango de fechas) y estado vacío limpio (`total: 0`).
- [ ] Implementar panel lateral/drawer de timeline cronológico al seleccionar una incidencia.
- [ ] Añadir tests de componente cubriendo resumen, filtros, paginación y timeline, y pasar `npm run lint`.

## [ ] Tarea 10: Observabilidad, verificación integral y resiliencia — Depende de Tarea 04, Tarea 06, Tarea 07, Tarea 09 — RF: 16, 17, 18 — RNF: Observabilidad
- [ ] Exponer `/actuator/prometheus` en `audit-service` y configurar scraping de `audit-service` y métricas de RabbitMQ en `monitoring/` (si aplica).
- [ ] Ejecutar suites de tests del Core (`mvn test`), `audit-service` (`mvn test`) y Frontend (`npm test` y `npm run lint`).
- [ ] Realizar verificación manual con Docker Compose: parar `audit-service`, crear/actualizar una incidencia, volver a levantar `audit-service` y confirmar que el evento aparece en el dashboard.
- [ ] Validar todos los criterios de aceptación de [spec.md](spec.md).

---
## Mantenimiento (checklist recurrente)

- [ ] Al añadir un nuevo tipo de evento auditable en el futuro, actualizar simultáneamente el DTO/outbox en el Core, la validación/mapeo en `audit-service` y los filtros del dashboard en frontend.
