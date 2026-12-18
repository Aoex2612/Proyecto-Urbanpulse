# Tarea 07 — Tests de backend (unitarios, integración y concurrencia)

**Feature:** 017 — Unificación de reportes ciudadanos en incidencias normalizadas
**Fecha:** 2026-12-13
**Rama:** `feature/017-unificacion-reportes-ciudadanos`
**Requisitos cubiertos:** RF-1 a RF-10

## Objetivo

Cubrir con pruebas automatizadas la unificación automática de reportes, la revisión por operador,
el seguimiento ciudadano con privacidad, las notificaciones sin duplicados, la consistencia de
`reportCount` bajo concurrencia y la protección RBAC de los endpoints de operador.

## Archivos creados

| Archivo | Contenido |
| :--- | :--- |
| `Backend/src/test/java/org/bulbaseros/service/CitizenReportServiceTest.java` | 9 tests: `findActiveMatch` (sin/con candidatos), `confirmReport` (estado `CONFIRMED` + auditoría), `unlinkReport` (409 sin reportes, movimiento a incidencia activa con contadores y auditoría, 400 destino inactivo), `getMyIncidents` (solo reporte propio, `reportCount`, sin terceros, 400 estado inválido) y concurrencia de `attachReport` (20 reportes simultáneos). |
| `Backend/src/test/java/org/bulbaseros/service/IncidentServiceNotificationTest.java` | 1 test: un ciudadano con dos reportes en la misma incidencia recibe una sola notificación `STATUS_CHANGE` y otro reportante distinto también es avisado. |

## Archivos modificados

| Archivo | Cambio |
| :--- | :--- |
| `Backend/src/test/java/org/bulbaseros/service/DuplicateDetectionServiceTest.java` | 6 tests nuevos (9 → 15) para `findActiveUnificationCandidates`: exclusión de `RESOLVED`/`CLOSED`/`REJECTED`, ventana temporal de 48 h, categoría distinta, distancia > 60 m, desempate por distancia y recencia, y entradas incompletas. No se alteraron los tests existentes. |
| `Backend/src/test/java/org/bulbaseros/controller/v2/IncidentControllerV2Test.java` | 7 tests nuevos (21 → 28): `403` para `CITIZEN` en `GET /{id}/reports`, `POST .../confirm` y `POST .../unlink`; `200` para `OPERATOR` en listado, confirmación y desvinculación; `404` para incidencia inexistente. Se añade `@MockitoBean CitizenReportService`. |

## Enfoque de concurrencia

El test de concurrencia no necesita PostgreSQL: simula el repositorio con un `AtomicInteger` que
representa el incremento atómico en base de datos (`IncidenciaRepository.incrementReportCount`).
Lanza 20 reportes simultáneos en 8 hilos con `CountDownLatch` y comprueba que:

- el contador persistido recibe los 20 incrementos (no se pierde ninguno),
- cada reporte guardado tiene un `publicId` único,
- todos los reportes quedan vinculados a la misma y única incidencia destino.

## Comandos ejecutados

```bash
cd Backend
/home/joalts8/.m2/wrapper/dists/apache-maven-3.8.4-bin/52ccbt68d252mdldqsfsn03jlf/apache-maven-3.8.4/bin/mvn clean test
```

## Resultado

```
Tests run: 817, Failures: 0, Errors: 0, Skipped: 1
BUILD SUCCESS
```

El test omitido es `IncidentPostgresIntegrationTest` (`@EnabledIfPostgresAvailable`), que se salta
limpiamente porque la base de datos PostgreSQL no está levantada. Cobertura JaCoCo regenerada en
`Backend/target/site/jacoco/index.html`.

## Problemas encontrados

- Ninguno en el código implementado. Los tests no revelaron defectos que requiriesen correcciones.

## Revisión posterior (2026-12-14)

Se añadieron los tests exigidos por la revisión y se actualizaron los existentes afectados por los nuevos puntos de extensión.

| Archivo | Cambio |
| :--- | :--- |
| `Backend/src/test/java/org/bulbaseros/service/CitizenReportServiceTest.java` | 10 → 13 tests: advisory lock adquirido en PostgreSQL, no invocado en H2, y desvinculación usando el lock pesimista sobre la incidencia origen. Los tres tests de `unlinkReport` se actualizaron a `findByPublicIdForUpdate`. |
| `Backend/src/test/java/org/bulbaseros/service/AttachmentServiceTest.java` | 9 → 11 tests: `403` al adjuntar a un reporte de otro ciudadano y permiso correcto cuando el usuario es `OPERATOR`. Se añaden `@Mock CitizenReportRepository` y `@Mock UserRepository`. |

## Resultado de la revisión

```bash
cd Backend
mvn clean test
```

```
Tests run: 822, Failures: 0, Errors: 0, Skipped: 1
BUILD SUCCESS
```

En esta ejecución el contenedor PostgreSQL estaba levantado, por lo que
`IncidentPostgresIntegrationTest` se ejecutó y validó de extremo a extremo el advisory lock
(`pg_advisory_xact_lock`) durante la creación real de una incidencia.

### Estabilidad de la suite

Se detectó que el único tramo largo de `mvn clean test` era el test de integración con PostgreSQL
levantado (32,6 s), porque `createIncident` agota timeouts de 3 s contra Malaga Open Data, Nominatim,
el microservicio de datos externos y el tráfico en tiempo real. Para evitar que la suite parezca
bloqueada:

| Archivo | Cambio |
| :--- | :--- |
| `Backend/src/test/resources/application-postgres.properties` | `connectTimeout=3&socketTimeout=15` en la URL JDBC y URLs externas apuntando a un puerto cerrado (fallo instantáneo con degradación controlada). |
| `Backend/pom.xml` | Surefire con `forkedProcessTimeoutInSeconds=900` y `shutdown=kill`: un test colgado falla el build en lugar de bloquearlo indefinidamente. |

Resultado con PostgreSQL apagado: 822 tests en **47,2 s**; el test más lento pasa a ser
`SecurityConfigTest` (11,2 s).


