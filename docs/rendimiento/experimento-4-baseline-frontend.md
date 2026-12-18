# Experimento 4: Línea base de rendimiento del frontend (Issue #60)

**Estado:** línea base de API v2, bundle y cobertura completada; métricas de navegador pendientes. Medición «después» de la Spec 013 completada y repetida el 2026-11-28 tras las reparaciones aprobadas (sección 9, §9.4 y §9.5).

**Fecha de definición:** 2026-11-26

**Tareas relacionadas:** Fase 0.4 de `docs/issue-refactor-frontend.md`, Specs 012, 013 y 014, ADR-11 y ADR-12.

## 1. Objetivo

Disponer de una línea base reproducible del rendimiento de las dos vistas críticas de UrbanPulse con un conjunto de 5.000 incidencias activas:

* `/map` (vista cartográfica).
* `/operator-panel` (tabla de triaje).

La línea base debe medir el estado **antes** de aplicar las optimizaciones de las Specs 012 y 013, y repetirse **después** con el mismo entorno, dataset y método para poder comparar cifras. El `plan.md` de cada spec debe citar este documento y registrar en él sus resultados antes/después.

## 2. Entorno de referencia

| Elemento | Valor |
| :--- | :--- |
| Backend | Spring Boot, Java 21, perfil de desarrollo local |
| Base de datos | PostgreSQL en Docker con 5.000 incidencias totales (4.500 activas) |
| Frontend | Compilación de producción servida con `npm run build` y `npm run preview` |
| Navegador | Chrome estable, ventana de incógnito, caché deshabilitada |
| Viewport de escritorio | 1440 × 900 |
| Viewport móvil | 390 × 844 |
| Limitación de CPU | 4× en las trazas de rendimiento |
| Repeticiones | 3 cargas en frío por vista y viewport; se registra la mediana |
| Autenticación | Usuario sembrado con roles `ADMIN` u `OPERATOR` para acceder a ambas rutas |

**Nota:** la línea base existente de `docs/rendimiento/experimento-1-baseline.md` se ejecutó en Linux/CachyOS contra `/api/v1`. La medición de API de esta ejecución se repitió el 2026-11-26 contra `/api/v2` en el equipo local de trabajo (Windows), tal como recoge la sección 6.1.

## 3. Dataset

El dataset se genera con `database/init/diagramUrbanPulse.sql`, que crea 5.000 incidencias totales mediante `generate_series`. Antes de medir se verifica que:

* El número de incidencias activas (excluyendo `CLOSED` y `REJECTED`) coincide con el valor que se va a declarar en la medición. El script actual deja aproximadamente 4.500 activas de las 5.000 totales, porque reserva un 10 % a estados terminales.
* Si el objetivo es medir exactamente 5.000 activas, se amplía el conjunto antes de la medición y se registra el nuevo total; no se debe declarar «5.000 activas» midiendo 4.500.
* Las incidencias tienen coordenadas válidas dentro del área urbana de Málaga.
* Existe al menos una incidencia de cada estado y de cada severidad para poder validar los iconos y la agrupación.
* El usuario de prueba tiene acceso al mapa y al panel de operador.

Si el volumen de Docker no está disponible, la medición queda bloqueada hasta restaurar o resembrar el dataset. No se debe medir con un conjunto menor y presentarlo como línea base de 5.000.

## 4. Métricas que se registran

| Vista | Métrica | Instrumento |
| :--- | :--- | :--- |
| `/map` | Tiempo hasta interactivo (TTI) | Traza de rendimiento de Chrome DevTools |
| `/map` | Largest Contentful Paint (LCP) | Chrome DevTools / API PerformanceObserver |
| `/map` | Tareas largas (> 50 ms) y bloqueo del hilo principal | Traza de rendimiento |
| `/map` | Nodos del DOM tras la carga | DevTools → Elements / Memory |
| `/map` | Memoria JS en reposo | DevTools → Memory |
| `/map` | Fotogramas por segundo en desplazamiento y zoom de 5 s | Traza de rendimiento |
| `/map` | Tamaño y número de peticiones del listado de incidencias | DevTools → Network |
| `/map` | Peticiones periódicas de notificaciones con la pestaña oculta | DevTools → Network |
| `/map` | Tamaño del paquete inicial descargado | Salida de `npm run build` |
| `/operator-panel` | TTI | Traza de rendimiento |
| `/operator-panel` | Tiempo de renderizado de la tabla | Traza de rendimiento |
| `/operator-panel` | Nodos del DOM de la tabla | DevTools → Elements |
| `/operator-panel` | Memoria JS en reposo | DevTools → Memory |
| `/operator-panel` | Latencia percibida al aplicar un filtro | Traza de rendimiento (marca de usuario) |
| `/operator-panel` | Peticiones y tamaño descargado al cargar y filtrar | DevTools → Network |
| API | p50, p90, p95 y payload del listado y de la búsqueda | k6 o medición equivalente documentada |

## 5. Procedimiento

1. Levantar PostgreSQL con el dataset de 5.000 incidencias y arrancar el backend.
2. Verificar el conteo de incidencias activas y las coordenadas.
3. Compilar el frontend y servirlo en modo producción.
4. Iniciar sesión con el usuario de prueba.
5. Abrir `/map` y registrar una traza de 20 segundos que incluya la carga, un desplazamiento y un zoom.
6. Repetir la carga en frío tres veces y anotar la mediana.
7. Abrir `/operator-panel`, registrar la carga de la tabla y aplicar un filtro; repetir tres veces.
8. Ejecutar la vista móvil a 390 × 844 y comprobar que no hay desbordamiento horizontal.
9. Con la pestaña del mapa oculta durante 10 minutos, comprobar si se emiten peticiones de notificaciones.
10. Registrar todas las cifras en la sección 7 y adjuntar las trazas o capturas relevantes.

## 6. Estado actual: cifras «antes»

### 6.1. Backend (medición de esta ejecución)

Medición local del 2026-11-26 contra el backend en `http://localhost:8080` y una base PostgreSQL aislada (`urban_pulse_baseline`) sembrada con `database/init/diagramUrbanPulse.sql`: **5.000 incidencias totales, 4.500 activas y 0 sin coordenadas**. Autenticación con `admin@urbanpulse.es`; tres repeticiones por operación con la JVM en caliente.

> **Reproducibilidad:** la base de medición se creó dentro del contenedor `db_postgres` (`CREATE DATABASE urban_pulse_baseline`) y se sembró ejecutando el script de inicialización sobre ella. No se modificó ningún fichero versionado ni la base de desarrollo original. El backend se arrancó con `SPRING_DATASOURCE_URL` apuntando a esa base y se detuvo al terminar.

| Operación | Mediana | Repeticiones | Payload | Elementos |
| :--- | ---: | :--- | ---: | ---: |
| `GET /api/v2/incidents` (listado completo) | 9.851 ms | 11.540 / 9.851 / 9.611 ms | 4.771.646 bytes (~4,55 MiB) | 4.500 |
| `GET /api/v2/incidents/search?category=ALUMBRADO` | 1.368 ms | 1.521 / 1.368 / 1.276 ms | 659.660 bytes (~644 KiB) | 626 |
| `GET /api/v2/incidents/{id}` (detalle) | 33 ms | 72 / 33 / 27 ms | 757 bytes | 1 |
| `GET /api/v2/incidents/map` | — | 400 | — | Ruta inexistente: cae en `/{id}` con UUID inválido |

**Fuga de dato personal confirmada:** la respuesta del listado contiene `citizenEmail` 4.500 veces, una por incidencia activa.

**N+1 confirmado:** tras reiniciar los contadores de PostgreSQL (`pg_stat_reset()`) y ejecutar **una sola** petición al listado, `pg_stat_user_tables` registra **4.502 `seq_scan` sobre `assignments`** para 4.500 incidencias activas. El mapeo de cada incidencia consulta `TareasRepository` de forma individual. El objetivo de la Spec 013 es un número constante de consultas (1–2).

Estas cifras sustituyen a las de `/api/v1` para la comparación de esta entrega. Se mantienen las de `docs/rendimiento/experimento-1-baseline.md` como referencia histórica:

Tomadas de `docs/rendimiento/experimento-1-baseline.md` con 5.000 incidencias, 10 usuarios virtuales y 2 minutos. Son una referencia, no una medición de esta ejecución:

| Operación | p50 | p95 | Payload por petición |
| :--- | ---: | ---: | ---: |
| `GET /api/v1/incidents` (listado completo) | 5.315 ms | 5.717 ms | ~3,7 MB |
| `GET /api/v1/incidents/search` (búsqueda sin límite) | 781,57 ms | 899,08 ms | ~509 KB |
| `GET /api/v1/incidents/{id}` (detalle) | 8,49 ms | 23,74 ms | ~1 KB |

Estas cifras confirman el diagnóstico de la auditoría: el coste del listado completo es de un orden de magnitud superior al del detalle y está dominado por el tamaño del payload y la serialización de 5.000 registros.

### 6.2. Frontend — compilación y cobertura (medido)

Ejecutado el 2026-11-26 en `frontend/` con Node.js y Vite 8. Los artefactos `dist/` y `coverage/` están ignorados por Git.

| Métrica | Antes (medido) | Objetivo |
| :--- | ---: | ---: |
| JS de entrada principal | 1.063,46 kB (329,77 kB gzip) | ≤ 600 kB y sin `jspdf` en el chunk inicial |
| CSS de entrada | 125,15 kB (23,81 kB gzip) | Sin aumento > 5 % |
| `jspdf` en el chunk inicial | Sí (122 referencias en `index-*.js`) | No; cargar bajo demanda |
| Chunks dinámicos | `html2canvas` 199,48 kB, `index.es` 151,39 kB, `purify.es` 29,07 kB | Mantenerlos fuera de la ruta del mapa |
| Tests | 37 archivos / 303 tests en verde | 100 % en verde |
| `npm run lint` | 0 errores y 0 avisos | Sin errores ni avisos |
| Cobertura de sentencias | 81,68 % | Sin regresión > 1 p.p. |
| Cobertura de ramas | 71,91 % | Sin regresión > 1 p.p. |
| Cobertura de funciones | 76,70 % | Sin regresión > 1 p.p. |
| Cobertura de líneas | 82,86 % | Sin regresión > 1 p.p. |
| Cobertura de `IncidentsMap.jsx` | 0 % (sin test directo) | ≥ 70 % |

### 6.3. Frontend — métricas de navegador (pendientes)

| Vista | Métrica | Antes | Objetivo |
| :--- | :--- | ---: | ---: |
| `/map` | TTI (ms) | Pendiente | ≤ 3.000 ms |
| `/map` | LCP (ms) | Pendiente | ≤ 2.500 ms |
| `/map` | Nodos del DOM | Pendiente | ≤ 1.000 con el mapa alejado |
| `/map` | Memoria JS (MB) | Pendiente | ≤ 150 MB |
| `/map` | FPS en pan/zoom | Pendiente | 60 fps sin tareas > 100 ms |
| `/map` | Peticiones con pestaña oculta (10 min) | Pendiente | 0 |
| `/operator-panel` | TTI (ms) | Pendiente | ≤ 3.000 ms |
| `/operator-panel` | Nodos del DOM de la tabla | Pendiente | ≤ 500 por página |
| `/operator-panel` | Memoria JS (MB) | Pendiente | ≤ 100 MB |
| `/operator-panel` | Latencia de filtro (ms) | Pendiente | ≤ 500 ms |
| `/operator-panel` | Payload al cargar (KB) | Pendiente | ≤ 50 KB por página |

**Estado del bloqueo:** Docker Desktop, PostgreSQL y el backend ya están disponibles, y la base aislada `urban_pulse_baseline` contiene 5.000 incidencias (4.500 activas). Las métricas de navegador siguen pendientes porque requieren una traza manual de Chrome DevTools o una herramienta de automatización que no está instalada; instalar dependencias queda fuera de la Fase 0. El procedimiento exacto está en la sección 5 y no se rellenan cifras estimadas para no contaminar la comparación.

### 6.4. Accesibilidad y sistema visual — inspección estática (medido)

Inspección del código el 2026-11-26, sin herramientas externas. Es la línea base de la Spec 014.

| Métrica | Antes (medido) | Objetivo |
| :--- | ---: | ---: |
| Idioma del documento | `lang="en"` (`frontend/index.html:2`) | `lang="es"` |
| Título del documento | `frontend` (`frontend/index.html:8`) | Título descriptivo + `meta description` |
| `outline: none` | 18 apariciones en 14 ficheros CSS | 0 sin sustituto visible |
| `:focus-visible` global | No existe | Regla global de 2 px, contraste ≥ 3:1 |
| `prefers-reduced-motion` | 0 apariciones | Cobertura de animaciones y transiciones |
| `prefers-color-scheme` | 11 de 27 ficheros CSS | Todos los ficheros con superficies y texto |
| Media queries en `Navbar.css` | 0 | Menú colapsable < 768 px |
| `aria-current="page"` | 1 aparición (`AnalyticsPage`), 0 en `Navbar` | Enlace activo en todas las rutas |
| Modales con `div` + `role="dialog"` | 7 componentes | `<dialog>` nativo en todos |
| `App.css` | Existe y no se importa en ningún punto | Eliminado |
| Auditoría WCAG automática | No ejecutada (sin herramienta instalada) | Lighthouse ≥ 95 o axe sin incidencias críticas/graves |

## 7. Umbrales de aceptación «después»

Los umbrales se fijan a partir de la línea base medida y se confirmarán tras la implementación. La comparación debe cumplir como mínimo:

* El payload del listado del mapa baja de 4,55 MiB (4.771.646 bytes medidos) a menos de 1 MB sin comprimir para 4.500 incidencias activas.
* La respuesta ligera del mapa no contiene el correo del ciudadano ni las colecciones no necesarias.
* El número de nodos del DOM atribuibles a marcadores y agrupaciones no supera 1.000 con el mapa alejado.
* El desplazamiento y el zoom se mantienen a 60 fps y sin tareas largas superiores a 100 ms.
* La tabla del panel de operador carga 10 filas por página y no descarga el catálogo completo.
* Con la pestaña oculta durante 10 minutos no se emite ninguna petición periódica de notificaciones.
* El paquete inicial del mapa no incluye el generador de PDF.
* La comparación antes/después se registra en este documento y en el `plan.md` de cada spec.

## 8. Limitaciones

* La medición del frontend en `npm run preview` no reproduce exactamente una red móvil real ni un dispositivo de gama baja; el factor 4× de CPU es una aproximación documentada.
* Las cifras de backend de la sección 6.1 se midieron en Windows, en local y sin concurrencia; las de `experimento-1-baseline.md` corresponden a `/api/v1`, Linux/CachyOS y 10 usuarios virtuales. No son directamente comparables entre sí.
* La base aislada contiene 4.500 incidencias activas de 5.000 totales; las cifras se etiquetan con ese valor y no como «5.000 activas».
* La agrupación de marcadores (ADR-11) y la paginación (ADR-12) se medirán por separado y también de forma combinada, porque afectan a ejes distintos: DOM frente a payload.
* Este documento no incluye cambios de código de producto; es un protocolo de medición y un registro de resultados.

## 9. Medición «después» de la Spec 013 (2026-11-28)

**Resultado: medido y remediado el 2026-11-28 (ver §9.4 y §9.5).** El primer intento no se pudo realizar porque el entorno no tenía una instancia PostgreSQL funcional; §9.1 conserva esa evidencia histórica. Con la base aislada `urban_pulse_baseline` creada a partir del script oficial se completaron las siete repeticiones: NFR-1 **fallaba** (1.218.512 bytes), NFR-2 **se cumplía** y RF-18/NFR-5 quedaban **parciales**. Tras aplicar la codificación compacta del mapa y la carga por lote de ciudadanos (ADR-13) se repitió el protocolo: NFR-1 **cumple** (933.160 bytes), NFR-2 **cumple** y RF-18/NFR-5 **cumplen** con un número constante de sentencias SQL.

### 9.1. Intentos y evidencia

| Acción | Resultado |
| :--- | :--- |
| `docker compose ps` | Sin contenedores del proyecto. |
| `docker version --format "{{.Server.Version}}"` | Sin respuesta; comando terminado por timeout tras 120 s. |
| Conexión TCP a `127.0.0.1:5432` | Puerto abierto, pero no responde al protocolo PostgreSQL. |
| `mvn spring-boot:run` con `application.properties` | Fallo al iniciar: `Failed to initialize JPA EntityManagerFactory` → `org.postgresql.util.PSQLException: El intento de conexión falló`, causado por `java.io.EOFException` en `PGStream.receiveChar` durante la negociación SSL. |
| Verificación de 5.000 totales / 4.500 activas | No realizada: no hay cliente `psql` ni conexión JDBC válida. |

El backend quedó detenido tras el fallo; no se modificó ningún dato ni fichero de configuración versionado.

### 9.2. Estado de los umbrales de la Spec 013

| Criterio | Umbral | Estado tras la reparación |
| :--- | :--- | :--- |
| NFR-1 — payload de `/api/v2/incidents/map` | < 1 MB sin comprimir para 4.500 activas | **CUMPLE**: 933.160 bytes (207,4 bytes/incidencia) con codificación compacta (§9.5); antes de la reparación, 1.218.512 bytes (§9.4). |
| NFR-2 — p95 de `/api/v2/incidents/map` | < 1.000 ms en entorno local | **CUMPLE**: p95 205,8 ms, mediana 165,8 ms (§9.5); medición anterior 187,9 ms (§9.4). |
| NFR-3 — ausencia de PII y colecciones en `/map` | 0 apariciones de `citizenEmail`, `activeAssignments`, `urbanAssets`, etc. | Verificado por tests de contrato y serialización (`IncidentMapResponseV2Test`, `IncidentControllerV2Test`) y en la respuesta remediada. Sigue pendiente la ruta filtrada del mapa (`/search`), fuera de la reparación aprobada. |
| NFR-4 / NFR-6 — paginación aditiva y estable | Sin `page`/`size` conserva la lista; con parámetros devuelve `PageResponse` ordenado | Verificado por tests de controlador, servicio y adaptador frontend. |
| NFR-5 — consultas constantes en el listado | Número de sentencias independiente de N | **CUMPLE**: 4 sentencias SQL con 10 y 100 elementos y 3 con el listado completo; una sola consulta a `users` con `id IN (...)` y una a `assignments` (§9.5). Antes: 13/24/23 sentencias y 11/27/21 `idx_scan` en `users` (§9.4). |
| Panel de operador | 10 filas por página, sin descarga completa | Verificado por tests de `OperatorPanelPage` (25 tests) y por inspección del adaptador `getIncidentsPage`. |
| Métricas de navegador de la sección 6.3 | TTI, LCP, DOM, memoria, FPS | Siguen pendientes por las mismas razones que en la línea base: sin automatización de Chrome instalada. |

### 9.3. Protocolo de medición

Protocolo ejecutado el 2026-11-28 (resultados en §9.4 y §9.5):

1. `docker compose up -d` y verificar `docker compose ps` en estado `healthy`.
2. Confirmar 5.000 incidencias totales, 4.500 activas y 0 sin coordenadas sobre la base aislada `urban_pulse_baseline`.
3. Arrancar el backend con `SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/urban_pulse_baseline`.
4. Repetir siete veces `GET /api/v2/incidents/map`, `GET /api/v2/incidents?page=0&size=10` y `GET /api/v2/incidents/search?category=ALUMBRADO&page=0&size=10`; registrar mediana, p95 por percentil nearest-rank y payload.
5. Reiniciar `pg_stat_user_tables` y repetir una petición al listado completo para confirmar que `seq_scan` sobre `assignments` ya no crece por incidencia.
6. Sustituir «No medido» en la tabla 9.2 por las cifras obtenidas y añadir el veredicto de NFR-1 y NFR-2.

La comparación sigue siendo válida solo si se usa el mismo dataset, equipo y método que la sección 6.1.

### 9.4. Medición completada (2026-11-28)

**Dataset aislado.** Se creó `urban_pulse_baseline` (`CREATE DATABASE urban_pulse_baseline OWNER admin`) y se cargó `database/init/diagramUrbanPulse.sql` sin modificaciones. Comprobación previa a la medición:

| Consulta sobre `urban_pulse_baseline` | Resultado |
| :--- | ---: |
| `count(*) FROM incidents` | 5.000 |
| `status NOT IN ('CLOSED','REJECTED')` | 4.500 |
| `latitude IS NULL OR longitude IS NULL` | 0 |
| `lower(category) = 'alumbrado' AND status NOT IN ('CLOSED','REJECTED')` | 626 |

**Arranque.** Backend con `SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/urban_pulse_baseline`, `SERVER_PORT=8081` y JWT de `admin@urbanpulse.es`. Para la evidencia SQL se reinició con `SPRING_JPA_SHOW_SQL=true`. Las peticiones de latencia se hicieron con `curl` sin `Accept-Encoding`, de modo que el payload es sin comprimir.

**Siete repeticiones por endpoint** (p95 por percentil nearest-rank, índice 7 de 7):

| Endpoint | Payload (bytes) | Tiempos (ms) | Mediana (ms) | p95 (ms) |
| :--- | ---: | :--- | ---: | ---: |
| `GET /api/v2/incidents/map` | 1.218.512 | 187,9 / 125,0 / 125,5 / 149,9 / 145,5 / 66,2 / 92,1 | 125,5 | **187,9** |
| `GET /api/v2/incidents?page=0&size=10` | 11.025 | 31,5 / 47,4 / 37,9 / 60,2 / 38,1 / 35,4 / 44,5 | 38,1 | 60,2 |
| `GET /api/v2/incidents/search?category=ALUMBRADO&page=0&size=10` | 10.079 | 39,6 / 100,9 / 137,2 / 87,7 / 85,3 / 69,9 / 30,9 | 85,3 | 137,2 |

**Evidencia SQL.** Tras `SELECT pg_stat_reset()` antes de cada petición, contando las líneas `Hibernate:` del log y consultando `pg_stat_user_tables`:

| Petición | Sentencias SQL | `SELECT ... from assignments` | `assignments` (seq_scan/idx_scan) | `users` (idx_scan) |
| :--- | ---: | ---: | ---: | ---: |
| `/map` | 1 | 0 | 0 / 0 | 0 |
| `/incidents?page=0&size=10` | 13 | 1 | 1 / 0 | 11 |
| `/incidents?page=0&size=100` | 24 | 1 | 1 / 0 | 27 |
| `/incidents` (4.500 activas) | 23 | 1 | 1 / 0 | 21 |

El N+1 original sobre `assignments` está **eliminado**: una sola consulta por lote con 10, 100 y 4.500 incidencias, frente a los 4.502 `seq_scan` de la línea base (§6.1). Queda, sin embargo, una carga lazy de `Incidencia.citizen` (`select ... from users where id=?`) que se dispara por ciudadano distinto: 10 consultas con 10 incidencias y 21 con 100 o con el listado completo (el dataset solo tiene 21 ciudadanos, por lo que satura). El número total de sentencias no es constante entre tamaños de página (13 frente a 24), por lo que RF-18/NFR-5 siguen siendo **parciales** y no pueden marcarse como verificados.

**Veredicto de los umbrales:**

- **NFR-1 — FALLA.** 1.218.512 bytes (> 1 MB, tanto si se entiende como 1.000.000 como 1.048.576 bytes), unos 271 bytes por incidencia frente a los ~200 estimados en la spec. Supone una reducción del 74,5 % respecto a los 4.771.646 bytes del listado completo, pero no alcanza el umbral.
- **NFR-2 — CUMPLE.** p95 de 187,9 ms y mediana de 125,5 ms, muy por debajo de 1.000 ms; la mediana baja un 98,7 % respecto a los 9.851 ms del listado completo de la línea base.
- **RF-18/NFR-5 — PARCIAL.** Consulta de asignaciones constante verificada con `pg_stat_user_tables`; persiste la carga lazy de ciudadanos, acotada por el número de usuarios pero no independiente de N en el caso general.

El backend de medición se detuvo al finalizar; la base aislada `urban_pulse_baseline` se conserva para repetir la medición.

### 9.5. Remedición tras las reparaciones aprobadas (2026-11-28)

Tras el veredicto fallido se aplicaron las dos reparaciones autorizadas, documentadas en `docs/ADR/ADR-13-representacion-compacta-del-mapa-y-carga-por-lote-de-ciudadanos.md`: representación compacta del DTO de mapa y precarga de ciudadanos en una sola consulta por lote. Se repitió el mismo protocolo, dataset, equipo y método que §9.4.

**Arranque.** Backend con `SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/urban_pulse_baseline`, `SERVER_PORT=8081` y JWT de `admin@urbanpulse.es`. Para la evidencia SQL se arrancó con `SPRING_JPA_SHOW_SQL=true`. Latencia y payload medidos con `curl` sin `Accept-Encoding`, sin comprimir.

**Siete repeticiones por endpoint** (p95 nearest-rank, índice 7 de 7):

| Endpoint | Payload (bytes) | Tiempos (ms) | Mediana (ms) | p95 (ms) |
| :--- | ---: | :--- | ---: | ---: |
| `GET /api/v2/incidents/map` | **933.160** | 205,8 / 205,8 / 149,6 / 165,8 / 150,9 / 159,8 / 183,9 | 165,8 | **205,8** |
| `GET /api/v2/incidents?page=0&size=10` | 11.025 | 78,3 / 95,3 / 68,8 / 53,9 / 52,3 / 45,9 / 69,7 | 68,8 | 95,3 |
| `GET /api/v2/incidents/search?category=ALUMBRADO&page=0&size=10` | 10.079 | 69,6 / 76,9 / 54,8 / 75,7 / 135,0 / 50,4 / 41,5 | 69,6 | 135,0 |

El payload del mapa se reduce un 23,4 % respecto a la medición anterior (de 1.218.512 a 933.160 bytes; 207,4 bytes por marcador para 4.500 activas) y cumple NFR-1 tanto con 1.000.000 como con 1.048.576 bytes de umbral. La respuesta conserva los siete campos de RF-1 (`id`, `latitude`, `longitude`, `status`, `priority`, `category`, `createdAt`, `title`) y no contiene `citizenEmail`, `description` ni colecciones. Los valores compactos se restauran en el cliente mediante `frontend/src/utils/mapIncidentCodec.js`: el primer marcador (`JeYOMF6LTiui0OAHKdgbaQ`) vuelve al UUID canónico `25e60e30-5e8b-4e2b-a2d0-e00729d81b69`, `R` → `REPORTED`, `M` → `MEDIUM`, `AL` → `Alumbrado` y `2026-11-28` → `2026-11-28T00:00:00.000Z`.

**Evidencia SQL.** Con `SELECT pg_stat_reset()` antes de cada petición:

| Petición | Sentencias SQL | `SELECT ... from assignments` | `assignments` (seq_scan/idx_scan) | `users` (idx_scan) |
| :--- | ---: | ---: | ---: | ---: |
| `/map` | 1 | 0 | 0 / 0 | 0 |
| `/incidents?page=0&size=10` | **4** | 1 | 1 / 0 | 2 |
| `/incidents?page=0&size=100` | **4** | 1 | 1 / 0 | 6 |
| `/incidents` (4.500 activas) | **3** | 1 | 1 / 0 | 3 |

Las sentencias por listado son: consulta de la página, `count(*)`, `select ... from assignments ... where incident_id in (?,...)` y `select ... from users u1_0 where u1_0.id in (?,...)`. El listado completo no ejecuta `count`, por eso tiene una sentencia menos. El número de sentencias ya **no crece con N**, frente a las 13/24/23 de §9.4; el `seq_scan` restante sobre `assignments` procede del subquery `NOT EXISTS` del filtro de estado, no de un N+1. RF-18 y NFR-5 quedan verificados con evidencia real.

**Veredicto de los umbrales tras la reparación:**

- **NFR-1 — CUMPLE.** 933.160 bytes < 1 MB; 207,4 bytes/incidencia, en línea con los ~200 estimados en la spec.
- **NFR-2 — CUMPLE.** p95 205,8 ms y mediana 165,8 ms, muy por debajo de 1.000 ms.
- **RF-18 / NFR-5 — CUMPLEN.** 4 sentencias con 10 y 100 incidencias, 3 con 4.500; una sola consulta a `users` por lote frente a las 10–21 consultas lazy anteriores.
- **RF-2 / NFR-3 — siguen pendientes en la ruta filtrada.** `MapPage.jsx` todavía usa `/incidents/search`, que devuelve `citizenEmail`; no forma parte de las reparaciones aprobadas.

**Pruebas.** Tras los cambios: `mvn clean test` **780 tests, 0 fallos, 0 errores, 0 omitidos**; `npm run lint` sin incidencias; `npm run test:coverage` **38 archivos / 335 tests en verde** (cobertura global 83,00 % de sentencias). Los avisos `AggregateError` de jsdom son preexistentes y no producen fallos de aserto.

El backend de medición se detuvo al finalizar; la base aislada `urban_pulse_baseline` se conserva.

## 10. Medición «después» de la Spec 012 (2026-12-16)

**Resultado: VEREDICTO FAVORABLE — todos los umbrales de la Spec 012 cumplidos.**

### 10.1. Backend — `GET /api/v2/incidents/map/clusters` sobre PostgreSQL 16 real (4.500 activas / 5.000 totales)

Medición local el 2026-12-16 contra `http://localhost:8080/api/v2/incidents/map/clusters?minLat=36.60&maxLat=36.85&minLng=-4.60&maxLng=-4.25&zoom=13` con `admin@urbanpulse.es`, 7 repeticiones (p95 nearest-rank, índice 7 de 7), sin compresión HTTP:

| Métrica | Antes (tras 015) | Después (Spec 012) | Objetivo | Veredicto |
| :--- | ---: | ---: | ---: | :--- |
| Peticiones HTTP para Málaga completa | 45 secuenciales (`/map?page=0..44`) | **1 petición** (`/map/clusters`) | 1 petición | **CUMPLE** |
| Payload sin comprimir | ~933.160 bytes (45 páginas) | **3.253 bytes (~3,18 KiB)** | < 50 KB | **CUMPLE** |
| Mediana / p95 (7 repeticiones) | Varios segundos | **39,1 ms** / **143,0 ms** *(30,3–57,5 ms en caliente)* | p95 < 300 ms | **CUMPLE** |
| Agrupaciones devueltas | 4.500 marcadores | **22 clusters** + 0 aislados | ≤ 144 celdas | **CUMPLE** |
| Suma de contadores (`NFR-6`) | 4.500 | **4.500 exacto** | 4.500 | **CUMPLE** |
| Presencia de `citizenEmail` / `description` (`NFR-7`) | 0 | **0 / 0** | 0 | **CUMPLE** |

### 10.2. Frontend — Compilación, cobertura y verificación en navegador (`http://localhost:5173/map`)

| Métrica | Antes (baseline §6.2) | Después (Spec 012) | Objetivo | Veredicto |
| :--- | ---: | ---: | ---: | :--- |
| JS de entrada principal (`index-*.js`) | 1.063,46 kB (329,77 kB gzip) | **313,74 kB (102,10 kB gzip)** | ≤ 600 kB | **CUMPLE** |
| `jspdf` en chunk inicial / `/map` (`NFR-5`) | Sí (122 referencias) | **No (`0` referencias; aislado en `AnalyticsPage` 465 kB)** | No | **CUMPLE** |
| Marcadores/clusters DOM en `/map` (4.500 activas, preset «Todas») | ~4.500 marcadores + popups | **48 `.leaflet-marker-icon` (47 clusters + 1 individual)** | ≤ 1.000 nodos DOM | **CUMPLE** |
| Tests Frontend (`npm run test:coverage`) | 37 archivos / 303 tests | **42 archivos / 387 tests en verde** | 100 % en verde | **CUMPLE** |
| Cobertura global de sentencias Frontend | 81,68 % (83,31 % tras 013) | **86,67 %** (ramas 76,86 %, funciones 82,14 %, líneas 87,70 %) | Sin regresión > 1 p.p. | **CUMPLE** |
| Cobertura de `IncidentsMap.jsx` | 0 % | **96,10 %** sentencias (84,81 % ramas, 97,33 % líneas) | ≥ 70 % | **CUMPLE** |
| Tests Backend (`mvn clean test` + Postgres real) | 782 | **823 + 2 integración PostgreSQL (0 fallos, 0 errores, 0 omitidos)** | 100 % en verde | **CUMPLE** |
| Cobertura Backend (JaCoCo, 100 clases) | 81,70 % instr. / 65,18 % ramas | **81,04 % instr. / 82,92 % líneas / 63,92 % ramas** | — | **Registrado** |

