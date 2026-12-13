# Tarea 06 — Controladores REST y seguridad RBAC

**Feature:** 017 — Unificación de reportes ciudadanos en incidencias normalizadas
**Fecha:** 2026-12-13
**Rama:** `feature/017-unificacion-reportes-ciudadanos`
**Requisitos cubiertos:** RF-5, RF-6, RF-7, RF-8, RF-9 · RNF Privacidad, Rendimiento

## Objetivo

Exponer las operaciones de revisión de reportes únicamente a operadores y administradores, manteniendo el seguimiento ciudadano accesible al usuario autenticado.

## Archivos modificados

| Archivo | Cambio |
| :--- | :--- |
| `Backend/src/main/java/org/bulbaseros/controller/v2/IncidentControllerV2.java` | Endpoints de listado, confirmación y desvinculación con `@PreAuthorize("hasAnyRole('OPERATOR', 'ADMIN')")`. |
| `Backend/src/main/java/org/bulbaseros/config/SecurityConfig.java` | Reglas explícitas para `GET/POST /api/v2/incidents/*/reports...` y sus alias v1. |

## Decisiones tomadas

- **Doble protección:** anotación `@PreAuthorize` en el controlador y matcher en `SecurityConfig`; si una capa cambia, la otra sigue bloqueando.
- **Respuesta de servicio no disponible:** si el servicio de reportes no está inyectado se devuelve `503`, coherente con el resto del controlador v2.
- **Contrato v2:** se mantienen IDs públicos UUID en rutas y respuestas.
- **Compatibilidad:** se protegen también las rutas v1 equivalentes aunque la implementación activa sea v2.

## Comandos ejecutados

```bash
cd Backend
~/.m2/wrapper/dists/apache-maven-3.8.4-bin/52ccbt68d252mdldqsfsn03jlf/apache-maven-3.8.4/bin/mvn -q -DskipTests compile
```

## Resultado

Compilación correcta. La verificación de `403 Forbidden` para ciudadanos se añade en la Tarea 07.

## Problemas encontrados

- Ninguno.
