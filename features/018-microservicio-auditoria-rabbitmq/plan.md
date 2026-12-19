# 018 — Servicio de auditoría, broker RabbitMQ, rol AUDITOR y dashboard — Plan

_Cómo se implementa lo descrito en [spec.md](spec.md). Respeta la `constitution/` y se apoya en [ADR-16](../../docs/ADR/ADR-16-microservicio-auditoria-rabbitmq-mongodb.md)._

## Enfoque

Desacoplar la auditoría del monolito Spring Boot creando un microservicio independiente (`audit-service`) respaldado por MongoDB y alimentado de forma asíncrona mediante RabbitMQ. El Core mantiene la operativa sin bloqueos registrando los 5 eventos acordados en una tabla `audit_outbox` en PostgreSQL y publicándolos mediante una tarea programada. El nuevo rol `AUDITOR` se añade al modelo RBAC del Core (solo lectura de incidencias) y comparte el acceso al dashboard de auditoría con `ADMIN`, validando el mismo JWT *stateless* en ambos servicios.

## Implementación

_Pasos técnicos concretos, en orden. Indica los archivos/módulos que se tocan._

1. **Infraestructura Docker y configuración de entorno** — `docker-compose.yml`, `.env.example`:
   - Añadir servicios `rabbitmq` (con plugin de management), `mongo-audit` y `audit-service` con credenciales y secretos vía variables de entorno.
   - Red interna compartida y volúmenes persistentes para `rabbitmq` y `mongo-audit`.

2. **Rol `AUDITOR` y permisos de solo lectura en el Core** — `Backend/`:
   - Añadir `AUDITOR` al enum de roles y migración/script SQL en `database/`.
   - Actualizar configuración de Spring Security (`SecurityConfig`) y `@PreAuthorize` para que `AUDITOR` tenga acceso `GET` a listados, mapa y detalle de incidencias, y reciba `403` en cualquier `POST`/`PUT`/`PATCH`/`DELETE`.

3. **Publicación de eventos con Outbox en el Core** — `Backend/`:
   - Crear entidad `AuditOutboxEvent`, repositorio `AuditOutboxRepository` y tabla `audit_outbox` (`event_id` UUID único, `incident_public_id` UUID, `event_type`, `payload_json`, `status`, `created_at`, `sent_at`).
   - Configurar `RabbitMQ` (`spring-boot-starter-amqp`, `RabbitConfig`: exchange topic durable, `Jackson2JsonMessageConverter`).
   - Crear `AuditEventPublisher` (`@Scheduled`) que reenvíe eventos `PENDING` a `urbanpulse.audit.exchange` y los marque `SENT` sin bloquear transacciones de negocio.
   - Invocar el registro de outbox en los 5 puntos de negocio: creación, cambio de estado, cambio de prioridad, asignación/reasignación y unificación de reportes (incluyendo solo datos básicos del actor).

4. **Microservicio de Auditoría (`audit-service`)** — `audit-service/` (nuevo módulo Spring Boot):
   - Configuración Maven/Spring Boot 3 (Java 21), `spring-boot-starter-web`, `spring-boot-starter-data-mongodb`, `spring-boot-starter-amqp`, `spring-boot-starter-security`, `spring-boot-starter-actuator`, `micrometer-registry-prometheus`, `lombok`.
   - Topología RabbitMQ: cola durable `urbanpulse.audit.queue`, DLX `urbanpulse.audit.dlx` y DLQ `urbanpulse.audit.dlq`.
   - Documento MongoDB `AuditEventDocument` con índice único en `eventId` (idempotencia) e índice compuesto `(incidentPublicId, occurredAt)`.
   - Consumidor `AuditEventListener` que valida campos obligatorios, ignora duplicados (`DuplicateKeyException`) y envía inválidos a DLQ.
   - Seguridad *stateless* JWT (`JwtAuthenticationFilter` compartiendo `JWT_SECRET`), RBAC `hasAnyRole("AUDITOR", "ADMIN")`, respuestas `401`/`403` y CORS restringido.
   - Capa de DTOs y mappers (`AuditEventDto`, `AuditSummaryDto`, `AuditEventMapper`).
   - Endpoints REST **solo lectura**:
     - `GET /api/v2/audit/events` (paginado, filtros: `incidentPublicId`, `actorId`/`actorEmail`, `eventType`, `from`, `to`).
     - `GET /api/v2/audit/incidents/{publicId}/timeline` (cronología ordenada por `occurredAt`).
     - `GET /api/v2/audit/summary` (total de eventos y desglose por tipo).
   - Logs estructurados en JSON incluyendo `incidentPublicId` y `eventId`.

5. **Frontend: ruta protegida y Dashboard de Auditoría** — `frontend/`:
   - Servicio cliente `auditService.js` (consume `VITE_AUDIT_API_URL` enviando el JWT).
   - Añadir soporte del rol `AUDITOR` en rutas/navegación (solo lectura en mapa/incidencias; ocultar acciones de escritura).
   - Nueva página `AuditDashboardPage.jsx` accesible únicamente a `AUDITOR` y `ADMIN`:
     - Tarjetas resumen: total de eventos y desglose por tipo.
     - Tabla paginada con filtros (UUID de incidencia, actor, tipo de evento, rango de fechas).
     - Drawer/panel lateral de timeline cronológico al seleccionar una incidencia.

6. **Observabilidad** — `monitoring/` (si existe en el repo) y `application.yml`:
   - Exponer `/actuator/prometheus` en `audit-service` y habilitar scraping de `audit-service` y métricas de RabbitMQ en Prometheus.

## Decisiones

- **RabbitMQ como broker con DLQ** — Elegido en [ADR-16](../../docs/ADR/ADR-16-microservicio-auditoria-rabbitmq-mongodb.md); ofrece colas duraderas, DLQ de serie y panel visual para el equipo. *Descartado:* REST directo (acopla disponibilidad) y Redis Streams (no se usa Redis en el stack base).
- **MongoDB propio para `audit-service`** — Encaja con eventos *append-only* y es tecnología conocida por el equipo. *Descartado:* compartir la PostgreSQL del Core (rompe aislamiento).
- **Outbox simple en PostgreSQL** — Evita perder eventos si RabbitMQ está caído sin bloquear el alta/gestión de incidencias. *Descartado:* publicación *fire-and-forget* directa a RabbitMQ.
- **Idempotencia por índice único en `eventId`** — Evita duplicados ante reintentos o reinicios del consumidor.
- **JWT *stateless* compartido (`JWT_SECRET` por `.env`)** — Mantiene el mismo mecanismo de `ADR-02` sin introducir un servidor de identidad adicional.

## Riesgos

- **Desfase de configuración `JWT_SECRET` o CORS entre Core y `audit-service`** — Documentar en `.env.example` y validar con test de integración que tokens válidos e inválidos se comporten igual en ambos servicios.
- **Mensajes malformados en RabbitMQ** — Mitigado con validación en consumidor y enrutado a `urbanpulse.audit.dlq` con `default-requeue-rejected: false`.
- **Exposición accidental de datos confidenciales en `payload_json`** — Definir un DTO de evento explícito en el Core (lista blanca de campos: `actorId`, `actorEmail`, `actorRole`, sin contraseña ni datos de otros ciudadanos en unificaciones).
- **Primera integración con microservicios + RabbitMQ del equipo** — Mantener la estructura de paquetes análoga a `Backend/` y dividir la implementación en tareas pequeñas (`tasks.md`).

## Estrategia de tests

- **Core (`Backend/`):**
  - Tests unitarios de seguridad RBAC: `AUDITOR` accede a `GET` de incidencias y recibe `403` en operaciones de escritura.
  - Tests unitarios de `AuditEventPublisher` y de los 5 disparadores de negocio verificando la creación del registro en `audit_outbox` con UUID y datos básicos del actor (sin datos confidenciales).
  - Test de comportamiento cuando RabbitMQ falla: el evento permanece en `PENDING` y la operación principal termina correctamente.
- **Microservicio (`audit-service/`):**
  - Tests unitarios de `AuditEventListener`: evento válido se persiste, evento duplicado se ignora idempotente, evento inválido se rechaza hacia DLQ.
  - Tests de controlador (`MockMvc`) verificando `401` sin token, `403` para roles distintos de `AUDITOR`/`ADMIN`, `200` paginado/filtrado para `AUDITOR` y `ADMIN`, y ausencia de endpoints de escritura (`405`/`404`).
- **Frontend (`frontend/`):**
  - Tests de componente de `AuditDashboardPage` (resumen, filtros, paginación y timeline) y de visibilidad de rutas para `AUDITOR` vs `ADMIN` vs `OPERATOR`/`CITIZEN`.
  - Verificación de lint (`npm run lint`) y suite (`npm test`).
- **Verificación manual de resiliencia (Docker Compose):**
  - Parar `audit-service`, crear/actualizar una incidencia, volver a levantar `audit-service` y comprobar que el evento aparece en el dashboard.
