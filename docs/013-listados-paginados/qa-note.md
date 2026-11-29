# Nota QA — Feature 013: Lectura paginada y respuesta ligera de incidencias

**Fecha:** 2026-11-29
**Rama:** `refactor/feature13_listados_paginado`
**Spec:** `features/013-listados-paginados/spec.md` (aprobada el 2026-11-28)
**Fase:** `sdd-validate` ejecutado en la sesión principal, sin delegar en subagente.

## Veredicto

**Validación superada.** La implementación cumple los criterios funcionales y no funcionales de la especificación. El último bloqueo — RF-2/NFR-3 en la ruta filtrada del mapa — quedó resuelto ampliando `GET /api/v2/incidents/map` con los filtros de `/search` y devolviendo siempre el DTO ligero (ADR-14), sin modificar el contrato retrocompatible de ADR-12.

- **RF:** 17/18 verificados (94,4 %); RF-17 no aplica por decisión de la spec (`PAGE_SIZE = 10`, umbral de 50 filas no alcanzado). Cero requisitos fallidos.
- **NFR:** 6/6 cumplidos.
- **Tareas:** 01–10 completadas en `tasks.md`.
- Sin tests fallidos ni omitidos: `IncidentPostgresIntegrationTest` se ejecuta contra PostgreSQL real.

## Trazabilidad de requisitos funcionales (EARS) y cobertura de tests

| Requisito (EARS) | Evidencia | Resultado |
| :--- | :--- | :--- |
| **RF-1** CUANDO el mapa solicite incidencias, EL SISTEMA devolverá solo id, coordenadas, estado, prioridad, categoría, fecha de creación y título corto. | `IncidentMapResponseV2Test.shouldSerializeOnlyAllowedFields`; `IncidentMapMapperV2Test.shouldMapAllFields`; `IncidentControllerV2Test.getActiveIncidentsMap_shouldReturnLightDtoWithoutPii`; `MapPage.test.jsx`. | Cumplido |
| **RF-2** EL SISTEMA no incluirá correo del ciudadano, descripción, activos, contexto ni asignaciones en la respuesta del mapa. | `IncidentMapResponseV2Test.shouldNotSerializeExcludedFields`; `IncidentControllerV2Test.getActiveIncidentsMap_withFilters_shouldReturnLightDtoWithoutPii`; `IncidentServiceTest` (sobrecarga filtrada); `MapPage.test.jsx` «al aplicar filtros no expone citizenEmail ni datos pesados en los marcadores»; `incidentService.test.js`. | Cumplido (carga inicial **y** filtrada) |
| **RF-3** SI una incidencia activa carece de coordenadas válidas, ENTONCES EL SISTEMA la omitirá del mapa. | `IncidentMapMapperV2Test.shouldOmitIncidentsWithNullCoordinates`, `shouldOmitIncidentsWithOutOfRangeCoordinates`, `shouldAcceptCoordinatesAtRangeLimits`. | Cumplido |
| **RF-4** EL SISTEMA mantendrá la ficha completa mediante la consulta de detalle existente. | `IncidentControllerV2Test.getIncidentByPublicId_whenExists_shouldReturnIncident`; `IncidentServiceTest.shouldGetIncidentByIdSuccessfully`; `MapPage.test.jsx` «recupera la ficha completa antes de abrir el modal». | Cumplido |
| **RF-5** CUANDO se solicite la respuesta ligera, EL SISTEMA no resolverá activos, contexto, asignaciones ni correo. | `IncidentServiceTest.shouldReturnActiveIncidentsMapUsingLightMapper` y sobrecarga filtrada; `IncidentMapMapperV2Test` sin dependencias de repositorio. | Cumplido |
| **RF-6** CUANDO un cliente solicite un listado sin paginación, EL SISTEMA devolverá la misma forma y contenido que antes. | `IncidentControllerV2Test.getActiveIncidents_shouldReturnListWithUuid`; `IncidentServiceTest.shouldReturnActiveIncidentsExcludingClosedAndRejected`; `incidentService.test.js` «conserva el contrato legacy». | Cumplido |
| **RF-7** CUANDO indique página y tamaño, EL SISTEMA devolverá el contenido con `totalElements`, `totalPages`, `page` y `size`. | `IncidentControllerV2Test.getActiveIncidents_withPagination_shouldReturnPageResponse`; `PageResponseTest`; `IncidentServiceTest.shouldReturnActiveIncidentsPageWithStableSort`; `incidentService.test.js`. | Cumplido |
| **RF-8** SI el tamaño no está entre 1 y 100, ENTONCES EL SISTEMA rechazará la petición con error de validación comprensible. | `IncidentControllerV2Test.getActiveIncidents_withInvalidSize_shouldReturnBadRequest`, `...withNegativePage...`; `IncidentServiceTest.shouldRejectInvalidPaginationParameters`. | Cumplido |
| **RF-9** SI la página está fuera de rango, ENTONCES EL SISTEMA devolverá una página vacía con metadatos correctos. | `IncidentServiceTest.shouldReturnEmptyContentForOutOfRangePage`; `incidentService.test.js`. | Cumplido |
| **RF-10** CUANDO se combinen criterios y paginación, EL SISTEMA aplicará ambos y devolverá el total filtrado. | `IncidentControllerV2Test.searchIncidents_withPagination_shouldReturnPageResponse`; `IncidentServiceTest.shouldReturnPaginatedSearchResultsWithStableSort`. | Cumplido |
| **RF-11** CUANDO se busque sin paginación, EL SISTEMA devolverá la misma forma y contenido que antes. | `IncidentControllerV2Test.searchIncidents_withOperator_shouldDelegateAdvancedFilters`; `IncidentServiceTest.shouldSearchIncidentsWithNewCriteria`; `incidentService.test.js`. | Cumplido |
| **RF-12** CUANDO el operador abra el panel, EL SISTEMA mostrará 10 incidencias por página. | `OperatorPanelPage.test.jsx` «muestra diez filas por página…». | Cumplido |
| **RF-13** CUANDO el operador cambie de página, EL SISTEMA solicitará solo esa página y no recargará el catálogo. | `OperatorPanelPage.test.jsx` «cambia de página sin descargar el catálogo completo». | Cumplido |
| **RF-14** CUANDO se apliquen o modifiquen filtros, EL SISTEMA reiniciará en la primera página y consultará al servidor. | `OperatorPanelPage.test.jsx` «envía los criterios de servidor…» y «envía el rango de fechas… y reinicia la página». | Cumplido |
| **RF-15** MIENTRAS cargue una página, EL SISTEMA mostrará y anunciará el estado de carga a tecnologías de asistencia. | `OperatorPanelPage.test.jsx` «muestra estado visual de carga…»; `MapPage.test.jsx`. | Cumplido |
| **RF-16** EL SISTEMA mostrará el total de resultados y la página actual sobre el total de páginas. | `OperatorPanelPage.test.jsx` «muestra diez filas, el total del servidor e indicadores accesibles». | Cumplido |
| **RF-17** DONDE se permitan más de 50 filas, EL SISTEMA mantendrá el desplazamiento fluido con virtualización. | Sin test: decisión de la spec, el panel fija `PAGE_SIZE = 10`. | No aplica |
| **RF-18** CUANDO se recuperen N incidencias activas, EL SISTEMA ejecutará un número de consultas independiente de N. | `IncidentServiceTest.shouldLoadAssignmentsInSingleBatchForActiveIncidentsV2`, `...ForSearchV2`, `shouldLoadCitizensInSingleBatchForPagedIncidentsV2`; `IncidentMapperV2Test`; evidencia SQL en `experimento-4-baseline-frontend.md` §9.5 (4/4/3 sentencias). | Cumplido |

### Requisitos no funcionales

| Requisito | Evidencia | Resultado |
| :--- | :--- | :--- |
| NFR-1 — `/map` < 1 MB con 4.500 activas | 933.160 bytes (207,4 bytes/incidencia), §9.5. | Cumplido |
| NFR-2 — p95 < 1.000 ms en `/map` | p95 205,8 ms, mediana 165,8 ms, §9.5. | Cumplido |
| NFR-3 — sin datos personales en el mapa | Pruebas de ausencia de `citizenEmail` en las rutas inicial y filtrada; JSON real inspeccionado. | Cumplido |
| NFR-4 — contrato sin `page`/`size` intacto | Tests de contrato en `/incidents` y `/search`. | Cumplido |
| NFR-5 — consultas constantes por página | 4 sentencias con 10 y 100 elementos, 3 con el listado completo; una consulta a `users` por lote, §9.5. | Cumplido |
| NFR-6 — orden estable entre páginas | `createdAt DESC, id DESC`, verificado por captura del `Pageable` en `IncidentServiceTest`. | Cumplido |

## Cobertura técnica de código

### Backend — JaCoCo

Generado por `mvn clean test` en `Backend/target/site/jacoco/index.html` (94 clases analizadas, 93 cubiertas).

| Métrica | Cobertura |
| :--- | ---: |
| Instrucciones | 81,70 % (15.120 / 18.507) |
| Ramas | 65,18 % (1.333 / 2.045) |
| Líneas | 83,36 % (3.261 / 3.912) |
| Métodos | 78,89 % (613 / 777) |

Clases implicadas en la feature: `IncidentMapMapperV2` 100 % instrucciones / 100 % ramas / 100 % líneas; `IncidentMapCompactCodec` 98 % / 92 % / 97,22 %; `IncidentMapperV2` 78 % / 65 % / 85,14 %; `IncidentService` 74 % / 63 % / 78,01 %; `IncidentControllerV2` 56 % / 42 % / 54,10 %. `IncidentMapResponseV2` no aporta líneas ejecutables por el boilerplate de Lombok.

### Frontend — Vitest

Generado por `npm run test:coverage` en `frontend/coverage/index.html`.

| Métrica | Cobertura |
| :--- | ---: |
| Sentencias | 83,31 % |
| Ramas | 73,93 % |
| Funciones | 78,27 % |
| Líneas | 84,29 % |
| Archivos / tests | 38 / 337 en verde |

## Validación ejecutada

| Comando | Resultado |
| :--- | :--- |
| `cd Backend && mvn clean test` | **BUILD SUCCESS** — 782 tests, 0 fallos, 0 errores, 0 omitidos (2:33 min). |
| `cd frontend && npm run lint` | Sin incidencias. |
| `cd frontend && npm run test:coverage` | 38 archivos / 337 tests en verde; avisos `AggregateError` de jsdom preexistentes, sin fallos de aserto. |

`IncidentPostgresIntegrationTest` se ejecuta contra PostgreSQL real y pasa. Los avisos de jsdom proceden de peticiones externas en tests antiguos y no afectan al resultado.

## Prueba manual mínima

1. Levantar PostgreSQL (`docker compose up -d`), arrancar el backend (`cd Backend && mvn spring-boot:run`) y el frontend (`cd frontend && npm run dev`), e iniciar sesión.
2. Abrir el mapa y mirar la pestaña *Red* del navegador: debe aparecer `GET /api/v2/incidents/map` y la respuesta solo con `id`, `title`, `category`, `latitude`, `longitude`, `status`, `priority` y `createdAt`. Buscar `citizenEmail` en la respuesta: cero coincidencias.
3. Aplicar un filtro de texto, categoría o distrito: la petición debe seguir siendo `GET /api/v2/incidents/map` (con parámetros en la URL) y la respuesta no debe contener `citizenEmail`, `description`, `urbanAssets` ni `activeAssignments`. Pulsar un marcador: el modal muestra la ficha completa desde `/api/v2/incidents/{id}`.
4. Abrir el panel de operador: 10 filas por página. Pulsar «siguiente»: solo se pide esa página y el total no cambia. Cambiar un filtro: vuelve a la página 1 y aparece el indicador «Cargando…» anunciado para lectores de pantalla, junto a «Página X de Y».
5. Comprobar el contrato retrocompatible con `curl`: `/api/v2/incidents` devuelve una lista; `/api/v2/incidents?page=0&size=10` devuelve `content`, `totalElements`, `totalPages`, `page` y `size`; `size=0` o `size=101` devuelve 400; una página muy alta devuelve `content` vacío con metadatos correctos.

## Referencias

- `docs/013-listados-paginados/repare.md` — historial de validaciones y reparaciones (ADR-13 y ADR-14).
- `docs/ADR/ADR-12-contrato-de-lectura-de-listados-de-incidencias.md`
- `docs/ADR/ADR-13-representacion-compacta-del-mapa-y-carga-por-lote-de-ciudadanos.md`
- `docs/ADR/ADR-14-filtrado-del-mapa-sobre-el-contrato-ligero.md`
- `docs/rendimiento/experimento-4-baseline-frontend.md` §9.5 — medición final de payload, latencia y consultas SQL.
