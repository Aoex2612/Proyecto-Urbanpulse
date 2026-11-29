# 013 — Tarea 10: reparación de la detección de PostgreSQL

**Fecha:** 2026-11-28
**Rama:** `refactor/feature13_listados_paginado`
**Alcance:** corrección de la condición de ejecución del test de integración PostgreSQL. La validación final de la tarea 10 (RF-1 a RF-18, NFR-1 a NFR-6 y casos límite) la ejecuta el agente principal, no este subagente.

## Causa

`ConditionalOnPostgresCondition` comprobaba solo `Socket.connect("localhost", 5432)`. En este entorno el puerto está abierto, pero el servicio no habla PostgreSQL: el driver aborta la negociación SSL con `EOFException`. La condición devolvía `enabled`, se cargaba el perfil `postgres` y `IncidentPostgresIntegrationTest` fallaba con `CannotCreateTransactionException` (1 error sobre 769 tests). Detalle en `repare.md`.

## Cambio

- `Backend/src/test/java/org/bulbaseros/integration/ConditionalOnPostgresCondition.java`: sustituida la comprobación TCP por una sonda JDBC real con `DriverManager.getConnection(...)` contra `jdbc:postgresql://localhost:5432/urban_pulse_db` (usuario `admin`, password `database`, valores de `application-postgres.properties`), `loginTimeout` de 2 segundos y `SELECT 1`. Solo devuelve `enabled` si la consulta devuelve una fila; `SQLException`, errores de negociación SSL, driver ausente o timeout devuelven `disabled` con el motivo. Se cierran `ResultSet`, `Statement` y `Connection` mediante try-with-resources y se restaura el `loginTimeout` previo.
- El proveedor de conexiones es inyectable (`ConnectionProvider`, constructor paquete) para probar la condición sin abrir sockets reales; se actualizó el Javadoc para describir la validación de protocolo.
- `Backend/src/test/java/org/bulbaseros/integration/ConditionalOnPostgresConditionTest.java`: nuevo test unitario con mocks de JDBC para los casos `SELECT 1` correcto (enabled, cierre de recursos, credenciales y timeout restaurado), `SQLException` al conectar, `SQLException` en la consulta, consulta sin filas y error de driver/tiempo de espera (disabled). No se modificó el aserto del test de integración ni se introdujo un flag global.
- `features/013-listados-paginados/tasks.md`: marcada únicamente la subtarea de corrección de la condición (tarea 10); las dos subtareas de validación final permanecen sin marcar.

## Tests

| Comando | Resultado |
| :--- | :--- |
| `mvn -Dtest=ConditionalOnPostgresConditionTest test` | Tests run: 5, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS |
| `mvn clean test` | Tests run: 774, Failures: 0, Errors: 0, Skipped: 1 — BUILD SUCCESS |

El único test omitido es `IncidentPostgresIntegrationTest.shouldCreateIncidentAndAuditStatusChangeInPostgres`, que ahora se salta limpiamente porque no hay una base PostgreSQL funcional; antes producía el error que dejaba la suite en rojo.

## Commit

`fix(test): comprobar protocolo PostgreSQL antes de ejecutar integracion`

## Estado y siguiente paso

Quedan pendientes las acciones propias de la validación final: revisión de RF/NFR y casos límite, medición de NFR-1 y NFR-2, evidencia de SQL logging para RF-18/NFR-5, y el veredicto `sdd-validate`. `repare.md` y `qa-note.md` permanecen sin cambios; `qa-note.md` no se redacta hasta que el agente principal complete la validación.

> Actualización (2026-11-28, tras la revalidación): el párrafo anterior refleja el estado en que se hizo el commit. Con PostgreSQL real accesible, `mvn clean test` termina con 774 tests, 0 fallos, 0 errores y **0 omitidos**; `IncidentPostgresIntegrationTest` se ejecuta y pasa (85,77 s). El contenedor `db_postgres` está gestionado por el compose del proyecto `proyecto-urbanpulse` en otra carpeta. La medición de NFR-1/NFR-2 y la evidencia SQL de RF-18/NFR-5 también se completaron sobre `urban_pulse_baseline` (§9.4 de `experimento-4-baseline-frontend.md`): NFR-1 falla, NFR-2 cumple y RF-18/NFR-5 quedan parciales. `repare.md` sí ha sido actualizado con el detalle; `qa-note.md` sigue sin redactarse.

> Actualización (2026-11-28, tras las reparaciones aprobadas): NFR-1 y RF-18/NFR-5 se repararon con ADR-13 (codificación compacta del mapa y precarga por lote de ciudadanos). La remedición sobre el mismo dataset da 933.160 bytes en `/map` (p95 205,8 ms) y 4/4/3 sentencias SQL en los listados, con una sola consulta a `users`. `mvn clean test` termina con 780 tests en verde, `npm run lint` sin incidencias y `npm run test:coverage` con 335 tests en verde. RF-2/NFR-3 siguen fallidos en la ruta filtrada del mapa, fuera de la aprobación; veredicto y detalle en `repare.md` y `experimento-4-baseline-frontend.md` §9.5. `qa-note.md` sigue sin redactarse.
