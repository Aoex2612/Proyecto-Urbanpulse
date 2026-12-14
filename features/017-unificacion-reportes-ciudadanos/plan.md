# 020 — Unificación de reportes ciudadanos en incidencias normalizadas con trazabilidad — Plan

_Cómo se implementa lo descrito en `spec.md`. Debe respetar la `constitution/`._

## Enfoque

Separar en el backend (Spring Boot + PostgreSQL) y en el frontend (React) el **Reporte Ciudadano** (`N`) de la **Incidencia Normalizada** (`1`). Al recibir un nuevo reporte, el motor de detección buscará una incidencia normalizada activa coincidente en zona, ventana temporal y categoría: si existe, vinculará el reporte automáticamente e incrementará el contador; si no existe (o las existentes están resueltas, cerradas o rechazadas), creará una nueva incidencia normalizada. El operador podrá revisar las unificaciones (confirmar o desvincular) desde el detalle de la incidencia, y los ciudadanos verán sus incidencias consolidadas en *"Mis incidencias"* con privacidad garantizada mediante DTOs específicos.

## Implementación

1. **Persistencia y modelo de datos** — `database/diagramUrbanPulse.sql` y `Backend/src/main/java/org/bulbaseros/model/`:
   - Crear la entidad `CitizenReport` (autor, descripción, coordenadas, fecha, fotografías, referencia `@ManyToOne` a `Incident`, estado de revisión de unificación).
   - Actualizar `Incident` para incluir el contador de reportes (`reportCount`) y la relación `@OneToMany` con `CitizenReport`.
   - Incluir migración versionada (idempotente, apta para bases existentes además de `database/init/diagramUrbanPulse.sql`) para generar el `CitizenReport` inicial de las incidencias existentes, poblar `report_count` y reasociar los adjuntos históricos mediante `attachments.citizen_report_id`.
   - Crear `CitizenReportRepository` en `Backend/src/main/java/org/bulbaseros/repository/` con consultas paginadas por `incidentId` y consultas por `reporterId`.

2. **DTOs y Mappers** — `Backend/src/main/java/org/bulbaseros/dto/` y `Backend/src/main/java/org/bulbaseros/mappers/`:
   - Crear `CitizenReportDTO` (vista completa para operador) y `MyIncidentDTO` (vista ciudadana sin datos ni evidencias de otros reportantes).
   - Crear `CitizenReportMapper` y actualizar `IncidentMapper` para exponer `reportCount` y evitar exponer entidades JPA en controladores.

3. **Lógica de negocio y unificación** — `Backend/src/main/java/org/bulbaseros/service/`:
   - Actualizar el servicio de creación de incidencias/reportes para:
     - Buscar incidencia normalizada **activa** (excluyendo `RESOLVED`, `CLOSED`, `REJECTED`) por zona, ventana temporal y categoría.
     - Vincular el reporte automáticamente si hay coincidencia o crear nueva `Incident` si no la hay, garantizando exclusión mutua a nivel de base de datos (bloqueo en BD o clave atómica de normalización, nunca `synchronized` en JVM) para soportar múltiples réplicas.
     - Emitir evento de auditoría en cada unificación automática.
   - Añadir métodos de revisión de operador:
     - Listar reportes vinculados paginados por `incidentId`.
     - Confirmar unificación de un reporte.
     - Desvincular reporte (creando nueva `Incident` o moviendo a otra activa, actualizando contadores, protegiendo la incidencia origen mediante bloqueo pesimista o operación condicional atómica para impedir dejarla sin reportes ante concurrencia, y emitiendo evento de auditoría).
   - Adaptar el servicio de *"Mis incidencias"* para devolver incidencias donde el usuario tenga al menos un reporte vinculado.
   - Adaptar el servicio de notificaciones para notificar sin duplicados a todos los reportantes distintos de una `Incident` cuando cambie su estado.

4. **Controladores REST** — `Backend/src/main/java/org/bulbaseros/controller/`:
   - Exponer endpoint paginado de reportes vinculados para operador.
   - Exponer endpoints de confirmación y desvinculación de reportes para operador (protegidos por RBAC).
   - En la subida de adjuntos con `reportId` (`IncidentControllerV2` / `AttachmentService`), pasar la autenticación del usuario al servicio y exigir que sea el autor del reporte, salvo para roles `OPERATOR` o `ADMIN`.

5. **Interfaz de usuario** — `frontend/src/`:
   - En el detalle de incidencia para **operador**: mostrar el contador total de reportes y una sección paginada con los reportes vinculados (autor, fecha, descripción, fotos) y acciones de *Confirmar* / *Desvincular*.
   - En *"Mis incidencias"* para **ciudadano**: mostrar las incidencias consolidadas con su estado actual y únicamente los datos del propio reporte.

## Decisiones

- **Separación en dos entidades (`Incident` y `CitizenReport`)** — Documentado en [ADR-020](../../docs/ADR/ADR-020-unificacion-reportes-ciudadanos.md). Se descartó usar autorreferencia en una sola tabla para no mezclar ciclo de vida operativo con evidencias individuales y facilitar el aislamiento de privacidad.
- **Unificación automática optimista con revisión posterior del operador** — Reduce la fricción en el alta ciudadana y conserva todas las evidencias desde el primer momento, permitiendo al operador confirmar o corregir falsos positivos. La exclusión mutua en base de datos está documentada en [ADR-021](../../docs/ADR/ADR-021-exclusion-mutua-unificacion-reportes.md).
- **Exclusión de incidencias resueltas, cerradas o rechazadas en la unificación** — Garantiza que una reincidencia o un rechazo erróneo genere una nueva incidencia normalizada trazable.

## Riesgos

- **Condiciones de carrera en reportes simultáneos** — Dos reportes concurrentes (incluso en distintas réplicas del backend) podrían crear dos incidencias normalizadas duplicadas o desajustar `reportCount`. *Mitigación:* exclusión mutua a nivel de base de datos (advisory lock / bloqueo pesimista o clave atómica de normalización) y actualización atómica del contador.
- **Fuga de datos personales entre ciudadanos** — Exponer accidentalmente reportes de terceros en *"Mis incidencias"* o permitir asociar adjuntos a reportes ajenos. *Mitigación:* DTO específico para ciudadano que no incluye la colección de reportes de otros usuarios, validación de propiedad del `CitizenReport` al subir adjuntos (salvo `OPERATOR`/`ADMIN`) y tests de autorización/privacidad.
- **Incidencia activa huérfana tras desvinculación** — Dos solicitudes concurrentes podrían desvincular los últimos reportes y dejar la incidencia origen sin reportes. *Mitigación:* bloqueo pesimista sobre la incidencia origen o operación condicional atómica en base de datos antes de mover el reporte.
- **Múltiples incidencias activas coincidentes** — El motor de detección encuentra más de una incidencia activa en zona, ventana y categoría. *Mitigación:* aplicar un criterio determinista de desempate (por ejemplo, menor distancia geográfica y, en caso de empate, la más reciente).
- **Re-asociación de adjuntos multimedia al desvincular** — Las fotografías del reporte deben seguir vinculadas al reporte original sin quedar huérfanas ni duplicarse innecesariamente al cambiar de incidencia. *Mitigación:* asociar los adjuntos al `CitizenReport` (o actualizar su referencia de incidencia de forma atómica al desvincular).

## Estrategia de tests

- **Tests unitarios (JUnit + Mockito):**
  - Unificación automática ante coincidencia con incidencia activa vs. creación de nueva incidencia si está resuelta/cerrada/rechazada.
  - Confirmación y desvinculación de reportes por operador (incluyendo el caso límite de último reporte).
  - Emisión de eventos de auditoría en unificación y desvinculación.
  - Notificaciones a múltiples reportantes sin duplicados por usuario.
- **Tests de integración / repositorio:**
  - Consultas paginadas de reportes vinculados y filtrado de *"Mis incidencias"* por reportante.
  - Prueba de concurrencia simulada con reportes simultáneos para verificar la unicidad de la incidencia normalizada y la consistencia de `reportCount`.
- **Tests de controlador / seguridad:**
  - Verificar que un ciudadano no puede acceder al listado completo de reportes de operador (403 Forbidden) y que en *"Mis incidencias"* no recibe datos de otros autores.
- **Frontend:**
  - Tests de componentes para el listado paginado de reportes y acciones de confirmar/desvincular en vista operador, así como para la vista de *"Mis incidencias"* del ciudadano, y verificación con `npm run lint`.
