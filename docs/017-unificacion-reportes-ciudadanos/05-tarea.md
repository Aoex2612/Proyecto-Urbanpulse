# Tarea 05 — Seguimiento ciudadano y notificaciones

**Feature:** 017 — Unificación de reportes ciudadanos en incidencias normalizadas
**Fecha:** 2026-12-13
**Rama:** `feature/017-unificacion-reportes-ciudadanos`
**Requisitos cubiertos:** RF-8, RF-9, RF-10 · RNF Privacidad

## Objetivo

Que cada ciudadano vea las incidencias consolidadas en las que participó, con su estado actual y únicamente su propio reporte, y que reciba los cambios de estado de la incidencia una sola vez.

## Archivos modificados

| Archivo | Cambio |
| :--- | :--- |
| `Backend/src/main/java/org/bulbaseros/service/CitizenReportService.java` | `getMyIncidents` y `toMyIncident` con `MyIncidentDTO` y `myReport`. |
| `Backend/src/main/java/org/bulbaseros/service/IncidentService.java` | `getMyIncidentsV2` delega en el servicio de reportes; notificaciones a todos los reportantes distintos. |
| `Backend/src/main/java/org/bulbaseros/repository/CitizenReportRepository.java` | Consultas de incidencias distintas por reportante y por estado. |
| `Backend/src/main/java/org/bulbaseros/controller/v2/IncidentControllerV2.java` | `GET /api/v2/incidents/my-incidents` devuelve `PageResponse<MyIncidentDTO>`. |

## Decisiones tomadas

- **Fuente del listado:** se consultan las incidencias donde existe al menos un `CitizenReport` del usuario, no la autoría original de la incidencia.
- **Privacidad:** `myReport` contiene solo el reporte del usuario; no se incluyen reportes, autores ni evidencias ajenas.
- **Notificaciones sin duplicados:** se recopilan los destinatarios en un `LinkedHashMap` por id de usuario, incluyendo al ciudadano original y a todos los reportantes; cada usuario recibe un único aviso por cambio de estado.
- **Filtro por estado:** se valida el enum y se devuelve `400` para valores no válidos; `TODOS` o vacío no filtra.

## Comandos ejecutados

```bash
cd Backend
~/.m2/wrapper/dists/apache-maven-3.8.4-bin/52ccbt68d252mdldqsfsn03jlf/apache-maven-3.8.4/bin/mvn -q -DskipTests compile
```

## Resultado

Compilación correcta. Los tests de privacidad y notificaciones sin duplicados se añaden en la Tarea 07.

## Problemas encontrados

- Ninguno.
