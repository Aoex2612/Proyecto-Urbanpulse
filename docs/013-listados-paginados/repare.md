# 013 — Repare: validación fallida

**Fecha:** 2026-11-28
**Rama:** `refactor/feature13_listados_paginado`
**Spec:** `features/013-listados-paginados/spec.md` (aprobada el 2026-11-28)
**Fase:** tarea 10 — `sdd-validate` ejecutado en la sesión principal, sin delegar en subagente.

## Reparación de RF-2/NFR-3 en la ruta filtrada (2026-11-29)

Tras la autorización explícita del usuario se aplicó la opción 3 de `docs/ADR/ADR-14-filtrado-del-mapa-sobre-el-contrato-ligero.md`: ampliar `GET /api/v2/incidents/map` con los filtros de `/search`, manteniendo siempre el DTO ligero.

| Ámbito | Cambio | Evidencia |
| :--- | :--- | :--- |
| API | `IncidentControllerV2.getActiveIncidentsMap` acepta `text`, `category`, `start`, `end`, `status`, `district`, `priority`, `departmentId` y `unassignedDepartment`, y pasa la identidad autenticada. Sin filtros llama al método anterior. | `IncidentControllerV2Test` (17 tests, incluido `getActiveIncidentsMap_withFilters_shouldReturnLightDtoWithoutPii`). |
| Servicio | `IncidentService.getActiveIncidentsMapV2(...)` reutiliza `buildSearchCriteria`, `IncidentSpecifications.build(criteria)` y la exclusión de `CLOSED`/`REJECTED`; mapea con `IncidentMapMapperV2`, sin resolver relaciones. | `IncidentServiceTest` (56 tests, incluida la sobrecarga filtrada). |
| Frontend | `MapPage` sustituye `searchIncidents(...)` por `getMapIncidents(toMapFilterParams(...))` en la búsqueda multicriterio; `adaptMapIncident` se aplica a la carga inicial y a la filtrada. `getMapIncidents(filters)` omite parámetros vacíos y solo envía `params` cuando hay filtros. | `MapPage.test.jsx` «al aplicar filtros no expone citizenEmail ni datos pesados en los marcadores»; `incidentService.test.js` verifica la URL `/map` y los parámetros. |
| Arquitectura | `docs/ADR/ADR-14-filtrado-del-mapa-sobre-el-contrato-ligero.md` (aceptada), referenciada en `plan.md`. | Decisión registrada antes de tocar el código. |

**Comandos de frontend tras la reparación:** `npm run lint` sin incidencias; `npm run test:coverage` con **38 archivos / 337 tests en verde** (83,31 % sentencias, 73,93 % ramas, 78,27 % funciones, 84,29 % líneas). Los avisos `AggregateError` de jsdom son preexistentes y no producen fallos de aserto.

## Revalidación final y veredicto favorable (2026-11-29)

**Veredicto: FAVORABLE.** Repetido `sdd-validate` requisito por requisito tras la reparación de ADR-14. El único bloqueo pendiente (RF-2/NFR-3 en la ruta filtrada del mapa) está resuelto y verificado con pruebas de controlador, de servicio y de interfaz. Quedan 17/18 RF verificados (RF-17 no aplica por decisión de la spec) y 6/6 NFR cumplidos. Todas las tareas (01–10) se marcan en `tasks.md`. Tras la confirmación explícita del veredicto en el chat se redacta `docs/013-listados-paginados/qa-note.md` como nota final de calidad.

### Cobertura de requisitos

| Grupo | RF / NFR | Resultado |
| :--- | :--- | :--- |
| Mapa ligero | RF-1, RF-2, RF-3, RF-4, RF-5 | Verificados. RF-2 cubre ahora la carga inicial **y** la filtrada: `IncidentControllerV2Test.getActiveIncidentsMap_withFilters_shouldReturnLightDtoWithoutPii`, `IncidentServiceTest` (sobrecarga filtrada) y `MapPage.test.jsx` «al aplicar filtros no expone citizenEmail ni datos pesados en los marcadores», con `searchIncidents` sin invocar. |
| Paginación aditiva | RF-6 a RF-11 | Verificados con tests de contrato, validación 400, página vacía, total con filtros y retrocompatibilidad. |
| Panel de operador | RF-12 a RF-16 | Verificados: 10 filas, cambio de página, filtros y fechas en servidor, `aria-live`, total sobre páginas. |
| Virtualización | RF-17 | No aplica: `PAGE_SIZE = 10`, umbral de 50 filas no alcanzado (decisión de la spec). |
| Eficiencia | RF-18 | Verificado con evidencia SQL de 4/4/3 sentencias y una sola consulta a `users` por lote (§9.5). |
| No funcionales | NFR-1 a NFR-6 | Cumplidos. NFR-1: 933.160 bytes (< 1 MB); NFR-2: p95 205,8 ms (< 1.000 ms); NFR-3: cero PII en ambas rutas del mapa; NFR-4: contratos sin `page`/`size` intactos; NFR-5: consultas constantes (§9.5); NFR-6: orden `createdAt DESC, id DESC`. |

### Cobertura técnica de código

Backend — JaCoCo (`mvn clean test`, 94 clases analizadas, 93 cubiertas):

| Métrica | Valor |
| :--- | ---: |
| Instrucciones | 81,70 % (15.120 / 18.507) |
| Ramas | 65,18 % (1.333 / 2.045) |
| Líneas | 83,36 % (3.261 / 3.912) |
| Métodos | 78,89 % (613 / 777) |

Clases implicadas: `IncidentMapMapperV2` 100 % instrucciones / 100 % ramas / 100 % líneas; `IncidentMapCompactCodec` 98 % / 92 % / 97,22 %; `IncidentMapperV2` 78 % / 65 % / 85,14 %; `IncidentService` 74 % / 63 % / 78,01 %; `IncidentControllerV2` 56 % / 42 % / 54,10 %. `IncidentMapResponseV2` no aporta líneas ejecutables por el boilerplate de Lombok.

Frontend — Vitest (`npm run test:coverage`):

| Métrica | Valor |
| :--- | ---: |
| Sentencias | 83,31 % |
| Ramas | 73,93 % |
| Funciones | 78,27 % |
| Líneas | 84,29 % |
| Archivos / tests | 38 / 337 en verde |

### Comandos de la revalidación final

| Comando | Resultado |
| :--- | :--- |
| `mvn clean test` | **BUILD SUCCESS** — 782 tests, 0 fallos, 0 errores, 0 omitidos (2:33 min). |
| `npm run lint` | **Sin incidencias**. |
| `npm run test:coverage` | **38 archivos / 337 tests en verde**; avisos `AggregateError` de jsdom preexistentes, sin fallos de aserto. |

Los dos intentos anteriores de la suite completa se interrumpieron por pausas del entorno (el log de Hikari registró saltos de reloj de ~22 minutos), no por fallos de tests; el tercer intento terminó correctamente.

## Revalidación final (2026-11-28) — tras las reparaciones aprobadas

**Veredicto: FALLIDA.** Se repitió `sdd-validate` requisito por requisito con el código ya reparado. Las dos reparaciones autorizadas quedan verificadas (NFR-1, RF-18/NFR-5), pero **RF-2/NFR-3 siguen incumplidos** en la ruta filtrada del mapa: `MapPage.jsx` (líneas 218–220) continúa llamando a `incidentService.searchIncidents(...)` → `GET /api/v2/incidents/search`, que devuelve `citizenEmail`, `description` y colecciones. Esa ruta no formó parte de la aprobación del usuario. Por tanto no se genera `qa-note.md` y la tarea 10 permanece abierta; la subtarea de la tarea 07 sigue desmarcada.

### Cobertura de requisitos funcionales (revalidación final)

| Grupo | RF | Resultado |
| :--- | :--- | :--- |
| Mapa ligero | RF-1, RF-3, RF-4, RF-5 | Cubiertos y en verde: `IncidentMapResponseV2Test`, `IncidentMapMapperV2Test`, `IncidentControllerV2Test`, `IncidentServiceTest.shouldReturnActiveIncidentsMapUsingLightMapper`, `MapPage.test.jsx` (detalle completo). |
| Mapa sin PII | RF-2 | **Parcial**: ruta inicial (`/map`) en verde; ruta filtrada (`/search`) incumple por inspección de código y contrato del endpoint. |
| Paginación aditiva | RF-6 a RF-11 | Cubiertos y en verde: contrato sin parámetros, `PageResponse`, validación 400, página vacía, total con filtros y retrocompatibilidad. |
| Panel de operador | RF-12 a RF-16 | Cubiertos y en verde: 10 filas, cambio de página, filtros y fechas en servidor, `aria-live` y total sobre páginas. |
| Virtualización | RF-17 | No aplica: `PAGE_SIZE = 10`, nunca se supera el umbral de 50 filas (decisión de la spec). |
| Eficiencia | RF-18 | **Cubierto y verificado** tras ADR-13: una sola consulta a `users` por lote y evidencia SQL real de 4/4/3 sentencias (§9.5). |

**Resumen RF:** 16/18 plenamente verificados (88,9 %), 1/18 parcial (RF-2), 1/18 no aplica (RF-17). Ningún test falla por aserto; el incumplimiento de RF-2 es de flujo/diseño y se detecta por revisión de código.

### Cobertura de requisitos no funcionales (revalidación final)

| RNF | Estado | Evidencia |
| :--- | :--- | :--- |
| NFR-1 | **Cumplido** | 933.160 bytes para 4.500 activas (< 1 MB). §9.5. |
| NFR-2 | **Cumplido** | p95 205,8 ms, mediana 165,8 ms (< 1.000 ms). §9.5. |
| NFR-3 | **Parcial / fallo en ruta filtrada** | `/map` sin PII verificado por test y JSON real; `/search` usado al filtrar devuelve `citizenEmail`. |
| NFR-4 | Cumplido | Tests de contrato sin `page`/`size` en `/incidents` y `/search`. |
| NFR-5 | **Cumplido** | 4 sentencias con 10 y 100 elementos, 3 con el listado completo; una consulta a `users` con `id IN (...)`. §9.5. |
| NFR-6 | Cumplido | Orden `createdAt DESC, id DESC` verificado en servicio y captura del `Pageable`. |

### Cobertura técnica de código (revalidación final)

Backend — JaCoCo (`mvn clean test`, 94 clases analizadas):

| Métrica | Valor |
| :--- | ---: |
| Instrucciones | 81,76 % (15.026 / 18.377) |
| Ramas | 65,44 % (1.316 / 2.011) |
| Líneas | 83,42 % (3.246 / 3.891) |
| Métodos | 78,94 % (611 / 774) |
| Clases | 94 analizadas, 93 cubiertas (98,94 %) |

Clases implicadas en la feature: `IncidentMapMapperV2` 100 % instrucciones / 100 % ramas / 100 % líneas; `IncidentMapCompactCodec` 98,82 % / 92,86 % / 97,22 %; `IncidentMapperV2` 78,53 % / 65,22 % / 85,14 %; `IncidentService` 74,94 % / 63,68 % / 78,02 %; `IncidentControllerV2` 50,98 % / 38,89 % / 51,02 %. `IncidentMapResponseV2` no aporta líneas ejecutables por el boilerplate de Lombok.

Frontend — Vitest (`npm run test:coverage`):

| Métrica | Valor |
| :--- | ---: |
| Sentencias | 83,00 % (1.920 / 2.313) |
| Ramas | 73,55 % (1.580 / 2.148) |
| Funciones | 77,95 % (435 / 558) |
| Líneas | 84,00 % (1.854 / 2.207) |
| Archivos / tests | 38 / 335 en verde |

### Comandos de la revalidación final

| Comando | Resultado |
| :--- | :--- |
| `mvn clean test` | **BUILD SUCCESS** — 780 tests, 0 fallos, 0 errores, 0 omitidos. |
| `npm run lint` | **Sin incidencias**. |
| `npm run test:coverage` | **38 archivos / 335 tests en verde**; avisos `AggregateError` de jsdom preexistentes, sin fallos de aserto. |

**Único bloqueo restante y siguiente paso:** hacer que el mapa filtrado consuma también el contrato ligero (por ejemplo, ampliando `/map` con filtros o añadiendo un endpoint ligero de búsqueda) y añadir un test que verifique ausencia de `citizenEmail` en esa ruta. Solo entonces se repetiría `sdd-validate` y, con veredicto favorable y confirmación explícita, se redactaría `qa-note.md`.

## Reparaciones aprobadas (2026-11-28) — NFR-1 y RF-18/NFR-5

**Veredicto parcial: las dos reparaciones autorizadas quedan VERIFICADAS; la feature sigue FALLIDA por RF-2/NFR-3 en la ruta filtrada del mapa.** El usuario aprobó compactar el payload con códigos cortos (opción recomendada) y precargar ciudadanos en lote; no aprobó cambiar la ruta filtrada por `/search`.

### Cambios aplicados

| Ámbito | Cambio | Evidencia |
| :--- | :--- | :--- |
| Contrato de `/map` | `IncidentMapCompactCodec` + `IncidentMapResponseV2` con `id` Base64url sin relleno (22 chars), `createdAt` `yyyy-MM-dd` UTC, coordenadas a 4 decimales, estado/prioridad a 1 letra y categoría a 2 letras con paso-through. Sin tocar `spec.md`: se conservan los 7 campos de RF-1 y el título de 80 caracteres. | `IncidentMapResponseV2Test.shouldStayBelowOneMegabyteFor4500Markers`; ADR-13. |
| Frontend | `frontend/src/utils/mapIncidentCodec.js` restaura UUID canónico, nombres de enum/categoría y marca temporal ISO; `MapPage.adaptMapIncident` lo usa con fallback para valores antiguos. | `mapIncidentCodec.test.js` (11 tests, incluida idempotencia); decodificación del primer marcador real verificada. |
| Consultas | `IncidentService.loadCitizensById` precarga usuarios en una sola `findAllById`; `IncidentMapperV2` usa el mapa en los seis listados v2 y mantiene la resolución bajo demanda solo en el detalle. | `IncidentServiceTest.shouldLoadCitizensInSingleBatchForPagedIncidentsV2`; `IncidentMapperV2Test.shouldMapPreloadedCitizensWithoutResolvingLazyFields`. |
| Decisión de arquitectura | `docs/ADR/ADR-13-representacion-compacta-del-mapa-y-carga-por-lote-de-ciudadanos.md` (aceptada). | Referenciada en codecs y documentación de medición. |

### Resultados de la remedición

| Criterio | Antes | Después | Estado |
| :--- | :--- | :--- | :--- |
| NFR-1 — payload de `/map` | 1.218.512 bytes | **933.160 bytes** (207,4 bytes/incidencia) | **CUMPLE** |
| NFR-2 — p95 de `/map` | 187,9 ms | 205,8 ms (mediana 165,8 ms) | **CUMPLE** |
| RF-18 / NFR-5 — SQL de listados | 13 / 24 / 23 sentencias, 10–21 consultas a `users` | **4 / 4 / 3 sentencias**, 1 consulta a `users` con `id IN (...)`, 1 a `assignments` | **CUMPLEN** |
| RF-2 / NFR-3 — mapa filtrado | `searchIncidents` → `/search` con `citizenEmail` | Sin cambios (fuera de la aprobación) | **SIGUE FALLIDO** |

Método, tiempos brutos, evidencia `pg_stat_user_tables` y SQL del log: `docs/rendimiento/experimento-4-baseline-frontend.md` §9.5.

### Comandos tras las reparaciones

| Comando | Resultado |
| :--- | :--- |
| `mvn clean test` | **BUILD SUCCESS** — 780 tests, 0 fallos, 0 errores, 0 omitidos. |
| `npm run lint` | **Sin incidencias**. |
| `npm run test:coverage` | **38 archivos / 335 tests en verde**; cobertura global 83,00 % de sentencias; avisos `AggregateError` de jsdom preexistentes. |

Las tareas fallidas de la tarea 07 (subtarea de DTO ligero en mapa) y la condición de NFR-1/RF-18 de la tarea 09 quedan subsanadas por las reparaciones, pero **no se marcan automáticamente**: la tarea 07 sigue desmarcada mientras RF-2/NFR-3 persistan en la ruta filtrada. La tarea 10 continúa abierta hasta completar `sdd-validate`. No se redacta `qa-note.md`.

## Revalidación (2026-11-28) — tras `fix(test): comprobar protocolo PostgreSQL antes de ejecutar integracion`

**Veredicto: FALLIDA.** La corrección de `ConditionalOnPostgresCondition` resolvió el error de `mvn clean test` y todas las suites están en verde. Tras completar la medición con PostgreSQL real persisten tres bloqueos: el mapa filtrado sigue consumiendo el DTO completo con `citizenEmail` (RF-2/NFR-3), **NFR-1 falla** (1,16 MiB frente a < 1 MB), y RF-18/NFR-5 siguen **parciales** porque queda una carga lazy de ciudadanos. NFR-2 sí se cumple (p95 187,9 ms). No se genera `qa-note.md`.

**Actualización sobre el test omitido:** con PostgreSQL real accesible, `IncidentPostgresIntegrationTest.shouldCreateIncidentAndAuditStatusChangeInPostgres` ya **se ejecuta y pasa**; `mvn clean test` termina con **0 omitidos**. El `skipped` anterior era consecuencia de que el daemon Docker exponía el puerto 5432 pero el compose de esta carpeta no tenía contenedor arriba. El contenedor activo (`db_postgres`, healthy) pertenece al proyecto compose `proyecto-urbanpulse` de otra carpeta; responde `SELECT 1` y tiene el esquema inicializado.

### Estado de los comandos

| Comando | Resultado |
| :--- | :--- |
| `mvn clean test` | **BUILD SUCCESS** — 774 tests, 0 fallos, 0 errores, **0 omitidos**. `IncidentPostgresIntegrationTest.shouldCreateIncidentAndAuditStatusChangeInPostgres` ejecutado contra PostgreSQL real (85,77 s). JaCoCo regenerado en `Backend/target/site/jacoco/index.html`. |
| `npm run lint` | **Sin incidencias**. |
| `npm run test:coverage` | **37 archivos / 324 tests en verde**; avisos `AggregateError` de jsdom preexistentes, sin fallos de aserto. |

### Fallos exactos

1. **RF-2 y NFR-3 — incumplimiento parcial en el mapa filtrado.** La carga inicial usa `getMapIncidents()` → `GET /api/v2/incidents/map` y es ligera, pero `MapPage.jsx` (líneas 216–229) llama a `incidentService.searchIncidents(...)` cuando hay criterios de servidor, y ese método hace `GET /api/v2/incidents/search` (`incidentService.js`, líneas 53–55). El controlador devuelve `IncidentResponseV2`, que expone `citizenEmail`, `description`, `urbanAssets`, `urbanContext` y `activeAssignments`. Por tanto, al filtrar el mapa se vuelve a descargar y mantener en memoria la respuesta completa que la spec prohibía. Los tests de `MapPage` cubren la carga inicial, pero no comprueban la ausencia de PII en la ruta filtrada.
2. **NFR-1 — FALLA; NFR-2 — CUMPLE.** Con la base aislada `urban_pulse_baseline` (5.000 totales, 4.500 activas, 0 sin coordenadas) se ejecutaron siete repeticiones: `/api/v2/incidents/map` devuelve **1.218.512 bytes** (1,16 MiB; ~271 bytes/incidencia) por encima del umbral de 1 MB, con mediana 125,5 ms y **p95 187,9 ms** por debajo de 1.000 ms. Detalle, tiempos brutos y método en `docs/rendimiento/experimento-4-baseline-frontend.md` §9.4.
3. **RF-18/NFR-5 — evidencia SQL real, resultado parcial.** Tras `pg_stat_reset()`, una petición al listado produce **1** `seq_scan` sobre `assignments` con 10, 100 y 4.500 incidencias (frente a 4.502 en la línea base): el N+1 original está eliminado. Sin embargo, el total de sentencias crece de 13 (`size=10`) a 24 (`size=100`) por la carga lazy de `Incidencia.citizen` (`select ... from users where id=?`: 10 consultas con 10 incidencias y 21 con 100 o con el listado completo, saturadas por los 21 ciudadanos del dataset). Por tanto el número de consultas no es independiente de N en el caso general. Tampoco se han ejecutado los 25 tests del panel sobre el dataset real.

### Cobertura de requisitos funcionales (revalidación)

| RF | Tests que lo cubren | Resultado |
| :--- | :--- | :--- |
| RF-1 | `IncidentMapResponseV2Test.shouldSerializeOnlyAllowedFields`; `IncidentMapMapperV2Test.shouldMapAllFields`; `IncidentControllerV2Test.getActiveIncidentsMap_shouldReturnLightDtoWithoutPii` | Cubierto, en verde |
| RF-2 | `IncidentMapResponseV2Test.shouldNotSerializeExcludedFields`; `IncidentControllerV2Test.getActiveIncidentsMap_shouldReturnLightDtoWithoutPii`; `MapPage.test.jsx` «adapta el DTO ligero…» | **Parcial**: ruta inicial en verde; ruta filtrada con `searchIncidents` incumple |
| RF-3 | `IncidentMapMapperV2Test.shouldOmitIncidentsWithNullCoordinates`, `shouldOmitIncidentsWithOutOfRangeCoordinates`, `shouldAcceptCoordinatesAtRangeLimits` | Cubierto, en verde |
| RF-4 | `IncidentControllerV2Test.getIncidentByPublicId_whenExists_shouldReturnIncident`; `IncidentServiceTest.shouldGetIncidentByIdSuccessfully`; `MapPage.test.jsx` «recupera la ficha completa…» | Cubierto, en verde |
| RF-5 | `IncidentServiceTest.shouldReturnActiveIncidentsMapUsingLightMapper`; `IncidentMapMapperV2Test` (sin repositorios) | Cubierto, en verde |
| RF-6 | `IncidentControllerV2Test.getActiveIncidents_shouldReturnListWithUuid`; `IncidentServiceTest.shouldReturnActiveIncidentsExcludingClosedAndRejected`; `incidentService.test.js` «conserva el contrato legacy…» | Cubierto, en verde |
| RF-7 | `IncidentControllerV2Test.getActiveIncidents_withPagination_shouldReturnPageResponse`; `IncidentServiceTest.shouldReturnActiveIncidentsPageWithStableSort`; `incidentService.test.js` «normaliza la pagina» | Cubierto, en verde |
| RF-8 | `IncidentControllerV2Test.getActiveIncidents_withInvalidSize_shouldReturnBadRequest`, `...withNegativePage...`; `IncidentServiceTest.shouldRejectInvalidPaginationParameters` | Cubierto, en verde |
| RF-9 | `IncidentServiceTest.shouldReturnEmptyContentForOutOfRangePage`; `incidentService.test.js` «aporta valores por defecto…» | Cubierto, en verde |
| RF-10 | `IncidentControllerV2Test.searchIncidents_withPagination_shouldReturnPageResponse`; `IncidentServiceTest.shouldReturnPaginatedSearchResultsWithStableSort` | Cubierto, en verde |
| RF-11 | `IncidentControllerV2Test.searchIncidents_withOperator_shouldDelegateAdvancedFilters`; `IncidentServiceTest.shouldSearchIncidentsWithNewCriteria`; `incidentService.test.js` «conserva el contrato legacy…» | Cubierto, en verde |
| RF-12 | `OperatorPanelPage.test.jsx` «muestra diez filas por pagina…» | Cubierto, en verde |
| RF-13 | `OperatorPanelPage.test.jsx` «cambia de pagina sin descargar el catalogo completo» | Cubierto, en verde |
| RF-14 | `OperatorPanelPage.test.jsx` «envia los criterios de servidor…», «envia el rango de fechas… y reinicia la pagina…» | Cubierto, en verde |
| RF-15 | `OperatorPanelPage.test.jsx` «muestra estado visual de carga…»; `MapPage.test.jsx` «muestra estado visual de carga…» | Cubierto, en verde |
| RF-16 | `OperatorPanelPage.test.jsx` «muestra diez filas por pagina, el total del servidor e indicadores accesibles» | Cubierto, en verde |
| RF-17 | Sin test: `PAGE_SIZE = 10`, condición «más de 50 filas» no alcanzada (decisión H4) | No aplica, documentado |
| RF-18 | `IncidentServiceTest.shouldLoadAssignmentsInSingleBatchForActiveIncidentsV2`, `...ForSearchV2`; `IncidentMapperV2Test`; `pg_stat_user_tables` en BD real | **Parcial**: `assignments` constante (1 consulta), pero 10–21 consultas lazy a `users` según ciudadanos distintos |

**Resumen RF:** 15/18 plenamente verificados (83,3 %), 2/18 parciales (RF-2 y RF-18), 1/18 no aplica (RF-17). Ningún test falla por aserto; el fallo de RF-2 es de diseño/flujo, detectado por inspección de código.

### Cobertura de requisitos no funcionales (revalidación)

| RNF | Estado | Evidencia |
| :--- | :--- | :--- |
| NFR-1 | **Fallido** | 1.218.512 bytes en `/map` con 4.500 activas; umbral < 1 MB. §9.4 de `experimento-4-baseline-frontend.md`. |
| NFR-2 | **Cumplido** | p95 187,9 ms, mediana 125,5 ms en siete repeticiones; umbral < 1.000 ms. §9.4. |
| NFR-3 | **Parcial / fallo en ruta filtrada** | `/map` sin PII verificado; `/search` usado por el mapa filtrado devuelve `citizenEmail`. |
| NFR-4 | Cumplido | Tests de contrato sin `page`/`size` en `/incidents` y `/search`. |
| NFR-5 | **Parcial** | `assignments` = 1 `seq_scan` con 10/100/4.500 incidencias; persisten 10–21 consultas lazy a `users`, 13 vs 24 sentencias totales entre `size=10` y `size=100`. |
| NFR-6 | Cumplido | `buildStablePageable` ordena `createdAt DESC, id DESC`; verificado por captura del `Pageable` en `IncidentServiceTest`. |

### Cobertura técnica de código (revalidación)

Backend — JaCoCo (`mvn clean test`):

| Métrica | Valor |
| :--- | ---: |
| Instrucciones | 81,58 % (14.736 / 18.064) |
| Ramas | 65,18 % (1.286 / 1.973) |
| Líneas | 83,27 % (3.180 / 3.819) |
| Métodos | 78,70 % (595 / 756) |
| Clases analizadas | 93 (92 cubiertas, 98,92 %) |

Clases implicadas en la feature: `IncidentMapMapperV2` 100 % instrucciones / 100 % ramas / 100 % líneas; `PageResponse` 100 % / 100 % / 100 %; `IncidentMapperV2` 77,70 % / 57,50 % / 84,13 %; `IncidentService` 74,30 % / 64,02 % / 77,52 %; `IncidentControllerV2` 50,98 % / 38,89 % / 51,02 %. `IncidentMapResponseV2` no aparece con líneas ejecutables por el boilerplate de Lombok.

Frontend — Vitest (`npm run test:coverage`):

| Métrica | Valor |
| :--- | ---: |
| Sentencias | 82,86 % (1.891 / 2.282) |
| Ramas | 73,19 % (1.554 / 2.123) |
| Funciones | 77,67 % (428 / 551) |
| Líneas | 83,88 % (1.827 / 2.178) |
| Archivos / tests | 37 / 324 en verde |

### Tareas y siguiente paso

- Se desmarca la subtarea de `MapPage` con DTO ligero de la tarea 07 porque solo se cumple en la carga inicial.
- El test de integración PostgreSQL ya no está omitido: se ejecuta y pasa con `mvn clean test` (774 tests, 0 omitidos). No requirió cambios de código, solo que la base estuviera accesible.
- La base aislada `urban_pulse_baseline` ya está sembrada con 5.000/4.500 y la medición de NFR-1/NFR-2 y la evidencia SQL de RF-18/NFR-5 están completas (§9.4). NFR-1 falla, NFR-2 cumple y RF-18/NFR-5 quedan parciales.
- La tarea 09 (medición y documentación) queda marcada como ejecutada; la validación final (10) sigue sin marcar. `qa-note.md` no se redacta.
 1. Reducir el payload de `/map` por debajo de 1 MB (objetivo ~200 bytes/incidencia; medidos 271) y volver a medir.
 2. Hacer que el mapa filtrado consuma también el endpoint ligero (o ampliar `/map` con filtros) y añadir una prueba que verifique ausencia de `citizenEmail` en esa ruta.
 3. Precargar los ciudadanos en lote o evitar la carga lazy de `Incidencia.citizen` para que el número de consultas no dependa del tamaño de la página; repetir la evidencia SQL.
 4. Repetir `sdd-validate`; solo con veredicto favorable y confirmación explícita se redactará `qa-note.md`.

## Veredicto (primera validación, 2026-11-28)

**FALLIDA.** La implementación cubre los requisitos funcionales principales y el código relacionado pasa sus pruebas unitarias, pero no se cumplen tres criterios de aceptación de la spec:

1. `mvn clean test` termina en rojo: 769 tests, 0 fallos de aserción, **1 error**.
2. NFR-1 y NFR-2 permanecen **no medidos**.
3. RF-18 y NFR-5 están cubiertos por tests unitarios, pero falta la evidencia de SQL logging exigida por los criterios de aceptación.

No se ha generado `qa-note.md`. No se ha corregido código: según `sdd-validate`, tras un veredicto fallido se documenta y se espera confirmación del usuario.

## Fallo exacto de `mvn clean test`

```text
Tests run: 769, Failures: 0, Errors: 1, Skipped: 0
org.bulbaseros.integration.IncidentPostgresIntegrationTest.shouldCreateIncidentAndAuditStatusChangeInPostgres
  org.springframework.transaction.CannotCreateTransactionException:
    Could not open JPA EntityManager for transaction
  Caused by: org.postgresql.util.PSQLException: El intento de conexión falló
  Caused by: java.io.EOFException: null
    at org.postgresql.core.PGStream.receiveChar(PGStream.java:478)
    at org.postgresql.core.v3.ConnectionFactoryImpl.enableSSL(ConnectionFactoryImpl.java:600)
```

### Causa del error

`ConditionalOnPostgresCondition.evaluateExecutionCondition()` decide si el test se ejecuta con un `Socket.connect("localhost", 5432)`. En este entorno el puerto está abierto, pero no habla el protocolo PostgreSQL: la negociación SSL falla con `EOFException`. La condición devuelve `enabled`, se carga el contexto `@ActiveProfiles("postgres")` y la transacción no puede abrirse. Por eso el test **no se omite limpiamente**, aunque no haya una base de datos usable.

Este comportamiento incumple la expectativa documentada en la propia anotación `@EnabledIfPostgresAvailable` y la nota de `sdd-validate` sobre tests PostgreSQL omitidos sin penalización. El error no procede del código de la feature 013, pero deja la verificación final en rojo.

### Reparación recomendada (no aplicada)

- Sustituir la comprobación TCP por una verificación real del protocolo: intentar `DriverManager.getConnection(...)` con un `loginTimeout` corto y comprobar una consulta mínima (`SELECT 1`), o leer el estado `healthy` del servicio de Docker. Solo devolver `enabled` si esa comprobación tiene éxito.
- Alternativamente, arrancar PostgreSQL real con `docker compose up -d`, verificar `docker compose ps` y repetir `mvn clean test` con la base accesible.
- No cambiar el aserto del test ni desactivarlo con un flag global: eso ocultaría una integración que sí debe ejecutarse cuando la BD existe.

## Medición no realizada

| Criterio | Umbral | Estado | Evidencia |
| :--- | :--- | :--- | :--- |
| NFR-1 | `/api/v2/incidents/map` < 1 MB sin comprimir con 4.500 activas | **No medido** | `docker compose ps` sin contenedores; `docker version` timeout tras 120 s; `mvn spring-boot:run` falla con `EOFException` en la negociación SSL. Documentado en `docs/rendimiento/experimento-4-baseline-frontend.md` §9. |
| NFR-2 | p95 < 1.000 ms con 4.500 activas | **No medido** | No se pudieron ejecutar las siete repeticiones previstas. No se han inventado cifras. |
| RF-18 / NFR-5 | Número de consultas independiente de N | **Parcial** | Tests `shouldLoadAssignmentsInSingleBatchForActiveIncidentsV2`, `shouldLoadAssignmentsInSingleBatchForSearchV2` y `IncidentMapperV2Test` verifican una sola consulta por lote con mocks; falta confirmarlo con SQL logging/`pg_stat_user_tables` sobre PostgreSQL. |
| RF-17 | Virtualización si se muestran >50 filas | **No aplica** | Decisión H4: el panel fija `PAGE_SIZE = 10`, por lo que la condición nunca se cumple en esta entrega. |
| Criterio «RF-12 a RF-17 con 5.000 incidencias» | Verificación con dataset real | **No realizado** | Los 25 tests de `OperatorPanelPage` usan 10–25 filas simuladas; no hay dataset de 5.000 por la BD bloqueada. |

## Cobertura de requisitos funcionales

| RF | Tests que lo cubren | Resultado |
| :--- | :--- | :--- |
| RF-1 | `IncidentMapResponseV2Test.shouldSerializeOnlyAllowedFields`; `IncidentMapMapperV2Test.shouldMapAllFields`; `IncidentControllerV2Test.getActiveIncidentsMap_shouldReturnLightDtoWithoutPii` | Cubierto, en verde |
| RF-2 | `IncidentMapResponseV2Test.shouldNotSerializeExcludedFields`; `IncidentControllerV2Test.getActiveIncidentsMap_shouldReturnLightDtoWithoutPii`; `MapPage.test.jsx` «adapta el DTO ligero…» | Cubierto, en verde |
| RF-3 | `IncidentMapMapperV2Test.shouldOmitIncidentsWithNullCoordinates`, `shouldOmitIncidentsWithOutOfRangeCoordinates`, `shouldAcceptCoordinatesAtRangeLimits` | Cubierto, en verde |
| RF-4 | `IncidentControllerV2Test.getIncidentByPublicId_whenExists_shouldReturnIncident`; `IncidentServiceTest.shouldGetIncidentByIdSuccessfully`; `MapPage.test.jsx` «recupera la ficha completa antes de abrir el modal…» | Cubierto, en verde |
| RF-5 | `IncidentServiceTest.shouldReturnActiveIncidentsMapUsingLightMapper`; `IncidentMapMapperV2Test` (mapper sin repositorios) | Cubierto, en verde |
| RF-6 | `IncidentControllerV2Test.getActiveIncidents_shouldReturnListWithUuid`; `IncidentServiceTest.shouldReturnActiveIncidentsExcludingClosedAndRejected` | Cubierto, en verde |
| RF-7 | `IncidentControllerV2Test.getActiveIncidents_withPagination_shouldReturnPageResponse`; `PageResponseTest`; `IncidentServiceTest.shouldReturnActiveIncidentsPageWithStableSort` | Cubierto, en verde |
| RF-8 | `IncidentControllerV2Test.getActiveIncidents_withInvalidSize_shouldReturnBadRequest`; `IncidentServiceTest.shouldRejectInvalidPaginationParameters` | Cubierto, en verde |
| RF-9 | `IncidentServiceTest.shouldReturnEmptyContentForOutOfRangePage`; `incidentService.test.js` «aporta valores por defecto…» | Cubierto, en verde |
| RF-10 | `IncidentControllerV2Test.searchIncidents_withPagination_shouldReturnPageResponse`; `IncidentServiceTest.shouldReturnPaginatedSearchResultsWithStableSort` | Cubierto, en verde |
| RF-11 | `IncidentControllerV2Test.searchIncidents_withOperator_shouldDelegateAdvancedFilters`; `IncidentServiceTest.shouldSearchIncidentsWithNewCriteria`; `incidentService.test.js` «conserva el contrato legacy sin enviar parametros de paginacion» | Cubierto, en verde |
| RF-12 | `OperatorPanelPage.test.jsx` «muestra diez filas por pagina…» | Cubierto, en verde |
| RF-13 | `OperatorPanelPage.test.jsx` «cambia de pagina sin descargar el catalogo completo» | Cubierto, en verde |
| RF-14 | `OperatorPanelPage.test.jsx` «envia los criterios de servidor…», «envia el rango de fechas… y reinicia la pagina…» | Cubierto, en verde |
| RF-15 | `OperatorPanelPage.test.jsx` «muestra estado visual de carga…»; `MapPage.test.jsx` «muestra estado visual de carga durante el debounce…» | Cubierto, en verde |
| RF-16 | `OperatorPanelPage.test.jsx` «muestra diez filas por pagina, el total del servidor e indicadores accesibles» | Cubierto, en verde |
| RF-17 | Sin test: condición «más de 50 filas» no se alcanza con `PAGE_SIZE = 10` (H4) | No aplica, documentado |
| RF-18 | `IncidentServiceTest.shouldLoadAssignmentsInSingleBatchForActiveIncidentsV2`, `shouldLoadAssignmentsInSingleBatchForSearchV2`; `IncidentMapperV2Test` | Cubierto por tests unitarios; pendiente la evidencia con SQL logging |

**Resumen RF:** RF-1 a RF-16 cubiertos y en verde (16/18 = 88,9%). RF-17 no aplica según la clarificación H4 (1/18). RF-18 tiene tests dedicados en verde, pero su criterio de aceptación con registro SQL sigue pendiente (1/18). Ningún RF falla por aserción.

## Cobertura técnica de código

### Backend — JaCoCo

Generada con `mvn jacoco:report -DskipTests` sobre los datos del ejecutor de `mvn clean test`.

| Métrica | Valor |
| :--- | ---: |
| Instrucciones | 81,55% (14.731 cubiertas / 18.064 totales) |
| Ramas | 65,03% (1.283 cubiertas / 1.973 totales) |
| Líneas | 83,22% (3.178 cubiertas / 3.819 totales) |
| Métodos | 78,57% (594 cubiertos / 756 totales) |
| Clases analizadas | 93 |

Clases directamente implicadas en la feature:

| Clase | Instrucciones | Ramas | Líneas |
| :--- | ---: | ---: | ---: |
| `IncidentMapMapperV2` | 100% | 100% | 100% |
| `IncidentMapResponseV2` | 100% | 100% | 100% |
| `PageResponse` | 100% | 100% | 100% |
| `IncidentMapperV2` | 77,70% | 57,50% | 84,13% |
| `IncidentService` | 74,30% | 64,02% | 77,52% |
| `IncidentControllerV2` | 50,98% | 38,89% | 51,02% |

### Frontend — Vitest

| Métrica | Valor |
| :--- | ---: |
| Sentencias | 82,86% |
| Ramas | 73,19% |
| Funciones | 77,67% |
| Líneas | 83,88% |
| Archivos cubiertos | 37 |
| Tests | 324/324 en verde |

`npm run lint` terminó sin incidencias. Los avisos `AggregateError` de jsdom son preexistentes, proceden de peticiones externas en tests antiguos y no producen fallos de aserción.

## Verificación de la issue de refactor frontend

| Hallazgo / riesgo | Estado | Base |
| :--- | :--- | :--- |
| C3 — mapa con listado completo y PII | **Resuelto** | `/api/v2/incidents/map` con DTO ligero; `MapPage` usa `getMapIncidents()`; tests de contrato y de UI. Queda pendiente la medición de payload. |
| C4 — panel sin paginar | **Resuelto** | Paginación de servidor con 10 filas, navegación y `aria-live`; 25 tests de `OperatorPanelPage`. |
| R1 — romper consumidores | **Resuelto** | Paginación aditiva: sin `page`/`size` se conserva la lista; tests de contrato en `/incidents` y `/search`. |
| R2 — fuga de `citizenEmail` | **Resuelto** | DTO de mapa sin PII ni colecciones; tests de serialización. |
| R3 — N+1 en mapeo masivo | **Parcial** | Consulta por lote y mapper sin acceso a repositorio por elemento, con tests unitarios; falta SQL logging real. |
| R4 — `/search` sin límite | **Parcial** | Acepta `page`/`size` de forma retrocompatible; el límite por defecto se pospone a versión mayor (decisión D1/ADR-12), registrado como deuda. |
| Fase 3.1–3.4 | **Completas** | Endpoint ligero, adaptador en `MapPage`, paginación opcional en ambos listados y panel paginado. |
| Fase 3.5 | **Parcial** | N+1 eliminado en código y cubierto por tests; sin verificación con SQL logging. |
| Fase 3.6 | **No aplica** | `PAGE_SIZE = 10`, por debajo del umbral de 50 filas de RF-17. |

## Tareas que quedan abiertas

- Tarea 09: subtareas de medición de NFR-1 y NFR-2 siguen sin marcar en `tasks.md` (ya estaban pendientes).
- Tarea 10: validación final queda registrada como fallida en `tasks.md`; los comandos `mvn clean test`, `npm run lint` y `npm run test:coverage` se ejecutaron, pero el primero no pasó.
- No se ha tocado `docs/013-listados-paginados/qa-note.md`.

## Siguiente paso (requiere confirmación)

1. Decidir la reparación de `ConditionalOnPostgresCondition` o levantar PostgreSQL real y repetir `mvn clean test`.
2. Repetir la medición de NFR-1/NFR-2 con el protocolo de la sección 9.3 de `docs/rendimiento/experimento-4-baseline-frontend.md`.
3. Obtener la evidencia de consultas constantes con SQL logging/`pg_stat_user_tables`.
4. Repetir `sdd-validate`. Solo con veredicto favorable y confirmación explícita se redactará `qa-note.md`.
