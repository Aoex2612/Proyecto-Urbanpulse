# Tarea 01 — Modelo de datos y migración SQL

**Feature:** 017 — Unificación de reportes ciudadanos en incidencias normalizadas
**Fecha:** 2026-12-13
**Rama:** `feature/017-unificacion-reportes-ciudadanos`
**Requisitos cubiertos:** RF-1, RF-2, RF-3 · RNF Trazabilidad

## Objetivo

Separar en persistencia el reporte ciudadano individual (`citizen_reports`) de la incidencia normalizada (`incidents`), conservando la autoría, el texto, las coordenadas y las evidencias de cada aviso, y añadiendo un contador consolidado `report_count` seguro ante concurrencia.

## Archivos creados

| Archivo | Contenido |
| :--- | :--- |
| `Backend/src/main/java/org/bulbaseros/entity/CitizenReport.java` | Entidad JPA `citizen_reports` con `publicId` UUID, relación `N:1` con `Incidencia` y `Usuario`, coordenadas, territorio, estado de revisión y `createdAt`. Lombok y Javadoc. |
| `Backend/src/main/java/org/bulbaseros/entity/CitizenReportReviewStatus.java` | Enum `PENDING` / `CONFIRMED`. |
| `Backend/src/main/java/org/bulbaseros/repository/CitizenReportRepository.java` | Consultas paginadas por incidencia y reportante, autores distintos y listado de incidencias consolidadas. |

## Archivos modificados

| Archivo | Cambio |
| :--- | :--- |
| `database/init/diagramUrbanPulse.sql` | Nueva tabla `citizen_reports`, columna `incidents.report_count`, FK, índices, migración de incidencias existentes y sincronización de secuencia. |
| `Backend/src/main/java/org/bulbaseros/entity/Incidencia.java` | Campo `reportCount` y relación `@OneToMany` hacia `CitizenReport`. |
| `Backend/src/main/java/org/bulbaseros/entity/ArchivoAdjunto.java` | FK opcional `citizenReport` para preservar la evidencia de cada reporte. |
| `Backend/src/main/java/org/bulbaseros/repository/IncidenciaRepository.java` | `incrementReportCount` y `decrementReportCount` como actualizaciones atómicas en BD. |
| `Backend/src/main/java/org/bulbaseros/repository/ArchivoAdjuntoRepository.java` | `findByCitizenReportIdOrderByUploadedAtAsc`. |

## Decisiones tomadas

- **Entidad en `entity/`:** el proyecto no usa `model/`; se respeta la estructura real.
- **Ruta SQL:** el script real es `database/init/diagramUrbanPulse.sql`.
- **Contador atómico:** `reportCount` se incrementa/decrementa con `@Modifying` y `UPDATE ... SET report_count = report_count ± 1`, evitando pérdidas por lecturas concurrentes.
- **Migración idempotente:** se crea un `CitizenReport` confirmado por cada incidencia existente solo si aún no tiene reportes; después se recalcula `report_count`.
- **Borrado:** `citizen_reports` cae en cascada con la incidencia; los adjuntos conservan la referencia al reporte con `ON DELETE SET NULL`.

## Comandos ejecutados

```bash
cd Backend
~/.m2/wrapper/dists/apache-maven-3.8.4-bin/52ccbt68d252mdldqsfsn03jlf/apache-maven-3.8.4/bin/mvn -q -DskipTests compile
```

## Resultado

Compilación correcta. Los tests específicos de esta tarea se abordan en la Tarea 07.

## Problemas encontrados

- `mvn` no está en el `PATH` del entorno; se usó el binario del wrapper de Maven.

## Revisión posterior (2026-12-14)

Se detectó en revisión que faltaba la migración para bases de datos ya existentes.

| Archivo | Cambio |
| :--- | :--- |
| `database/migrations/V017__unificacion_reportes_ciudadanos.sql` | **Nuevo.** Migración versionada e idempotente: alta de `citizen_reports`/`incidents.report_count` con `IF NOT EXISTS`, FKs e índices condicionales, backfill de un reporte `CONFIRMED` por incidencia histórica, recálculo de `report_count`, reasociación de `attachments.citizen_report_id` al primer reporte de su incidencia y sincronización de la secuencia. |
| `database/README.md` | Estructura del directorio, sección "Migraciones sobre una base de datos existente" y comando `psql` de aplicación. |

- **Decisión:** la migración se aplica manualmente (`docker exec -i db_postgres psql ...`); el proyecto no usa Flyway ni Liquibase, por lo que se mantiene el mismo mecanismo que `init/` sin añadir dependencias.
- **Resultado:** `mvn clean test` → 822 tests, 0 fallos (la migración no se ejecuta en tests; el esquema de test lo genera Hibernate).

