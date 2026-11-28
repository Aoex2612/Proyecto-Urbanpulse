# 013 — Repare: validación fallida

**Fecha:** 2026-11-28
**Rama:** `refactor/feature13_listados_paginado`
**Spec:** `features/013-listados-paginados/spec.md` (aprobada el 2026-11-28)
**Fase:** tarea 10 — `sdd-validate` ejecutado en la sesión principal, sin delegar en subagente.

## Veredicto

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
