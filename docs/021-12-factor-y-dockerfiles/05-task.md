# Feature 021 — T05: Dockerfiles y `.dockerignore` de Backend y external-data-service

**Fecha:** 2026-12-31
**Rama:** `chore/125-12-factor-dockerfiles`
**Estado:** implementación completada e imágenes construidas y verificadas; validación de criterios de aceptación de `spec.md` pendiente (reservada a fase posterior).

## Alcance ejecutado

Se ha implementado exclusivamente la tarea **T05** del plan de la feature 021 (`features/021-12-factor-y-dockerfiles/tasks.md`), sin tocar el frontend, `docker-compose.yml`, `.env.example` ni documentación de despliegue.

## Cambios por subtarea

### 1. `Backend/Dockerfile`

- Build multi-stage con `maven:3.9.9-eclipse-temurin-21` que ejecuta `mvn clean package -DskipTests` tras copiar `pom.xml` y `src`.
- Runtime con `eclipse-temurin:21-jre-alpine`.
- Usuario no root `app:app` (`addgroup -S app && adduser -S app -G app`), con `/app` y `/app/uploads` propiedad del usuario para el volumen de archivos.
- Copia del artefacto `Backend-0.1.0.jar` como `app.jar`.
- `EXPOSE 8080`.
- `HEALTHCHECK` con `wget` sobre `http://localhost:${SERVER_PORT:-8080}/actuator/health`.
- `ENTRYPOINT ["java", "-jar", "app.jar"]`.

### 2. `external-data-service/Dockerfile`

- Build multi-stage equivalente con `maven:3.9.9-eclipse-temurin-21` y `mvn clean package -DskipTests`.
- Runtime `eclipse-temurin:21-jre-alpine` con usuario no root `app:app`.
- Copia del artefacto `external-data-service-0.1.0.jar` como `app.jar`.
- `EXPOSE 8081`.
- `HEALTHCHECK` con `wget` sobre `http://localhost:${SERVER_PORT:-8081}/actuator/health`.
- `ENTRYPOINT ["java", "-jar", "app.jar"]`.

### 3. `.dockerignore`

Creados `Backend/.dockerignore` y `external-data-service/.dockerignore` excluyendo `target/`, `.git/`, `.gitignore`, `.env`, `.env.*`, `uploads/`, logs, `coverage/` y directorios de IDE.

## Verificación

- `docker build -t urbanpulse-backend:t05 Backend`: **BUILD SUCCESS**.
- `docker build -t urbanpulse-external-data-service:t05 external-data-service`: **BUILD SUCCESS**.
- Inspección de imágenes:
  - Ejecución como `uid=100(app) gid=101(app)`.
  - `/app` solo contiene `app.jar` (y `uploads/` en Backend); ningún archivo `.env*` aparece en la imagen.
  - `ExposedPorts`: `8080/tcp` en Backend y `8081/tcp` en external-data-service.
  - `HEALTHCHECK` registrado en ambos con `wget` sobre `/actuator/health` y puerto por defecto configurable por `SERVER_PORT`.
- Casilla principal de T05 y casilla de validación contra criterios de aceptación de `spec.md` permanecen sin marcar.

## Siguiente paso

T06: Dockerfile, Nginx y configuración en arranque del frontend.
