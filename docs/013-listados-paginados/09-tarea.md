# 013 — Tarea 09: medición y documentación de rendimiento

**Fecha:** 2026-11-28
**Rama:** `refactor/feature13_listados_paginado`
**Estado de la medición:** bloqueada por entorno; documentada sin cifras estimadas.

## Objetivo

Repetir la medición de la sección 6.1 de `docs/rendimiento/experimento-4-baseline-frontend.md` con el mismo dataset de 4.500 incidencias activas y registrar el antes/después de NFR-1 y NFR-2, además de completar la documentación de las diez tareas de la spec.

## Acciones realizadas

1. Se intentó `docker compose ps`: no hay contenedores del proyecto levantados.
2. Se intentó `docker version --format "{{.Server.Version}}"`: el comando no devolvió respuesta y terminó por timeout tras 120 s.
3. Se comprobó `127.0.0.1:5432`: el puerto está abierto, pero no corresponde a un servidor PostgreSQL funcional.
4. Se arrancó el backend con `mvn spring-boot:run` y la configuración estándar. Falló durante la inicialización de JPA con `org.postgresql.util.PSQLException: El intento de conexión falló`, causado por `java.io.EOFException` en `PGStream.receiveChar` al negociar SSL. El proceso se detuvo sin modificar datos.
5. Se documentó el bloqueo en la sección 9 de `docs/rendimiento/experimento-4-baseline-frontend.md` y se actualizó el `plan.md` con el estado de NFR-1 y NFR-2.
6. Se completaron los documentos `01-tarea.md` a `09-tarea.md`; el `07-tarea.md` y el `08-tarea.md` se crearon con sus tareas respectivas.

## Resultado

| Criterio | Estado |
| :--- | :--- |
| NFR-1 — payload del mapa < 1 MB | **No medido**. Sin conexión PostgreSQL no se puede comprobar el payload con 4.500 activas. |
| NFR-2 — p95 del mapa < 1.000 ms | **No medido**. No se han ejecutado las siete repeticiones previstas. |
| NFR-3 — sin PII ni colecciones en `/map` | Verificado por tests de contrato y serialización. |
| NFR-4 / NFR-6 — paginación aditiva y orden estable | Verificado por tests de controlador, servicio y adaptador. |
| NFR-5 — fin del N+1 | Verificado por tests con número constante de consultas; pendiente de reconfirmar con `pg_stat_user_tables`. |
| Panel con 10 filas y sin descarga completa | Verificado por 25 tests de `OperatorPanelPage`. |
| Métricas de navegador (TTI, LCP, DOM, memoria, FPS) | Siguen pendientes desde la línea base; requieren automatización de Chrome no instalada. |

No se han rellenado cifras estimadas: la spec exige que la comparación use el mismo dataset y método que la medición del 2026-11-26.

## Decisiones

- Se aplica la decisión H5 de clarificación: si PostgreSQL no está disponible, documentar como **no medido** en lugar de inferir valores.
- Se dejan las subtareas de medición sin marcar en `tasks.md`; marcarlas daría a entender que NFR-1 y NFR-2 están validados, lo cual sería falso.
- Se registra el procedimiento exacto para completar la medición en cuanto el entorno esté disponible (sección 9.3 del experimento 4).

## Problemas encontrados

- Docker Desktop no responde en la sesión actual, aunque el puerto 5432 está publicado/abierto. El servicio que escucha no habla PostgreSQL, por lo que el driver JDBC aborta la negociación SSL.
- No hay cliente `psql` instalado, así que no se pudo verificar el dataset por una vía alternativa.
- La falta de medición impide dar por cerrados NFR-1 y NFR-2; la tarea 10 debe reflejar ese estado como **pendiente de medición**, no como incumplimiento ni como éxito.

## Siguiente paso

Tarea 10: validación final contra RF-1 a RF-18, NFR-1 a NFR-6 y casos límite, con ejecución de `mvn clean test`, `npm run lint` y `npm run test:coverage`.
