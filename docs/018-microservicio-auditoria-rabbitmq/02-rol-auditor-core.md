# Tarea 02 — Rol `AUDITOR` y permisos de solo lectura en el Core

## Resumen de cambios

Se ha añadido soporte para el rol `AUDITOR` en el backend Core de UrbanPulse con acceso de solo lectura sobre las incidencias:

- **`Backend/src/main/java/org/bulbaseros/entity/RolUsuario.java`**: Se incorporó el valor `AUDITOR` al enum de roles.
- **`database/init/diagramUrbanPulse.sql`**: Se actualizó la restricción `CHECK` de la columna `users.role` para incluir `'AUDITOR'`.
- **`Backend/src/main/java/org/bulbaseros/service/IncidentService.java`**: Se incluyó `RolUsuario.AUDITOR` en `INTERNAL_ROLES` para que los auditores puedan aplicar filtros operativos en consultas de solo lectura.
- **`Backend/src/main/java/org/bulbaseros/config/SecurityConfig.java`**: Se actualizó la regla perimetral de `/api/incidents/**`, `/api/v1/incidents/**` y `/api/v2/incidents/**` para permitir peticiones `GET`/`HEAD`/`OPTIONS` al rol `AUDITOR` y devolver `403 Forbidden` en cualquier operación de escritura (`POST`, `PUT`, `PATCH`, `DELETE`), manteniendo intacto el comportamiento del resto de roles.
- **`Backend/src/test/java/org/bulbaseros/config/SecurityConfigTest.java`**: Se añadieron pruebas RBAC para `AUDITOR` verificando que `GET` de listado, mapa y detalle están permitidos y que `POST`, `PUT`, `PATCH` y `DELETE` devuelven `403 Forbidden`.
