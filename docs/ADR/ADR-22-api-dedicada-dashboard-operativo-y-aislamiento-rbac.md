# ADR-22: API v2 dedicada para el Dashboard Operativo con aislamiento RBAC de tecnicos y sin cache externa inicial

* Estado: aceptado
* Fecha: 2026-12-18
* Decisiones relacionadas: [ADR-13](ADR-13-agrupacion-de-marcadores-en-el-mapa.md) (cuadrícula de clusters), [ADR-23](ADR-23-cache-kpis-dashboard-operativo-caffeine.md) (caché local de KPIs añadida después)

## Contexto
La Feature 016 (Issue #100, `DD-013` `RF-1`/`O1`) requiere un Dashboard Operativo unificado para los roles `OPERATOR`, `TECHNICIAN` y `ADMIN` que integre seis indicadores generales operativos (KPIs), un mapa interactivo con agrupacion visual por area visible, un listado paginado de solo consulta y consulta de detalle en modo solo lectura sincronizados con filtros multicriterio.

Al analizar la arquitectura actual de UrbanPulse se identifican cuatro restricciones clave que chocan con la reutilizacion directa de los endpoints existentes:
1. El modulo de analitica (`/api/v2/analytics/**`) esta restringido a `ANALYST`, `ADMIN` y `OPERATOR`, devuelve agregaciones pesadas y un listado completo sin paginar (`filteredIncidents`), y no admite filtrado multicriterio operativo ni aislamiento por tecnico. Abrir este modulo al rol `TECHNICIAN` violaria el requisito `RF-4` (mantener denegada la vista completa de Analitica para tecnicos).
2. Los endpoints existentes de incidencias (`/api/v2/incidents/map/clusters`, `/api/v2/incidents/search` y `/api/v2/incidents/{id}`) sirven tambien al mapa ciudadano y al panel de triaje; `/map/clusters` excluye siempre `CLOSED` y `REJECTED` (impidiendo `RF-23` cuando un operador filtra explicitamente esos estados) y ninguno aplica el acotamiento obligatorio por asignacion tecnica activa (`RF-5`, `RF-6`).
3. Calcular los seis KPIs en el cliente a partir de una pagina del listado o del Bounding Box visible del mapa produciria metricas incorrectas (`RF-16`, `RF-17`) o obligaria a descargar todo el catalogo sin paginar.
4. `DD-013` (`RC-1`) establece que no se debe introducir Redis de inicio sin evidencia previa de cuello de botella medida con `k6`.

## Opciones consideradas
* **Opcion 1 (Elegida): Exponer una API v2 dedicada bajo `/api/v2/dashboard/operational/**`** (`kpis`, `map/clusters`, `incidents` e `incidents/{id}`) con controlador, servicio y mapper dedicados, proteccion RBAC en doble capa (`OPERATOR`, `TECHNICIAN`, `ADMIN`), aislamiento obligatorio en servidor para `TECHNICIAN` mediante `Specification` JPA (`Tareas.isActive = true`) y comprobacion de asignacion activa en el detalle operativo, reutilizacion de la cuadricula SQL de clusters (`ADR-13`) y de las reglas de SLA de `AnalyticsService`, sin capa Redis inicial.
* **Opcion 2: Relajar RBAC en `/api/v2/analytics/summary` para incluir `TECHNICIAN` y modificar `/api/v2/incidents/search`, `/api/v2/incidents/map/clusters` y `/api/v2/incidents/{id}`** para adaptar sus filtros y permisos al dashboard.
* **Opcion 3: Calcular los KPIs en el frontend** a partir de las respuestas paginadas del listado o descargando todas las incidencias filtradas.
* **Opcion 4: Introducir Redis desde el inicio** para cachear los KPIs del dashboard operativo.

## Decisión tomada
Optamos por la **Opcion 1: API v2 dedicada bajo `/api/v2/dashboard/operational/**` (`kpis`, `map/clusters`, `incidents` e `incidents/{id}`) con aislamiento RBAC de tecnicos en servidor y sin Redis inicial**, porque satisface todos los requisitos funcionales y de seguridad de la Feature 016 manteniendo intactos los contratos existentes del mapa ciudadano, el panel de triaje y el modulo de analitica.

### Razón / Por qué se tomó la decisión
* **Defensa en profundidad y principio de minimo privilegio (`RF-1` a `RF-6`):** `/api/v2/analytics/**` permanece cerrado a `TECHNICIAN`, mientras `/api/v2/dashboard/operational/**` queda protegido en `SecurityConfig` y `@PreAuthorize("hasAnyRole('OPERATOR', 'TECHNICIAN', 'ADMIN')")`, rechazando con HTTP 403 a `CITIZEN`, `ANALYST` y a cualquier otro rol fuera de la lista blanca (y con HTTP 401 a peticiones no autenticadas). El aislamiento de `TECHNICIAN` a sus incidencias con tarea activa se fuerza en servidor con una subconsulta `EXISTS` en `IncidentSpecifications` (para KPIs, mapa y listado) y con `TareasRepository.existsByIncidentIdAndTechnicianIdAndIsActiveTrue` (HTTP 403 si es ajena) en `GET /api/v2/dashboard/operational/incidents/{id}`.
* **Cero regresiones en contratos existentes:** `/api/v2/incidents/map/clusters`, `/api/v2/incidents/search` y `/api/v2/incidents/{id}` preservan su semantica actual para ciudadanos y el panel de operador, mientras el dashboard operativo soporta explicitamente estados `CLOSED`/`REJECTED` cuando se seleccionan en el filtro (`RF-19`, `RF-23`) y mantiene la exclusion por defecto cuando no hay filtro de estado.
* **Reutilizacion sin duplicacion de motor:** El nuevo servicio reutiliza `IncidentSpecifications`, `IncidenciaRepositoryCustomImpl.findMapClusters`, `IncidentMapClusterMapperV2`, `IncidentMapperV2` (con precarga por lote sin N+1) y las constantes/reglas de evaluacion SLA de `AnalyticsService` (`72 h / 168 h / 360 h / 720 h`, `null -> MEDIUM`, riesgo estricto `< 20%` restante).
* **Proporcionalidad arquitectonica (`DD-013`):** Se evita introducir Redis de forma prematura; las lecturas del listado y del mapa nacen paginadas/acotadas y el calculo de KPIs opera sobre consultas filtradas en PostgreSQL, quedando listo para medirse posteriormente con `k6`.

## Consecuencias
* **Buen, positivo o alivio:** Aislamiento total de permisos entre Analitica y Dashboard Operativo (incluido el detalle de incidencias para tecnicos); cero riesgo de romper flujos ya validados (`008`, `009`, `010`, `012`, `013`, `015`); contrato ligero y cohesivo orientado a los seis KPIs exactos; compatibilidad completa con PostgreSQL 16 y H2 en tests.
* **Malo, negativo o riesgo:** Se anaden cuatro endpoints nuevos que mantener bajo `/api/v2/dashboard/operational/**`; si el volumen de incidencias creciera a decenas de miles de filas activas simultaneas, el calculo en vivo de KPIs (especialmente la lectura de transiciones de estado para `recentlyResolved` y SLA) podria requerir optimizacion SQL o cache en una iteracion posterior.
* **Neutral / Compromiso:** El frontend incorpora un cliente de servicio dedicado (`operationalDashboardService.js`) que convive con `incidentService.js`, `triageService.js` y `analyticsService.js`, reutilizando los componentes visuales existentes (`IncidentsMap`, `IncidentFilterBar`, `IncidentDetailModal` en modo solo lectura).
