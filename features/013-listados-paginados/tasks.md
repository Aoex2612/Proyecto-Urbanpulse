# 013 — Lectura paginada y respuesta ligera de incidencias — Tareas

_Checklist accionable derivada del `plan.md`. Tareas principales y subtareas pequeñas y concretas; marca `[x]` al completarlas._

## [ ] 01 · DTO y mapper ligeros de mapa — RF: 1-2-3-5 RNF: 1-3
- [x] Crear `IncidentMapResponseV2` con `id`, `latitude`, `longitude`, `status`, `priority`, `category`, `createdAt` y `title`; sin `description`, `citizenEmail`, `citizenName`, `citizenId`, `urbanAssets`, `urbanContext`, `activeAssignments`, `address`, `district` ni `neighborhood`.
- [x] Crear `IncidentMapMapperV2` con `toDto`/`toDtoList`, sin dependencias de repositorios, omitiendo coordenadas nulas o fuera de rango y truncando el título a 80 caracteres con elipsis.
- [x] Tests unitarios: campos devueltos, ausencia de datos personales al serializar, omisión de coordenadas inválidas y truncado del título.

## [ ] 02 · Endpoint ligero `/api/v2/incidents/map` — depende de 01 — RF: 1-2-3-4-5 RNF: 3
- [x] Añadir `@GetMapping("/map")` antes de `/{id}` en `IncidentControllerV2`, devolviendo `List<IncidentMapResponseV2>`.
- [x] Añadir `getActiveIncidentsMapV2()` con `@Transactional(readOnly = true)` en `IncidentService`, reutilizando `findByStatusNotIn(CLOSED, REJECTED)` y el mapper ligero.
- [x] Tests de controlador y de contrato: 200, campos esperados, ausencia de `citizenEmail` y de colecciones.

## [ ] 03 · Eliminación del N+1 en el mapeo de listados — RF: 18 RNF: 5
- [x] Añadir consulta por lote en `TareasRepository` para cargar asignaciones activas de un conjunto de incidencias con `JOIN FETCH` de departamento, técnico y asignador.
- [x] Añadir sobrecargas en `IncidentMapperV2` que reciban las tareas ya precargadas y no consulten el repositorio por incidencia.
- [x] Precargar asignaciones en una sola consulta en `getActiveIncidentsV2`, `searchIncidentsV2` y `getMyIncidentsV2`, manteniendo el método actual para el detalle puntual.
- [x] Tests: el mapper no invoca el repositorio por elemento y el servicio realiza un número constante de consultas.

## [ ] 04 · Paginación opcional en `/api/v2/incidents` — depende de 03 — RF: 6-7-8-9 RNF: 4-6
- [x] Añadir `Page<Incidencia> findByStatusNotIn(Collection<EstadoIncidencia>, Pageable)` en `IncidenciaRepository`.
- [x] Aceptar `page`/`size` opcionales en `getActiveIncidents`; sin parámetros devolver la lista actual y con parámetros devolver `PageResponse`.
- [x] Validar `size` entre 1 y 100 y `page` no negativo con error 400 (`ErrorResponse`); aplicar base 0 y orden `createdAt DESC, id DESC`.
- [x] Tests: contrato sin parámetros, página válida, página fuera de rango, tamaño inválido y orden estable.

## [ ] 05 · Paginación opcional en `/api/v2/incidents/search` — depende de 03 y 04 — RF: 10-11 RNF: 4-6
- [x] Añadir `page`/`size` opcionales a `search` y sobrecargas paginadas en `searchIncidentsV2`.
- [x] Aplicar los mismos criterios de validación, base 0, orden estable y `PageResponse` que en el listado.
- [x] Tests: búsqueda sin parámetros conserva la lista, búsqueda con criterios y paginación devuelve el total correcto, página fuera de rango y tamaño inválido.

## [ ] 06 · Servicio frontend y adaptador de paginación — depende de 02, 04 y 05 — RF: 7-11 RNF: 4
- [x] Añadir `getMapIncidents()` contra `/api/v2/incidents/map`.
- [x] Añadir `getIncidentsPage({ page, size, ...filtros })` que use `/incidents` sin filtros y `/incidents/search` con filtros, y normalice siempre a `{ content, totalElements, totalPages, page, size }`.
- [x] Mantener `getAllIncidents()` y `searchIncidents()` para consumidores legacy.
- [x] Tests: query params, normalización de lista y de página, y compatibilidad de los métodos existentes.

## [ ] 07 · Mapa con respuesta ligera y detalle completo — depende de 06 — RF: 1-2-3-4-5
- [x] `MapPage` carga con `getMapIncidents()` y adapta los campos del DTO ligero.
- [x] Al abrir el detalle, recupera la ficha completa con `getIncidentById(id)` antes de mostrar `IncidentDetailModal`.
- [x] Mantener la búsqueda multicriterio y el filtro temporal existentes.
- [x] Tests: carga ligera, apertura de detalle completo y conservación de filtros.

## [ ] 08 · Panel de operador con paginación de servidor — depende de 06 — RF: 12-13-14-15-16 RNF: 5-6
- [x] Replicar el patrón de `MyIncidentsPage`: `PAGE_SIZE = 10`, `page`, `totalPages`, `totalElements`.
- [x] Cargar solo la página actual y reiniciar en la primera página al aplicar o modificar filtros.
- [x] Enviar todos los criterios, incluidas las fechas `start`/`end`, como query params.
- [x] Añadir controles de paginación e indicador `aria-live` de carga y de página actual sobre total.
- [x] Mantener «Total» con `totalElements` y etiquetar los conteos por estado como correspondientes a la página actual.
- [x] Tests: 10 filas por página, cambio de página sin recargar el catálogo, reinicio al filtrar, fechas en servidor e indicador accesible.

## [ ] 09 · Medición y documentación de rendimiento — depende de 02, 04, 05, 07 y 08 — RNF: 1-2
- [ ] Levantar PostgreSQL, sembrar el conjunto de 4.500 activas y medir payload y latencia de `/map` y de una página de listado.
- [ ] Registrar antes/después y veredicto de NFR-1 y NFR-2 en `docs/rendimiento/experimento-4-baseline-frontend.md`.
- [x] Redactar `docs/013-listados-paginados/01-tarea.md` … `09-tarea.md` con decisiones y problemas encontrados.

  > Nota: la medición real (subtareas 1 y 2) queda bloqueada porque PostgreSQL no está accesible en este entorno. Registrado en `docs/rendimiento/experimento-4-baseline-frontend.md` §9; NFR-1 y NFR-2 permanecen como «no medidos».

## [ ] 10 · Validación final contra los criterios de aceptación — depende de 01–09
- [ ] Validar RF-1 a RF-18, NFR-1 a NFR-6 y los casos límite de `spec.md` (fase `sdd-validate`, no se ejecuta en subagente).
- [ ] Ejecutar `mvn clean test`, `npm run lint` y `npm run test:coverage`.
- [x] Corregir la detección de PostgreSQL en `ConditionalOnPostgresCondition` para que el test de integración se omita limpiamente cuando el puerto 5432 no habla el protocolo, o levantar una base real y repetir la suite.

  > **Veredicto de la validación (2026-11-28): FALLIDA.** `mvn clean test` terminó con 769 tests, 0 fallos y 1 error en `IncidentPostgresIntegrationTest`; NFR-1 y NFR-2 quedan no medidos y RF-18/NFR-5 pendientes de evidencia con SQL logging. Detalle en `docs/013-listados-paginados/repare.md`. `npm run lint` y `npm run test:coverage` sí están en verde.

  > Nota (2026-11-28): el error de integración queda resuelto al validar el protocolo PostgreSQL con JDBC (`SELECT 1`); `mvn clean test` termina con 774 tests, 0 fallos, 0 errores y 1 omitido. Las subtareas de validación final (RF/NFR y comandos) siguen sin marcar: las ejecuta el agente principal. Resumen en `docs/013-listados-paginados/10-tarea.md`.
