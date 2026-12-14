# Tarea 04 — Revisión por operador: confirmar y desvincular

**Feature:** 017 — Unificación de reportes ciudadanos en incidencias normalizadas
**Fecha:** 2026-12-13
**Rama:** `feature/017-unificacion-reportes-ciudadanos`
**Requisitos cubiertos:** RF-5, RF-6, RF-7 · RNF Trazabilidad, Rendimiento

## Objetivo

Permitir al operador consultar los reportes consolidados de una incidencia, confirmar una unificación automática y desvincular un reporte cuando la agrupación sea incorrecta.

## Archivos modificados

| Archivo | Cambio |
| :--- | :--- |
| `Backend/src/main/java/org/bulbaseros/service/CitizenReportService.java` | `getReportsByIncident`, `confirmReport`, `unlinkReport` y creación de incidencia desde reporte. |
| `Backend/src/main/java/org/bulbaseros/controller/v2/IncidentControllerV2.java` | Endpoints `GET /{id}/reports`, `POST /{id}/reports/{reportId}/confirm`, `POST /{id}/reports/{reportId}/unlink`. |
| `Backend/src/main/java/org/bulbaseros/service/AttachmentService.java` | Subida de evidencias opcionalmente asociadas al reporte concreto. |
| `Backend/src/main/java/org/bulbaseros/controller/v2/IncidentControllerV2.java` | Parámetro opcional `reportId` en la subida de adjuntos. |

## Decisiones tomadas

- **Listado paginado:** página base 0 y tamaño 1–100, con el contrato `PageResponse` (`content`, `totalElements`, `totalPages`, `page`, `size`).
- **Confirmar:** cambia `reviewStatus` a `CONFIRMED` y registra auditoría.
- **Desvincular a otra incidencia:** valida que la incidencia destino exista, esté activa y sea distinta de la actual.
- **Desvincular sin destino:** crea una nueva incidencia a partir de los datos del reporte para no perder la trazabilidad.
- **No dejar incidencias vacías:** si la incidencia actual solo tiene ese reporte se devuelve `409 Conflict`.
- **Evidencias:** el adjunto conserva su incidencia y, si se informa, el reporte que lo aportó.

## Comandos ejecutados

```bash
cd Backend
~/.m2/wrapper/dists/apache-maven-3.8.4-bin/52ccbt68d252mdldqsfsn03jlf/apache-maven-3.8.4/bin/mvn -q -DskipTests compile
```

## Resultado

Compilación correcta. Los tests de confirmación, desvinculación y conflicto se añaden en la Tarea 07.

## Problemas encontrados

- Ninguno.

## Revisión posterior (2026-12-14)

La revisión exigió proteger la desvinculación frente a solicitudes concurrentes que podían dejar la incidencia origen sin reportes.

| Archivo | Cambio |
| :--- | :--- |
| `Backend/src/main/java/org/bulbaseros/repository/IncidenciaRepository.java` | `findByPublicIdForUpdate` con `@Lock(LockModeType.PESSIMISTIC_WRITE)` (`SELECT ... FOR UPDATE`). |
| `Backend/src/main/java/org/bulbaseros/service/CitizenReportService.java` | `unlinkReport` bloquea la incidencia origen antes de contar reportes; la validación de pertenencia del reporte se extrae a `validateReportBelongsToIncident`, reutilizada también por `confirmReport`. |

- **Decisiones:** bloqueo pesimista sobre la fila de la incidencia origen (opción explícita del plan) en lugar de una operación condicional, para que el recuento que decide el `409 Conflict` sea estable durante toda la transacción.
- **Resultado:** test unitario que verifica que la desvinculación usa la lectura bloqueada y no la lectura simple; los tests previos de desvinculación se actualizaron al nuevo método del repositorio.

