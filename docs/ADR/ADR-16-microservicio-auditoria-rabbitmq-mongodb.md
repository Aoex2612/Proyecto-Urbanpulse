# ADR-16 — Microservicio de Auditoría con RabbitMQ, MongoDB, Outbox y Rol AUDITOR

- **Estado:** Propuesto
- **Fecha:** 2026-12-18
- **Autores:** Equipo UrbanPulse (Bulbaseros)
- **Relacionado con:** [DD-013](../SWDD/DD-013-evolucion-arquitectonica-requisitos-finalizacion.md), [ADR-02](ADR-02-autenticacion-jwt-bcrypt-rbac.md), [ADR-05](ADR-05-trazabilidad-inmutable-auditoria-estados.md), [ADR-12](ADR-12-identificadores-publicos-uuid-y-versionado-api-v2.md), [ADR-15](ADR-15-microservicio-datos-externos-aemet-emt.md), [Spec 018](../../features/018-microservicio-auditoria-rabbitmq/spec.md)

## Contexto
UrbanPulse necesita evolucionar desde una auditoría acoplada en PostgreSQL (`status_changes`) hacia un microservicio independiente de auditoría que registre de forma inmutable los 5 eventos clave de las incidencias (creación, cambio de estado, cambio de prioridad, asignación/reasignación y unificación de reportes), garantizando trazabilidad por `public_id` (UUID), acceso exclusivo para `AUDITOR` y `ADMIN`, resiliencia ante fallos del broker o del propio microservicio e idempotencia en el consumo.

## Decisión
1. **Microservicio independiente (`audit-service`) en Spring Boot + MongoDB:**
   - Persiste eventos *append-only* en una colección `audit_events` con índice único sobre `eventId` (UUID) para garantizar **idempotencia** ante reentregas.
   - Índice por `incidentPublicId` + `occurredAt` para acelerar la consulta del timeline y filtros paginados.
   - No expone endpoints de modificación ni borrado (`PUT`/`PATCH`/`DELETE`).
2. **Broker RabbitMQ (`spring-boot-starter-amqp`):**
   - Exchange `urbanpulse.audit.exchange` (topic, durable).
   - Cola principal `urbanpulse.audit.queue` (durable) con *Dead Letter Exchange* (`urbanpulse.audit.dlx`) y *Dead Letter Queue* (`urbanpulse.audit.dlq`) para aislar mensajes corruptos o inválidos sin bloquear el consumo.
   - Mensajes persistentes en JSON (`Jackson2JsonMessageConverter`).
3. **Resiliencia en el Core mediante Outbox simple en PostgreSQL:**
   - Cuando ocurre cualquiera de los 5 eventos de negocio, el Core inserta un registro en la tabla `audit_outbox` dentro de la misma transacción (o marca el evento como `PENDING`).
   - Un publicador programado (`@Scheduled`) envía los eventos pendientes a RabbitMQ y los marca como `SENT`. Si RabbitMQ cae, el Core sigue operando y los eventos se reenvían al restablecerse la conexión.
4. **Seguridad *stateless* compartida y rol `AUDITOR`:**
   - `audit-service` valida el mismo JWT firmado (`JWT_SECRET` vía `.env`) que emite el Core y aplica RBAC estricto (`hasAnyRole("AUDITOR", "ADMIN")`).
   - En el Core se añade el rol `AUDITOR` con permisos exclusivamente de lectura sobre incidencias/mapa (`GET`) y denegación (`403`) en cualquier operación de escritura.
   - Los eventos incluyen únicamente datos básicos del actor (`actorId`, `actorEmail` o `actorRole`), nunca contraseñas, tokens ni datos personales de terceros ciudadanos en unificaciones.
5. **Observabilidad:**
   - Logs estructurados en JSON con `incidentPublicId` y `eventId` en ambos servicios.
   - Métricas vía Actuator/Micrometer expuestas a Prometheus (incluyendo métricas de RabbitMQ).

## Alternativas descartadas
- **Llamadas REST síncronas Core → Auditoría:** Acoplan disponibilidad y latencia; una caída de Auditoría bloquearía o perdería eventos en el Core.
- **Redis Streams como broker:** No usamos Redis en la arquitectura base (`DD-013`) y RabbitMQ ofrece DLQ, colas duraderas y panel web visual de serie.
- **PostgreSQL adicional para Auditoría:** MongoDB encaja mejor con eventos heterogéneos *append-only* y es uno de los dos motores que ya domina el equipo (`DD-013`).
- **Publicación directa sin Outbox:** Si RabbitMQ está caído en el instante de la transacción, se perdería el evento de auditoría.

## Consecuencias
- **Positivas:** Desacoplamiento total entre el Core y Auditoría, tolerancia a fallos en ambos sentidos (Outbox + colas duraderas + DLQ), idempotencia garantizada y separación estricta de permisos con `AUDITOR`.
- **Negativas:** Dos contenedores adicionales en `docker-compose.yml` (`rabbitmq`, `mongo-audit` y `audit-service`) y mayor complejidad de despliegue/variables de entorno.
