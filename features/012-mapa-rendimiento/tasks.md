# 012 — Rendimiento del mapa de incidencias — Tareas

_Checklist accionable derivada de `spec.md` y `plan.md` (replanificados y clarificados el 2026-12-16). Tareas principales y subtareas pequeñas y concretas en orden de dependencia (≤ 30 min por tarea); marca `[x]` al completarlas._

## [x] 01 · DTOs, proyección y mapper de agrupaciones del mapa (Backend) — RF: 1-4-5-6-11 RNF: 7
- [x] Crear `MapClusterResponseV2` e `IncidentMapClustersResponseV2` en `Backend/src/main/java/org/bulbaseros/dto/v2/` con anotaciones Lombok (`@Data`, `@Builder`, `@NoArgsConstructor`, `@AllArgsConstructor`) y Javadoc en clase y campos clave. *(RF-1, RF-4, RF-5, RF-6, RF-11)*
- [x] Crear la proyección interna `MapClusterCellProjection` en `Backend/src/main/java/org/bulbaseros/repository/` alineada con los campos `Double` de `Incidencia` (`count`, `avgLat`, `avgLng`, `minLat`, `maxLat`, `minLng`, `maxLng`, `maxPriorityRank`, `singleIncidentId`). *(RF-1, RF-4, RF-6)*
- [x] Crear `IncidentMapClusterMapperV2` en `Backend/src/main/java/org/bulbaseros/mappers/` reutilizando `IncidentMapMapperV2` e `IncidentMapCompactCodec`, resolviendo la prioridad máxima (`CRITICAL > HIGH > MEDIUM > LOW`, fallback `MEDIUM`) sin consultas adicionales ni PII. *(RF-4, RF-5, RF-6, RF-11, RNF-7)*
- [x] Añadir pruebas unitarias en `IncidentMapClusterMapperV2Test` verificando mapeo de prioridades, redondeo de coordenadas y ausencia total de `citizenEmail`, `description` y colecciones. *(RF-4, RF-5, RF-6, RF-11, RNF-7)*
- [x] Validar contra los criterios de aceptación de `spec.md`.

## [x] 02 · Consulta agregada por cuadrícula en `IncidenciaRepository` (Backend) — depende de 01 — RF: 1-4-6-9 RNF: 1-6-7
- [x] Crear `IncidenciaRepositoryCustom` e `IncidenciaRepositoryCustomImpl` usando JPA `CriteriaBuilder` con `FLOOR` estándar sobre `Double` (compatible con PostgreSQL 16 y H2), reutilizando `Specification<Incidencia>` (`bboxAndActive` + `IncidentSpecifications.build(criteria)`). *(RF-1, RF-4, RF-6, RF-9, RNF-1, RNF-7)*
- [x] Proyectar en una sola `CriteriaQuery<Tuple>` por celda `(latBucket, lngBucket)`: `count`, `AVG(lat/lng)`, `MIN/MAX(lat/lng)`, `MAX(priorityRank)` (con `MEDIUM` por defecto para prioridades nulas) y `MIN(id)` para celdas aisladas (`count == 1`), normalizando tipos numéricos vía `Number`. *(RF-1, RF-4, RF-6, RNF-6, RNF-7)*
- [x] Extender `IncidenciaRepository` con `IncidenciaRepositoryCustom`. *(RF-1)*
- [x] Añadir prueba de integración obligatoria en H2 (`IncidenciaMapClusterRepositoryTest`, ejecutada siempre en `mvn test`) y prueba `@EnabledIfPostgresAvailable` verificando `FLOOR` en `GROUP BY`, múltiples celdas, prioridad nula, filtros por fecha/categoría y coincidencia exacta de la suma de contadores. *(RF-1, RF-4, RF-6, RF-9, RNF-6, RNF-7)*
- [x] Validar contra los criterios de aceptación de `spec.md`.

## [x] 03 · Servicio `getMapClustersV2` y endpoint `GET /api/v2/incidents/map/clusters` (Backend) — depende de 01, 02 — RF: 1-2-3-4-5-6-9-11-12 RNF: 1-4-6-7
- [x] Implementar `getMapClustersV2` (`@Transactional(readOnly = true)`) en `IncidentService` validando coordenadas del *Bounding Box* y `zoom` en `[0, 22]` (HTTP 400 si inválidos), gestionando rango de fechas invertido (`start > end` → vacío sin 500), aplicando RBAC (`hasInternalAccess`), modo `MARKERS` para `≤ 50` incidencias (cualquier zoom) o `zoom ≥ 19` (tope acotado de 100 con `truncated`), cuadrícula determinista con cota defensiva (`12×12` = máx. 144 celdas) y carga por lote `findAllById` para celdas con `count == 1`. *(RF-1 a RF-6, RF-9, RF-11, RF-12, RNF-1, RNF-4, RNF-6, RNF-7)*
- [x] Exponer `@GetMapping("/map/clusters")` (antes de `/{id}`) en `IncidentControllerV2` aceptando `minLat`, `maxLat`, `minLng`, `maxLng`, `zoom` y los mismos filtros opcionales de `/map`, manteniendo intacto `GET /api/v2/incidents/map` (`015`). *(RF-1, RF-9, RF-11, RF-12)*
- [x] Añadir pruebas unitarias en `IncidentMapClustersServiceTest` (400, rango invertido, vacío, `≤ 50`, `> 50` con `zoom < 19` sin clusters de 1, `zoom ≥ 19` acotado con `truncated`, RBAC ciudadano vs interno, cota de 144 celdas) y pruebas MockMvc en `IncidentControllerV2Test` (200, 400, 401 verificando `SecurityConfig` y no regresión de `/map`). *(RF-1 a RF-6, RF-9, RF-11, RF-12, RNF-4, RNF-6, RNF-7)*
- [x] Validar contra los criterios de aceptación de `spec.md`.

## [x] 04 · Caché de iconos y utilidades puras de fechas y agrupaciones (Frontend) — RF: 4-5-6-7-9-13-14
- [x] Implementar caché de módulo (`Map`) y `clearColoredMarkerIconCache()` en `frontend/src/utils/leafletIcons.js`, y exportar `SELECTED_LOCATION_MARKER_COLOR` y `MAP_MAX_ZOOM = 19` en `frontend/src/components/Map/mapConstants.js`. *(RF-13)*
- [x] Añadir `resolveDateFilterBounds(dateFilter, referenceDate)` (UTC consistente) y `combineDateRanges(quickRange, advancedRange)` (intersección y detección de `isInvalidRange`) en `frontend/src/utils/dateUtils.js` manteniendo `filterIncidentsByDate`. *(RF-9)*
- [x] Crear `frontend/src/components/Map/mapClusterUtils.js` con `filterValidMapIncidents`, `filterValidMapClusters` (descarta `count < 2`), `getClusterPriorityMeta`, `createClusterMarkerIcon` (caché FIFO acotada a 200 entradas, contador + símbolo/clase no dependiente solo del color + `aria-label`) y `spreadCoincidentMarkers` (despliegue radial ligero para coordenadas idénticas sin mutar datos). *(RF-4, RF-5, RF-6, RF-7, RF-14)*
- [x] Añadir pruebas unitarias en `leafletIcons.test.js`, `dateUtils.test.js` y `mapClusterUtils.test.js`. *(RF-4, RF-5, RF-6, RF-7, RF-9, RF-13, RF-14)*
- [x] Validar contra los criterios de aceptación de `spec.md`.

## [x] 05 · Cliente `getMapClusters` con `AbortController` y orquestación en `MapPage` (Frontend) — depende de 03, 04 — RF: 1-9-10-15-16-20-21 RNF: 6
- [x] Añadir `getMapClusters(params, { signal })` contra `GET /api/v2/incidents/map/clusters` en `frontend/src/services/incidentService.js`, conservando `getMapIncidents` intacto. *(RF-1, RF-10)*
- [x] Unificar en `frontend/src/pages/MapPage.jsx` la consulta por viewport (`minLat`, `maxLat`, `minLng`, `maxLng`, `zoom`), filtros avanzados y rango temporal combinado (`combineDateRanges`) en una única petición debounced (300 ms) con cancelación real vía `AbortController` (ignorando silenciosamente `ERR_CANCELED`/`AbortError`, y mostrando aviso sin petición si el rango de fechas es inválido). *(RF-1, RF-9, RF-10, RNF-6)*
- [x] Actualizar el contador de cabecera y `MapDateFilter` para reflejar `totalElements` («X incidencias visibles») desde la única consulta, estabilizar todos los callbacks pasados a `<IncidentsMap>` con `useCallback` (`handleViewportChange`, `handleLocationSelected`, `handleSelectIncident`, `handleFocusConsumed`) y recargar desde el servicio tras el alta en `handleIncidentCreated`. *(RF-15, RF-16, RF-20, RF-21, RNF-6)*
- [x] Validar contra los criterios de aceptación de `spec.md`.

## [x] 06 · Pruebas de integración de `incidentService` y `MapPage` (incluyendo PII ADR-14 y aislamiento) — depende de 05 — RF: 9-10-11-15-20-21 RNF: 6-7
- [x] Ampliar `frontend/src/services/incidentService.test.js` verificando `getMapClusters` (limpieza de params, envío de `zoom`, fechas y `signal` de `AbortController`, y no regresión de `getMapIncidents`). *(RF-9, RF-10)*
- [x] Actualizar y ampliar `frontend/src/pages/MapPage.test.jsx` para cubrir: envío de viewport + `zoom` + fechas combinadas, aviso de rango de fechas invertido, cancelación silenciosa en vuelo sin alerta de error, contador con `totalElements`, no re-render de `IncidentsMap` ante cambios de `toastMessage`, flujo de alta y **preservación explícita de las pruebas de ausencia de PII (`citizenEmail`, `description`, colecciones) tras filtrar (`ADR-14`)**. *(RF-9, RF-10, RF-11, RF-15, RF-20, RF-21, RNF-6, RNF-7)*
- [x] Validar contra los criterios de aceptación de `spec.md`.

## [x] 07 · Clusters visuales, popup ligero, cierre automático y `React.memo` en `IncidentsMap` (Frontend) — depende de 04, 05 — RF: 3-4-5-6-7-8-14-15-16-17-18-19-20 RNF: 4-6
- [x] Actualizar `frontend/src/components/Map/IncidentsMap.jsx` para fijar `maxZoom={MAP_MAX_ZOOM}` (`19`), emitir `{ minLat, maxLat, minLng, maxLng, zoom }` en `moveend`/`zoomend`, memoizar `validIncidents` (con `spreadCoincidentMarkers`) y `validClusters` con `useMemo`, y exportar el componente envuelto en `React.memo`. *(RF-14, RF-15)*
- [x] Renderizar los clusters con `createClusterMarkerIcon` y evento `click` que ejecuta `map.fitBounds` sobre su caja geográfica (o `map.flyTo` al `MAP_MAX_ZOOM` si `minLat === maxLat && minLng === maxLng`), mostrar aviso discreto cuando `truncated === true`, y mantener el marcador temporal `selectedLocation` siempre fuera de los clusters con su propio popup. *(RF-3, RF-4, RF-5, RF-6, RF-7, RF-8, RF-20, RNF-4, RNF-6)*
- [x] Consolidar el popup ligero de incidencias (estado, categoría si existe, título y «Ver detalle completo», eliminando `description`), ejecutar `map.closePopup()` al pulsar el botón y añadir `MapPopupGuard` para cerrar el popup si el marcador desaparece tras mover o filtrar. *(RF-16, RF-17, RF-18, RF-19)*
- [x] Añadir los estilos de `.incident-cluster-icon` (variantes por prioridad con símbolo/borde y alto contraste) y `.map-truncated-banner` en `frontend/src/components/Map/Map.css`. *(RF-3, RF-5, RF-6, RF-7)*
- [x] Crear `frontend/src/components/Map/IncidentsMap.test.jsx` cubriendo clusters, `fitBounds`, área cero (`flyTo`), `truncated`, popup ligero + `closePopup`, cierre ante desaparición de marcador, marcador temporal independiente, aviso de vacío y alcanzando ≥ 70 % de cobertura en `IncidentsMap.jsx`. *(RF-3 a RF-8, RF-14 a RF-20, RNF-4, RNF-6)*
- [x] Validar contra los criterios de aceptación de `spec.md`.

## [x] 08 · Carga diferida por ruta en `App.jsx` para aislar el generador de PDF (Frontend) — RF: 22 RNF: 5
- [x] Convertir las importaciones de páginas en `frontend/src/App.jsx` a `React.lazy` envueltas en `<Suspense>` con fallback accesible (`role="status"` y `aria-live="polite"`), conservando intactos `ProtectedRoute` y `RoleGuard`. *(RF-22)*
- [x] Adaptar `frontend/src/App.test.jsx` a aserciones asíncronas (`findByTestId`) y añadir prueba verificando el fallback accesible mientras carga una ruta. *(RF-22)*
- [x] Ejecutar `npm run build` y comprobar en `frontend/dist/assets/` que `jspdf` / `jspdf-autotable` / `html2canvas` quedan excluidos del chunk inicial y del chunk de `MapPage`. *(RF-22, RNF-5)*
- [x] Validar contra los criterios de aceptación de `spec.md`.

## [x] 09 · Medición de rendimiento, calibración en Málaga y registro de resultados — depende de 03, 05, 07, 08 — RNF: 1-2-3-4-5-6-7
- [x] Prerrequisito operativo: levantar Docker/PostgreSQL con el conjunto sembrado de 5.000 incidencias (4.500 activas) y seleccionar el preset `ALL` («Todas») en `MapDateFilter` para medir el catálogo completo sobre Málaga.
- [x] Medir `GET /api/v2/incidents/map/clusters` sobre Málaga completa: 1 petición, payload (< 50 KB), latencia p95 (< 300 ms), ≤ 144 agrupaciones y evidencia SQL constante sin N+1.
- [x] Medir en compilación de producción (`npm run build` + `npm run preview`, entorno de referencia de `experimento-4`) nodos DOM (techo firme ≤ 1.000), FPS, tareas largas (> 100 ms) y ausencia de `jspdf` en `/map`, calibrando la fórmula de celda/zoom dentro del techo si fuese necesario.
- [x] Documentar la comparación Antes / Después y el veredicto de `NFR-1` a `NFR-7` en `docs/rendimiento/experimento-4-baseline-frontend.md` y actualizar la tabla de línea base en `features/012-mapa-rendimiento/plan.md`.
- [x] Validar contra los criterios de aceptación de `spec.md`.

## [x] 10 · Validación integral y cierre de la feature (`sdd-validate`) — depende de 01, 02, 03, 04, 05, 06, 07, 08, 09 — RF: 1-22 RNF: 1-7
- [x] Ejecutar `cd Backend && mvn clean test`, `cd frontend && npm run lint`, `npm test`, `npm run test:coverage` y `npm run build` verificando 0 fallos, cobertura global sin regresión > 1 p.p. y cobertura de `IncidentsMap.jsx` ≥ 70 %.
- [x] Actualizar `constitution/roadmap.md` reflejando el cierre de `012-mapa-rendimiento`.
- [x] Validar requisito a requisito `RF-1`..`RF-22`, `NFR-1`..`NFR-7` y todos los casos límite de `spec.md`, y redactar `docs/012-mapa-rendimiento/qa-note.md` al completar `/sdd-validate`.
- [x] Validar contra los criterios de aceptación de `spec.md`.
