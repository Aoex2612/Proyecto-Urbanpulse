# Tarea 03 — Registro y unificación automática

**Feature:** 017 — Unificación de reportes ciudadanos en incidencias normalizadas
**Fecha:** 2026-12-13
**Rama:** `feature/017-unificacion-reportes-ciudadanos`
**Requisitos cubiertos:** RF-1, RF-2, RF-3, RF-4

## Objetivo

Al registrar un aviso ciudadano, buscar una incidencia normalizada activa compatible y vincular el reporte a ella; si no existe, crear una nueva incidencia. La operación debe ser determinista y auditable.

## Archivos creados

| Archivo | Contenido |
| :--- | :--- |
| `Backend/src/main/java/org/bulbaseros/service/CitizenReportService.java` | `findActiveMatch`, `attachReport`, registro de auditoría y operaciones de revisión. |

## Archivos modificados

| Archivo | Cambio |
| :--- | :--- |
| `Backend/src/main/java/org/bulbaseros/service/DuplicateDetectionService.java` | `findActiveUnificationCandidates`: ventana de 48 h, categoría, Haversine ≤ 60 m, exclusión de `RESOLVED`/`CLOSED`/`REJECTED` y orden determinista. |
| `Backend/src/main/java/org/bulbaseros/service/IncidentService.java` | `createIncident` vincula el reporte a una incidencia activa o crea una nueva y devuelve `citizenReportId`/`reportCount`. |

## Decisiones tomadas

- **Criterios de la spec:** 48 horas, misma categoría, distancia ≤ 60 m y estado activo. No se exige similitud textual para no rechazar avisos legítimos del mismo suceso.
- **Desempate:** menor distancia y, si empatan, la incidencia más reciente; así dos ejecuciones sobre el mismo estado eligen la misma incidencia.
- **Concurrencia:** el contador se actualiza con `UPDATE` atómico. La sección crítica en memoria evita carreras dentro de una instancia; para varias instancias queda documentado como `shortcut:` que haría falta bloqueo pesimista o índice único por zona/categoría.
- **Auditoría:** cada vinculación automática crea un evento en `status_changes` con el actor ciudadano y el UUID del reporte.
- **Reporte origen:** al crear una incidencia nueva se registra también su reporte inicial como `CONFIRMED`; al unificar, el reporte queda `PENDING` para revisión del operador.

## Comandos ejecutados

```bash
cd Backend
~/.m2/wrapper/dists/apache-maven-3.8.4-bin/52ccbt68d252mdldqsfsn03jlf/apache-maven-3.8.4/bin/mvn -q -DskipTests compile
```

## Resultado

Compilación correcta. Los tests de unificación, exclusión y desempate se añaden en la Tarea 07.

## Problemas encontrados

- Ninguno.

## Revisión posterior (2026-12-14)

La revisión rechazó el cerrojo `synchronized` en JVM por no soportar varias réplicas del backend.

| Archivo | Cambio |
| :--- | :--- |
| `Backend/src/main/java/org/bulbaseros/repository/CitizenReportRepository.java` | `acquireUnificationLock(String key)` con `@Query` nativa `SELECT pg_advisory_xact_lock(hashtext(:key))`. |
| `Backend/src/main/java/org/bulbaseros/service/CitizenReportService.java` | `lockUnificationZone(category)` adquiere el advisory lock transaccional por categoría; se omite si el datasource no es PostgreSQL (H2 en perfil dev y tests). |
| `Backend/src/main/java/org/bulbaseros/service/IncidentService.java` | Eliminado el campo `unificationLock` y el bloque `synchronized`; la sección crítica se abre con `lockUnificationZone` antes de `findActiveMatch`. |
| `docs/ADR/ADR-021-exclusion-mutua-unificacion-reportes.md` | **Nuevo.** Documenta la decisión y las alternativas descartadas (cerrojo JVM, índice único por celda, bloqueo optimista). |

- **Decisiones:** granularidad por categoría (no por celda geográfica, porque el criterio es un radio Haversine de 60 m con ventana de 48 h que no se puede imponer con una clave exacta); lock transaccional liberado al confirmar o revertir, compartido por todas las réplicas.
- **Limitación conocida:** los advisory locks son específicos de PostgreSQL; en H2 (perfil `dev` y tests unitarios/`@DataJpaTest`) no se aplican.
- **Resultado:** `lockUnificationZone` cubierto con dos tests unitarios (PostgreSQL sí / H2 no) y validado de extremo a extremo por `IncidentPostgresIntegrationTest`, que crea una incidencia contra PostgreSQL real.

