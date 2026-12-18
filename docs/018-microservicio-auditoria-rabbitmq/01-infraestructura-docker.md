# Tarea 01: Infraestructura Docker y variables de entorno

## Resumen

Se ha añadido la infraestructura base necesaria para el microservicio de auditoría y el broker RabbitMQ en `docker-compose.yml`, junto con la documentación de variables de entorno en `.env.example`.

## Cambios realizados

### `docker-compose.yml`
- **`rabbitmq`** (`rabbitmq:3.13-management-alpine`): broker de mensajería con plugin de management en `15672` y AMQP en `5672`, volumen persistente `rabbitmq_data`, *healthcheck* (`rabbitmq-diagnostics -q ping`) y red `urbanpulse_network`.
- **`mongo-audit`** (`mongo:7`): base de datos MongoDB dedicada a auditoría expuesta en el puerto host `${AUDIT_MONGO_PORT:-27018}` (para evitar colisión con `external-mongo` en `27017`), volumen persistente `mongo_audit_data`, *healthcheck* (`mongosh`) y red `urbanpulse_network`.
- **`audit-service`**: servicio configurado bajo `profiles: ["audit"]` con `build: ./audit-service`, puerto `${AUDIT_SERVICE_PORT:-8082}`, variables de entorno de conexión a MongoDB, RabbitMQ, CORS y `JWT_SECRET`, y `depends_on` con `condition: service_healthy` sobre `rabbitmq` y `mongo-audit`. Usar `profiles` evita romper `docker compose up` antes de la Tarea 05.

### `.env.example`
- Se documentaron sin secretos reales:
  - RabbitMQ: `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_MANAGEMENT_PORT`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD`.
  - MongoDB de auditoría: `AUDIT_MONGO_PORT`, `AUDIT_MONGO_DB`, `AUDIT_MONGO_USER`, `AUDIT_MONGO_PASSWORD`, `AUDIT_MONGO_URI`.
  - Servicio y frontend: `AUDIT_SERVICE_PORT`, `AUDIT_CORS_ALLOWED_ORIGINS`, `VITE_AUDIT_API_URL`.
  - Seguridad compartida: `JWT_SECRET`.

## Verificación

- `docker compose config --quiet` finalizó con código `0` (sin errores).
