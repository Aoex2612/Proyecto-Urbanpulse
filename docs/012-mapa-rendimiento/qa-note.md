# QA Note — Feature 012: Rendimiento del mapa de incidencias

- **Fecha de validación:** 2026-12-16
- **Rama:** `feature/012-mapa-rendimiento`
- **Issue / Tarjeta:** Issue #60 (`[Perf]: Mejora visual y de optimización del Frontend`) / Trello *Refactor 03: Mejora del frontEnd*
- **Documentos de referencia:** `features/012-mapa-rendimiento/spec.md`, `plan.md`, `tasks.md`, `docs/ADR/ADR-11-agrupacion-de-marcadores-en-el-mapa.md`, `docs/rendimiento/experimento-4-baseline-frontend.md`

---

## 1. Resumen de la validación y veredicto

**Veredicto final: VALIDACIÓN FAVORABLE ✅**

La feature `012-mapa-rendimiento` implementa agrupación geográfica en servidor por cuadrícula determinista (`GET /api/v2/incidents/map/clusters`) junto con optimizaciones de renderizado y carga diferida en el frontend, manteniendo intacto `GET /api/v2/incidents/map` (`015`).

- **Backend:** `823` tests unitarios/H2 + `2` tests de integración contra PostgreSQL 16 real = **0 fallos, 0 errores, 0 omitidos**.
- **Frontend:** `42` archivos / `387` tests Vitest en verde (**0 fallos**), `npm run lint` con **0 errores y 0 warnings**, y `npm run build` exitoso reduciendo el chunk inicial de `1.063,46 kB` a **`313,74 kB`** con **`0` referencias a `jspdf`** en el paquete inicial y en `/map`.
- **Rendimiento real en PostgreSQL 16 (4.500 incidencias activas / 5.000 totales, Málaga completa, zoom 13):**
  - **1 única petición** (frente a 45 secuenciales), payload **3.253 bytes (~3,18 KiB)** (< 50 KB), latencia mediana **39,1 ms** / p95 **143,0 ms** (< 300 ms), **22 clusters** (≤ 144) sumando exactamente **4.500**, con exclusión verificada de estados terminales (`CLOSED` y `REJECTED`) y `0` campos PII (`citizenEmail`, `description`).
- **Verificación manual / end-to-end en navegador (`http://localhost:5173/map`):** login como `ADMIN`, cambio de filtro a «Todas» (`4.500 incidencias visibles` con solo **48** `.leaflet-marker-icon`: 47 clusters + 1 pin), `fitBounds` progresivo al pulsar clusters hasta desagrupar por completo (`30` individuales), popup ligero sin descripción + cierre automático al abrir `IncidentDetailModal` y marcador temporal independiente al pulsar «Crear incidencia».

---

## 2. Tabla de Trazabilidad de Requisitos Funcionales (EARS) y Cobertura de Tests

| ID | Requisito (resumen EARS) | Pruebas que lo cubren | Estado |
| :--- | :--- | :--- | :--- |
| **RF-1** | Con `> 50` incidencias y `zoom < 19`, agrupa en servidor en 1 consulta acotada (≤ 144 celdas) | `IncidenciaMapClusterRepositoryTest`, `IncidentMapClusterPostgresIntegrationTest`, `IncidentMapClustersServiceTest`, `IncidentControllerV2Test` | ✅ Cumplido |
| **RF-2** | Con `≤ 50` incidencias en área visible, devuelve y muestra marcadores individuales a cualquier zoom | `IncidentMapClustersServiceTest`, prueba navegador (`/map` 45 y 30 visibles) | ✅ Cumplido |
| **RF-3** | En `zoom ≥ 19` con `> 50` incidencias, devuelve marcadores individuales acotados a máx. 100 (+ aviso `truncated`) | `IncidentMapClustersServiceTest`, `IncidentsMap.test.jsx` | ✅ Cumplido |
| **RF-4** | Solo forma agrupaciones con `≥ 2` incidencias; las aisladas se muestran individuales | `IncidentMapClustersServiceTest`, `IncidentMapClusterMapperV2Test`, `mapClusterUtils.test.js` | ✅ Cumplido |
| **RF-5** | Muestra el contador numérico total en cada agrupación | `IncidentMapClusterMapperV2Test`, `mapClusterUtils.test.js`, `IncidentsMap.test.jsx` | ✅ Cumplido |
| **RF-6** | Destaca la prioridad más alta presente en el grupo (`CRITICAL > HIGH > MEDIUM > LOW`) sin ocultar el contador | `IncidentMapClusterMapperV2Test`, `IncidenciaMapClusterRepositoryTest`, `mapClusterUtils.test.js` | ✅ Cumplido |
| **RF-7** | Comunica la prioridad destacada mediante indicador no dependiente solo del color (símbolo + borde + `aria-label`) | `mapClusterUtils.test.js`, `IncidentsMap.test.jsx` | ✅ Cumplido |
| **RF-8** | Al pulsar una agrupación, amplía el mapa al área geográfica de sus incidencias (`fitBounds` / `flyTo` en área cero) | `IncidentsMap.test.jsx`, prueba navegador (`73 → 271`, `11 → 30`) | ✅ Cumplido |
| **RF-9** | Envía filtros avanzados y filtro temporal rápido (intersección y rango invertido) al servidor respetando RBAC | `dateUtils.test.js`, `incidentService.test.js`, `MapPage.test.jsx`, `IncidentMapClustersServiceTest` | ✅ Cumplido |
| **RF-10** | Cancela peticiones anteriores en vuelo al cambiar viewport, zoom o filtros sin mostrar error | `incidentService.test.js`, `MapPage.test.jsx` | ✅ Cumplido |
| **RF-11** | Omite PII (`citizenEmail`) y colecciones pesadas en respuestas de agrupaciones y marcadores | `IncidentMapClusterMapperV2Test`, `IncidentControllerV2Test`, `MapPage.test.jsx` (ADR-14) | ✅ Cumplido |
| **RF-12** | Rechaza coordenadas faltantes/inválidas o `zoom` fuera de `[0, 22]` con HTTP 400 (y 401 sin sesión) | `IncidentMapClustersServiceTest`, `IncidentControllerV2Test` | ✅ Cumplido |
| **RF-13** | Reutiliza una única instancia de icono `L.divIcon` por estado/color entre marcadores y renders | `leafletIcons.test.js` | ✅ Cumplido |
| **RF-14** | Memoiza las colecciones representables de incidencias y agrupaciones si no cambian los datos | `mapClusterUtils.test.js`, `IncidentsMap.test.jsx` | ✅ Cumplido |
| **RF-15** | Evita re-renderizar `IncidentsMap` ante cambios ajenos a la cartografía (p. ej. `toastMessage`) | `MapPage.test.jsx`, `IncidentsMap.test.jsx` | ✅ Cumplido |
| **RF-16** | Reutiliza la ficha completa existente (`IncidentDetailModal`) al seleccionar una incidencia | `MapPage.test.jsx`, `IncidentsMap.test.jsx`, prueba navegador | ✅ Cumplido |
| **RF-17** | Popup ligero de incidencia con estado, categoría (si existe), título y «Ver detalle completo» (sin descripción; marcador temporal excluido) | `IncidentsMap.test.jsx`, prueba navegador | ✅ Cumplido |
| **RF-18** | Al pulsar «Ver detalle completo» abre la ficha completa | `IncidentsMap.test.jsx`, `MapPage.test.jsx`, prueba navegador | ✅ Cumplido |
| **RF-19** | Al pulsar «Ver detalle completo» cierra automáticamente el popup abierto (`map.closePopup()`) | `IncidentsMap.test.jsx`, prueba navegador (`.leaflet-popup: 0`) | ✅ Cumplido |
| **RF-20** | Marcador temporal de alta siempre independiente fuera de cualquier agrupación | `IncidentsMap.test.jsx`, prueba navegador (`28 → 29 → 28`) | ✅ Cumplido |
| **RF-21** | Tras crear una incidencia, retira el marcador temporal y recarga el mapa desde el servicio | `MapPage.test.jsx` | ✅ Cumplido |
| **RF-22** | Al cargar `/map` omite la descarga inicial del módulo de generación de informes PDF | `App.test.jsx`, verificación `npm run build` (`0` refs a `jspdf`) | ✅ Cumplido |

### Verificación de Requisitos No Funcionales (NFR)

| ID | Objetivo | Resultado medido | Estado |
| :--- | :--- | :--- | :--- |
| **NFR-1** | 1 petición, `< 50 KB`, `p95 < 300 ms` (4.500 activas) | 1 petición, `3.253 bytes`, mediana `39,1 ms` / p95 `143,0 ms` | ✅ Cumplido |
| **NFR-2 / NFR-3** | Navegación fluida sin bloqueos > 100 ms | Verificado en navegador sobre build de producción con 4.500 activas | ✅ Cumplido |
| **NFR-4** | Techo firme `≤ 1.000` nodos DOM y `≤ 144` celdas | `22` clusters en API / `48` `.leaflet-marker-icon` en DOM | ✅ Cumplido |
| **NFR-5** | Sin `jspdf` en el paquete inicial ni en `/map` | `0` referencias en `index-*.js`, `MapPage-*.js` y `Map-*.js` (`index` 313,74 kB) | ✅ Cumplido |
| **NFR-6** | Suma de contadores exacta frente a `totalElements` | `4.500 == 4.500` en PostgreSQL real y verificado en tests | ✅ Cumplido |
| **NFR-7** | Sin PII ni consultas N+1 | `0` `citizenEmail`/`description`, consulta agregada + lote único `findAllById` | ✅ Cumplido |

---

## 3. Métricas de Cobertura Técnica de Código

### Backend (JaCoCo — `Backend/target/site/jacoco/index.html`)

| Métrica | Cubierto / Total | Porcentaje |
| :--- | ---: | ---: |
| **Instrucciones** | `16.121 / 19.893` | **81,04 %** |
| **Líneas** | `3.471 / 4.186` | **82,92 %** |
| **Ramas** | `1.405 / 2.198` | **63,92 %** |
| **Métodos** | `641 / 813` | **78,84 %** |
| **Clases** | `99 / 100` | **99,00 %** |

*Tests ejecutados:* `823` unitarios/H2 + `2` integración PostgreSQL real (`IncidentMapClusterPostgresIntegrationTest`, `IncidentPostgresIntegrationTest`) — **0 fallos, 0 errores, 0 omitidos**.

### Frontend (Vitest v8 — `npm run test:coverage`)

| Ámbito | Sentencias | Ramas | Funciones | Líneas |
| :--- | ---: | ---: | ---: | ---: |
| **Global (42 archivos / 387 tests)** | **86,67 %** | **76,86 %** | **82,14 %** | **87,70 %** |
| `src/components/Map/IncidentsMap.jsx` | **96,10 %** | **84,81 %** | **88,88 %** | **97,33 %** |
| `src/components/Map/mapClusterUtils.js` | **100,00 %** | **96,07 %** | **100,00 %** | **100,00 %** |
| `src/utils/leafletIcons.js` | **100,00 %** | **85,71 %** | **100,00 %** | **100,00 %** |
| `src/pages/MapPage.jsx` | **90,39 %** | **76,76 %** | **86,84 %** | **90,69 %** |
| `src/utils/dateUtils.js` | **88,88 %** | **84,21 %** | **100,00 %** | **89,90 %** |
| `src/App.jsx` | **86,66 %** | **100,00 %** | **75,00 %** | **100,00 %** |

*Linter:* `npm run lint` → **0 errores, 0 warnings**.

---

## 4. Guía rápida de prueba manual

1. **Arrancar entorno local:**
   - Base de datos: `docker compose up -d postgres`
   - Backend: `cd Backend && mvn spring-boot:run`
   - Frontend: `cd frontend && npm run build && npx vite preview --port 5173`
2. **Iniciar sesión y abrir el mapa:**
   - Entra en `http://localhost:5173/`, inicia sesión con `admin@urbanpulse.es` / `Admin1234` y entra en **Mapa** (`/map`).
3. **Probar agrupación con 4.500 activas:**
   - En la barra de fechas pulsa **«Todas»**. Comprueba que muestra `4500 incidencias visibles` (las `500` incidencias `CLOSED`/`REJECTED` no se incluyen) y que el mapa pinta **clusters** con contador numérico y símbolo de prioridad máxima (`!`, `▲`, `●`, `▼`), nunca 4.500 pines a la vez.
4. **Probar zoom por cluster y desagregación:**
   - Haz clic en un cluster grande: el mapa se acerca automáticamente a esa zona y lo divide en clusters menores; al seguir acercando hasta quedar `≤ 50` incidencias visibles, verás todos los pines individuales sin agrupar.
5. **Probar popup ligero y detalle completo:**
   - Haz clic en un marcador individual: verifica que solo muestra estado, categoría (si tiene), título y **«Ver detalle completo»** (sin descripción). Al pulsar el botón se abre la ficha completa y se cierra el popup.
6. **Probar marcador temporal de alta:**
   - Pulsa **«Crear incidencia»**, haz clic en el mapa para colocar el marcador temporal (queda fuera de los clusters) y pulsa **«Cancelar»** para comprobar que desaparece sin dejar restos.
