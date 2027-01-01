# QA Note — Feature 022: Caché de KPIs del dashboard operativo

## 1. Resumen de la validación y veredicto

- **Fecha de última validación:** 2027-01-01 (actualizada tras revisión PR #137 — Tarea 07)
- **Rama:** `feature/022-cache-kpis-dashboard-operativo`
- **ADR asociado:** [ADR-023: Caché local en memoria con Spring Cache y Caffeine para KPIs del Dashboard Operativo](../ADR/ADR-023-cache-kpis-dashboard-operativo-caffeine.md)
- **Especificación:** [spec.md](../../features/022-cache-kpis-dashboard-operativo/spec.md)
- **Veredicto:** **✅ VALIDACIÓN EXITOSA**

Se han verificado los **23 requisitos funcionales (`RF-1` a `RF-23`)**, los **5 requisitos no funcionales**, todos los casos límite y los criterios de aceptación definidos en `spec.md`.

- **Suite Backend (`mvn -f Backend/pom.xml clean test`):** `BUILD SUCCESS` — **941 tests ejecutados, 0 fallos, 0 errores, 3 omitidos**.
- **Tests omitidos (`@EnabledIfPostgresAvailable`):** 3 pruebas de integración contra PostgreSQL real (`OperationalDashboardPostgresIntegrationTest` y el resto de integración PostgreSQL) omitidas de forma limpia porque el contenedor PostgreSQL no estaba encendido durante la ejecución unitaria. Conforme a `AGENTS.md` y `sdd-validate`, no penalizan el veredicto.
- **Comparativa de carga con k6:** No ejecutada en esta feature por estar explícitamente diferida en *Fuera de alcance* a la tarea de pruebas k6 de arquitectura final (Issue `#132` / tarjeta Trello `#50`).
- **Frontend:** Sin cambios en interfaz ni en el contrato de respuesta (`RF-6`).

---

## 2. Tabla de trazabilidad de Requisitos Funcionales (EARS) y cobertura de tests

**Cobertura funcional:** **23 / 23 RF cubiertos (100%)**

| RF | Requisito (resumen) | Pruebas automatizadas que lo cubren | Estado |
| :--- | :--- | :--- | :---: |
| **RF-1** | Hit de caché sin texto libre devuelve resultado sin recalcular | `OperationalDashboardKpisCacheTest#getOrComputeCachesResultOnMissAndReturnsHitOnSecondCall`, `OperationalDashboardServiceTest#shouldReuseCachedKpisOnEquivalentCalls`, `OperationalDashboardCacheSpringIntegrationTest` | ✅ |
| **RF-2** | Miss calcula sobre el origen de datos y almacena en caché | `OperationalDashboardKpisCacheTest#getOrComputeCachesResultOnMissAndReturnsHitOnSecondCall`, `OperationalDashboardKpisCacheTest#caffeineCacheManagerHandlesHitsMissesAndExpiresAfter60SecondsWithFakeTicker` | ✅ |
| **RF-3** | Normalización de categoría, distrito (espacios, mayúsculas, tildes, `"distrito "`) y fechas (`Instant`) | `OperationalDashboardKpisCacheKeyTest#canonicalDistrictKeyNormalizesSpacesCaseDiacriticsAndPrefix`, `#categoryNormalizationTrimsLowercasesAndMapsBlankToNull`, `#equivalentFiltersProduceEqualGlobalKeysAcrossTimezones`, `OperationalDashboardServiceTest#shouldReuseCachedKpisOnEquivalentCalls` | ✅ |
| **RF-4** | Búsqueda con texto libre no vacío omite caché; solo espacios usa caché | `OperationalDashboardServiceTest` (casos de texto libre no vacío vs `"   "`) | ✅ |
| **RF-5** | Límite máximo entero positivo configurable (500 por defecto) con expulsión | `OperationalDashboardCachePropertiesTest`, `OperationalDashboardKpisCacheTest#caffeineCacheEvictsEntriesWhenExceedingMaxSize` | ✅ |
| **RF-6** | Contrato y formato de respuesta idénticos con o sin caché | `OperationalDashboardServiceTest`, `OperationalDashboardCacheSpringIntegrationTest` | ✅ |
| **RF-7** | Ámbito `GLOBAL` compartido entre `OPERATOR` y `ADMIN` | `OperationalDashboardKpisCacheKeyTest#equivalentFiltersProduceEqualGlobalKeysAcrossTimezones`, `OperationalDashboardServiceTest` | ✅ |
| **RF-8** | Aislamiento estricto por identificador propio para `TECHNICIAN` | `OperationalDashboardKpisCacheKeyTest#technicianScopeIsolatesByIdAndIgnoresDepartmentFilters`, `OperationalDashboardServiceTest` | ✅ |
| **RF-9** | `TECHNICIAN` ignora filtros de departamento y sin departamento en la clave | `OperationalDashboardKpisCacheKeyTest#technicianScopeIsolatesByIdAndIgnoresDepartmentFilters`, `OperationalDashboardServiceTest` | ✅ |
| **RF-10** | Consultas rechazadas (400 rango invertido / 403 acceso) no tocan la caché | `OperationalDashboardServiceTest` (casos de fecha invertida y usuario vacío/inexistente) | ✅ |
| **RF-11** | Expiración automática tras 60 s configurables | `OperationalDashboardCacheConfigTest#tickerInyectadoControlaExpiracionDeterministaDe60Segundos`, `OperationalDashboardKpisCacheTest#caffeineCacheManagerHandlesHitsMissesAndExpiresAfter60SecondsWithFakeTicker` | ✅ |
| **RF-12** | Invalidación al crear una incidencia urbana | `OperationalDashboardCacheInvalidationTest#incidentServiceInvalidatesCacheOnCreateAndStatusUpdate`, `OperationalDashboardCacheSpringIntegrationTest` | ✅ |
| **RF-13** | Invalidación en cambios de estado y flujo de triaje (incluyendo inicio y duplicada) | `OperationalDashboardCacheInvalidationTest#incidentServiceInvalidatesCacheOnCreateAndStatusUpdate`, `#incidentTriageServiceInvalidatesCacheOnAllMutationMethods` | ✅ |
| **RF-14** | Invalidación al modificar prioridad | `OperationalDashboardCacheInvalidationTest#incidentTriageServiceInvalidatesCacheOnAllMutationMethods` | ✅ |
| **RF-15** | Invalidación al crear o desactivar asignaciones | `OperationalDashboardCacheInvalidationTest#assignmentServiceInvalidatesCacheOnAllMutationMethods` | ✅ |
| **RF-16** | Invalidación al desvincular reporte ciudadano (sin invalidar al confirmar) | `OperationalDashboardCacheInvalidationTest#citizenReportServiceInvalidatesOnlyOnUnlinkReport` | ✅ |
| **RF-17** | Transacción revertida (rollback) no deja datos inconsistentes en caché | `OperationalDashboardKpisCacheTest#evictAfterCommitDefersClearUntilAfterCommitWhenSynchronizationIsActive`, `OperationalDashboardCacheSpringIntegrationTest` | ✅ |
| **RF-18** | Fallback transparente ante fallo interno de lectura, escritura o limpieza de caché | `OperationalDashboardCacheConfigTest#errorHandlerNoPropagaExcepcionesEnGetPutEvictClear`, `OperationalDashboardKpisCacheTest` (excepciones en `get`/`put`/`clear` y caché nula) | ✅ |
| **RF-19** | Desactivación por configuración (`NoOpCacheManager`) mantiene operativa normal | `OperationalDashboardCacheConfigTest#cacheManagerDisabledDevuelveNoOpCacheManager`, `OperationalDashboardKpisCacheTest#disabledCacheUsesNoOpCacheManagerAndRecomputesEveryTime` | ✅ |
| **RF-20** | Valores de configuración `<= 0` aplican fallback seguro (60 s / 500) con aviso | `OperationalDashboardCachePropertiesTest`, `OperationalDashboardKpisCacheTest#propertiesFallbackToSafeDefaultsWhenValuesAreNonPositive` | ✅ |
| **RF-21** | Métricas Micrometer/Actuator expuestas sin doble registro (`cache.gets`, `cache.evictions`, `cache.size`) | `OperationalDashboardCacheSpringIntegrationTest` | ✅ |
| **RF-22** | Misses concurrentes sobre la misma clave ejecutan un único cálculo (*thundering herd*) | `OperationalDashboardKpisCacheTest#getOrComputeExecutesLoaderOnlyOnceOnConcurrentMisses` | ✅ |
| **RF-23** | Fallo del `loader` propaga excepción original sin almacenar ni bloquear intentos posteriores | `OperationalDashboardKpisCacheTest#getOrComputePropagatesLoaderExceptionWithoutBlockingSubsequentCalls` | ✅ |

---

## 3. Métricas de cobertura técnica de código

### Backend (JaCoCo — `Backend/target/site/jacoco/index.html`)

| Ámbito / Clase | Instrucciones | Líneas | Ramas |
| :--- | :---: | :---: | :---: |
| **Global Backend** | **82,4%** (20.789 / 25.217) | **84,2%** (4.459 / 5.297) | **64,2%** (1.885 / 2.934) |
| `OperationalDashboardCacheProperties` | **100,0%** (40 / 40) | **100,0%** (13 / 13) | **100,0%** (4 / 4) |
| `OperationalDashboardCacheConfig` | **100,0%** (51 / 51) | **100,0%** (18 / 18) | **100,0%** (2 / 2) |
| `OperationalDashboardCacheConfig$CacheErrorHandler` | **95,4%** (83 / 87) | **100,0%** (17 / 17) | **50,0%** (4 / 8) |
| `OperationalDashboardKpisCache` | **91,9%** (125 / 136) | **89,5%** (34 / 38) | **71,4%** (10 / 14) |
| `OperationalDashboardKpisCache$TransactionSynchronization` | **100,0%** (10 / 10) | **100,0%** (3 / 3) | N/A |
| `OperationalDashboardKpisCacheKey` | **98,0%** (100 / 102) | **100,0%** (14 / 14) | **95,0%** (19 / 20) |
| `IncidentSpecifications` | **99,4%** (511 / 514) | **98,9%** (91 / 92) | **88,6%** (39 / 44) |
| `OperationalDashboardService` | **95,6%** (1.226 / 1.282) | **93,9%** (230 / 245) | **70,7%** (164 / 232) |
| `IncidentService` | **80,2%** (1.939 / 2.417) | **81,9%** (403 / 492) | **69,1%** (228 / 330) |
| `IncidentTriageService` | **75,9%** (866 / 1.141) | **81,1%** (180 / 222) | **81,3%** (78 / 96) |
| `AssignmentService` | **65,9%** (596 / 905) | **73,8%** (124 / 168) | **56,9%** (74 / 130) |
| `CitizenReportService` | **80,8%** (662 / 819) | **86,4%** (146 / 169) | **59,5%** (44 / 74) |

### Frontend (Vitest Coverage)

- **No aplica:** Esta feature no modifica archivos en `frontend/`.

---

## 4. Guía de pruebas manuales (sin tocar código)

No hace falta modificar ninguna línea de código para comprobar que la caché funciona. Basta con observar dos cosas ya disponibles en la aplicación:
1. El campo **`generatedAt`** dentro de la respuesta JSON de `GET /api/v2/dashboard/operational/kpis` (en la pestaña **Red / Network** del navegador): si dos peticiones devuelven el **mismo `generatedAt` al milisegundo**, la segunda vino de caché.
2. Las métricas en vivo en **`http://localhost:8080/actuator/prometheus`** buscando **`operationalDashboardKpis`**.

### Preparación (3 pasos)
1. Arranca la base de datos: `docker compose up -d`
2. Arranca el Backend: `cd Backend && mvn spring-boot:run`
3. Arranca el Frontend: `cd frontend && npm run dev`

### Usuarios de prueba
- **Operador (`OPERATOR`):** `operator@urbanpulse.es` / `Operator1234`
- **Administrador (`ADMIN`):** `admin@urbanpulse.es` / `Admin1234`
- **Técnico con tareas (`TECHNICIAN`):** `tech.obras1@urbanpulse.es` / `Operator1234`

### Escenarios paso a paso

1. **Ver un MISS seguido de un HIT (`RF-1`, `RF-2`, `RF-6`, `RF-21`):**
   - Inicia sesión en `http://localhost:5173` como **`operator@urbanpulse.es`**.
   - Pulsa `F12` en el navegador y abre la pestaña **Red (Network)** filtrando por `kpis`.
   - Entra en **Dashboard Operativo** (`/operational-dashboard`): verás una petición a `kpis`. Haz clic sobre ella → pestaña **Respuesta** y apunta el valor de `"generatedAt"`.
   - Antes de que pasen 60 segundos, pulsa el botón **«Actualizar»** del dashboard y mira la nueva petición `kpis`: **`"generatedAt"` debe ser idéntico** (acierto de caché).
   - Abre `http://localhost:8080/actuator/prometheus` en otra pestaña y pulsa `Ctrl+F` buscando `operationalDashboardKpis`. Verás:
     - `cache_gets_total{cache="operationalDashboardKpis",...,result="miss"} 1.0`
     - `cache_gets_total{cache="operationalDashboardKpis",...,result="hit"} 1.0`
     - `cache_size{cache="operationalDashboardKpis",...} 1.0`

2. **Comprobar que el texto libre NO usa caché (`RF-4`):**
   - En el Dashboard Operativo, escribe una palabra en el buscador de texto (por ejemplo, `farola`) y espera que cargue.
   - Pulsa **«Actualizar»** dos veces: verás que **`"generatedAt"` cambia en cada petición** y los contadores de `operationalDashboardKpis` en `/actuator/prometheus` **no suben**.
   - Limpia los filtros.

3. **Comprobar compartición `OPERATOR` ↔ `ADMIN` y aislamiento de `TECHNICIAN` (`RF-7`, `RF-8`, `RF-9`):**
   - Con el operador recién consultado (dentro de los 60 s), abre una ventana de incógnito e inicia sesión como **`admin@urbanpulse.es`** → entra en **Dashboard Operativo**: verás el **mismo `"generatedAt"`** que obtuvo el operador y `result="hit"` sube en `+1`.
   - En otra ventana de incógnito inicia sesión como **`tech.obras1@urbanpulse.es`** → entra en **Dashboard Operativo**: verás sus propios contadores acotados (menores que los globales), un **`"generatedAt"` distinto**, `result="miss"` sube en `+1` y `cache_size` pasa a `2.0`.

4. **Comprobar invalidación inmediata al modificar una incidencia (`RF-12`..`RF-16`):**
   - Desde la sesión del operador, ve al **Panel de Operador** y valida o cambia el estado de una incidencia (o crea una incidencia nueva desde el Mapa).
   - Vuelve inmediatamente al **Dashboard Operativo** (sin esperar 60 s): verás que los contadores reflejan el cambio al instante y que **`"generatedAt"` es nuevo** (se invalidó la caché tras el commit).

5. **Comprobar expiración automática a los 60 segundos (`RF-11`):**
   - Sin modificar ninguna incidencia, espera **61 segundos** y pulsa **«Actualizar»** en el Dashboard Operativo.
   - Verás un **`"generatedAt"` nuevo** y `result="miss"` aumenta en `+1` en `/actuator/prometheus`.

6. **Comprobar desactivación por variable de entorno sin tocar código (`RF-19`):**
   - Detén el Backend (`Ctrl+C`) y vuelve a arrancarlo en PowerShell con:
     ```powershell
     $env:OPERATIONAL_DASHBOARD_CACHE_ENABLED="false"; mvn spring-boot:run
     ```
   - Pulsa **«Actualizar»** dos veces seguidas en el Dashboard Operativo: cada petición devolverá un **`"generatedAt"` diferente** y el dashboard seguirá funcionando con normalidad.
   - Para volver a activarla, borra la variable (`Remove-Item Env:OPERATIONAL_DASHBOARD_CACHE_ENABLED`) o pon `"true"`.

7. **Comprobar valores de configuración inválidos (`RF-20`):**
   - Arranca el Backend con:
     ```powershell
     $env:OPERATIONAL_DASHBOARD_CACHE_TTL_SECONDS="0"; $env:OPERATIONAL_DASHBOARD_CACHE_MAX_SIZE="-5"; mvn spring-boot:run
     ```
   - Verifica en la consola del Backend dos mensajes `WARN` indicando que se aplican los valores seguros por defecto (`60` segundos y `500` entradas) y que el servicio arranca sin errores.
