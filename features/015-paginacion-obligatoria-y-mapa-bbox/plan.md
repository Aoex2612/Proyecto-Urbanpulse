# 015 — Paginación obligatoria en servicios REST masivos y mapa por área visible (Bounding Box) — Plan

_Cómo se implementa lo descrito en `spec.md`. Debe respetar la `constitution/` y las decisiones de `docs/SWDD/DD-013-evolucion-arquitectonica-requisitos-finalizacion.md`._

## Enfoque

La estrategia consiste en hacer **obligatoria la paginación por defecto** en todos los endpoints REST de lectura masiva existentes (evolucionando el `ADR-12` conforme a `DD-013`) y transformar la carga del mapa para que consulte únicamente el **área visible (*Bounding Box*)** con paginación:

1. **Backend — Paginación por defecto:** `GET /api/v2/incidents`, `GET /api/v2/incidents/search`, `GET /api/v2/notifications` y `GET /api/v2/incidents/{uuid}/comments` devolverán siempre `PageResponse<...>` (por defecto `page = 0`, `size = 20`, máximo `100`, rechazando con HTTP 400 cualquier valor fuera de rango).
2. **Backend — Mapa por *Bounding Box* + paginación:** `GET /api/v2/incidents/map` exigirá `minLat`, `maxLat`, `minLng`, `maxLng` (validando rangos `[-90, 90]`, `[-180, 180]` y `min <= max`) y devolverá `PageResponse<IncidentMapResponseV2>` (por defecto `page = 0`, `size = 100`), apoyado en un índice compuesto `(latitude, longitude)` en PostgreSQL.
3. **Frontend — Mapa con *Bounding Box* y *debounce*:** El componente del mapa enviará los límites visibles (`getBounds()`) al cargar, mover o hacer zoom, aplicando *debounce* para evitar ráfagas de peticiones y manteniendo la agrupación visual de marcadores (*clustering*, `ADR-11`).

## Implementación

_Pasos técnicos concretos, en orden. Indica los archivos/módulos que se tocan._

1. **Índice geográfico en PostgreSQL** — `database/diagramUrbanPulse.sql` (y script de migración si aplica): añadir índice compuesto sobre `(latitude, longitude)` en la tabla de incidencias para acelerar las consultas por *Bounding Box* (`NFR-1`).
2. **Paginación por defecto en `/api/v2/incidents` y `/api/v2/incidents/search`** — `Backend/src/main/java/org/bulbaseros/controller/v2/IncidentControllerV2.java` y `Backend/src/main/java/org/bulbaseros/service/IncidentService.java`:
   - Eliminar el retorno sin paginar cuando `page` o `size` son `null`; aplicar valores por defecto `page = 0`, `size = 20` y validar `page >= 0` y `1 <= size <= 100` (HTTP 400 en caso contrario) (`RF-1`, `RF-2`, `RF-3`, `RF-4`).
   - Devolver siempre `ResponseEntity<PageResponse<IncidentResponseV2>>`.
3. **Paginación por defecto en `/api/v2/notifications`** — `Backend/src/main/java/org/bulbaseros/controller/v2/NotificationControllerV2.java`, servicio y repositorio de notificaciones:
   - Añadir parámetros opcionales `page` (defecto `0`) y `size` (defecto `20`, rango `[1, 100]`) y devolver `PageResponse<NotificationResponseV2>` (`RF-1` a `RF-4`).
4. **Paginación por defecto en `/api/v2/incidents/{uuid}/comments`** — `Backend/src/main/java/org/bulbaseros/controller/v2/IncidentTriageControllerV2.java`, servicio y repositorio de comentarios:
   - Añadir parámetros opcionales `page` (defecto `0`) y `size` (defecto `20`, rango `[1, 100]`) y devolver `PageResponse<CommentResponseV2>` (`RF-1` a `RF-4`).
5. **Mapa por *Bounding Box* + paginación en Backend** — `Backend/src/main/java/org/bulbaseros/repository/IncidenciaRepository.java`, `IncidentService.java` e `IncidentControllerV2.java`:
   - Añadir consulta paginada en `IncidenciaRepository` filtrando por estado activo, coordenadas no nulas y `latitude BETWEEN :minLat AND :maxLat` y `longitude BETWEEN :minLng AND :maxLng` (`RF-9`).
   - En `IncidentControllerV2.getActiveIncidentsMapV2`, exigir `minLat`, `maxLat`, `minLng`, `maxLng` (HTTP 400 si falta alguno o si `min > max` o están fuera de `[-90, 90]` / `[-180, 180]`) y aceptar `page` (defecto `0`) y `size` (defecto `100`, máximo `100`) (`RF-5`, `RF-6`, `RF-7`, `RF-8`).
   - Devolver `ResponseEntity<PageResponse<IncidentMapResponseV2>>` sin exponer datos personales (`RF-9`).
6. **Frontend del mapa y clientes de API** — `frontend/src/services/incidentService.js` y componente/página del mapa:
   - Actualizar `getMapIncidents` para enviar `minLat`, `maxLat`, `minLng`, `maxLng`, `page` y `size`, y consumir `content` de `PageResponse` (`RF-10`).
   - Conectar los eventos de carga, desplazamiento y zoom del mapa con un *debounce* (p. ej. 300 ms) para consultar el área visible actual manteniendo el *clustering* (`RF-10`, `RF-11`).
   - Verificar que los consumidores frontend de `/api/v2/notifications` y `/api/v2/incidents/{uuid}/comments` lean `.content` del `PageResponse`.

## Decisiones

- **Paginación obligatoria por defecto (`page=0, size=20`) en lugar de mantener listas sin límite** — Garantiza `RF-6` de `DD-013` y evita descargas masivas accidentales; se descarta mantener el comportamiento sin parámetros del `ADR-12` porque incumple el requisito de finalización.
- **Filtro por *Bounding Box* + paginación en `/api/v2/incidents/map`** — Cumple la paginación sin ocultar incidencias de la zona que inspecciona el usuario (`DD-013`, Opción A); se descarta la paginación plana global sin filtro geográfico porque cortaría marcadores arbitrariamente.
- **Índice compuesto `(latitude, longitude)` en PostgreSQL** — Acelera las consultas `BETWEEN` de *Bounding Box* sin necesidad de introducir PostGIS para esta fase.

## Riesgos

- **Ruptura de tests o consumidores existentes que esperan un array JSON directo en lugar de `PageResponse`** — Mitigación: actualizar los tests de integración/unitarios de los controladores afectados y verificar en el frontend todos los puntos que consumen `/incidents`, `/notifications`, `/comments` y `/incidents/map`.
- **Ráfagas de peticiones al mover el mapa rápidamente** — Mitigación: aplicar *debounce* en el frontend y cancelar o ignorar respuestas obsoletas.

## Estrategia de tests

- **Backend (unitarios y MockMvc):**
  - Verificar que `GET /api/v2/incidents`, `/search`, `/notifications` y `/{uuid}/comments` devuelven `PageResponse` con `page=0, size=20` cuando se omiten parámetros.
  - Verificar HTTP 400 cuando `page < 0`, `size < 1` o `size > 100`.
  - Verificar que `GET /api/v2/incidents/map` devuelve HTTP 400 si falta cualquiera de `minLat`, `maxLat`, `minLng`, `maxLng`, si `min > max` o si están fuera de rango geográfico; y devuelve `PageResponse<IncidentMapResponseV2>` paginado (`size=100` por defecto) filtrando solo las incidencias dentro del *Bounding Box*.
- **Frontend (Vitest):**
  - Verificar que `incidentService` envía `minLat`, `maxLat`, `minLng`, `maxLng` y extrae `content` de `PageResponse`.
  - Verificar que el mapa aplica *debounce* al mover/hacer zoom y mantiene el *clustering*.
