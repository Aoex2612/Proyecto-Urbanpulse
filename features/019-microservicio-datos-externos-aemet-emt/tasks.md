# 019 — Microservicio de Datos Externos (AEMET y EMT) — Tareas

_Checklist accionable derivada del `plan.md`. Tareas principales y subtareas pequeñas y concretas; marca `[x]` al completarlas._

## [ ] Tarea 1: Esqueleto del microservicio, configuración e infraestructura local - RF-1, RF-2, RNF-Desacoplamiento, RNF-Seguridad
- [x] 1.1 Crear el proyecto Maven `external-data-service/pom.xml` con Spring Boot 3.4.3, Java 21, Web, Data MongoDB, Validation, Actuator, Micrometer Prometheus y Lombok.
- [x] 1.2 Crear `ExternalDataServiceApplication` en `org.bulbaseros.externaldata` con `@EnableScheduling` y el test de carga de contexto.
- [x] 1.3 Configurar `application.yml` (`server.port=8081`, URI MongoDB, `auto-index-creation`, intervalos de AEMET/EMT, `max-age-ms`, `max-concurrency`, `internal-api-key`) y `application-dev.yml` para arranque local.
- [x] 1.4 Añadir `external-mongo` (MongoDB 7, puerto 27017, volumen `external_mongo_data`) a `docker-compose.yml` y las variables nuevas a `.env.example`.
- [ ] 1.5 Validar contra los criterios de aceptación de `spec.md`.

## [ ] Tarea 2: Documentos MongoDB, índices geoespaciales y repositorios - Depende de Tarea 1 - RF-1, RF-2, RF-3
- [x] 2.1 Crear el documento `EmtStop` (`stopCode` único, `name`, `location` como `GeoJsonPoint`, `lines`, `fetchedAt`) con índice `2dsphere`.
- [x] 2.2 Crear el documento `EmtArrival` (`stopCode`, `line`, `destination`, `minutes`, `observedAt`) con índice compuesto `(stopCode, observedAt)` y TTL/limpieza para datos de más de 1 hora.
- [x] 2.3 Crear el documento `AemetWeather` (`municipalityCode` único, `temperature`, `precipitation`, `windSpeed`, `skyState`, `observedAt`) para upsert por municipio.
- [x] 2.4 Crear los repositorios `EmtStopRepository`, `EmtArrivalRepository` y `AemetWeatherRepository` con consulta de proximidad por radio, paginación y borrado de llegadas antiguas.
- [x] 2.5 Crear pruebas `@DataMongoTest`/Testcontainers verificando creación de índices, consulta por cercanía, orden por distancia y limpieza de llegadas.
- [ ] 2.6 Validar contra los criterios de aceptación de `spec.md`.

## [ ] Tarea 3: Cliente AEMET y normalización de la predicción - Depende de Tarea 1 - RF-1, RF-3, RF-9
- [x] 3.1 Crear `AemetClient` con el flujo de dos pasos de AEMET OpenData (petición con `api_key` al municipio `29067` y descarga de la URL devuelta en `datos`) y timeouts configurables.
- [x] 3.2 Implementar la normalización de temperatura, precipitación, viento y estado del cielo de la hora vigente a `AemetWeather`, descartando registros incompletos.
- [x] 3.3 Añadir fixtures JSON (respuesta válida, incompleta, corrupta, 401 y 429) y pruebas unitarias `AemetClientTest` con `MockRestServiceServer`.
- [ ] 3.4 Validar contra los criterios de aceptación de `spec.md`.

## [ ] Tarea 4: Cliente EMT y normalización de paradas y llegadas - Depende de Tarea 1 - RF-2, RF-3, RF-5
- [x] 4.1 Crear `EmtClient` con URLs configurables para el catálogo de paradas (GeoJSON/CSV) y los tiempos de llegada por parada, con timeout y concurrencia acotada.
- [x] 4.2 Implementar el parseo tolerante del catálogo y de las llegadas, la validación de coordenadas dentro de Málaga y el descarte de registros inválidos.
- [x] 4.3 Añadir fixtures y pruebas unitarias `EmtClientTest` (catálogo válido, respuesta incompleta, formato inesperado y coordenadas fuera de Málaga).
- [ ] 4.4 Validar contra los criterios de aceptación de `spec.md`.

## [ ] Tarea 5: Servicios de ingesta programada y conservación ante fallos - Depende de Tarea 2, Tarea 3, Tarea 4 - RF-1, RF-2, RF-3
- [x] 5.1 Crear `AemetIngestionService` con upsert de la predicción y `@Scheduled(fixedDelayString = "${external-data.aemet.refresh-ms}")` (1 hora por defecto).
- [x] 5.2 Crear `EmtIngestionService` con refresco de catálogo y llegadas cada 3 minutos por defecto (`external-data.emt.refresh-ms`), concurrencia acotada y limpieza de llegadas antiguas.
- [x] 5.3 Asegurar que cada ejecución solo reemplaza datos cuando la descarga y el parseo son correctos; ante error, registrar y conservar la copia válida anterior (RF-3).
- [x] 5.4 Usar `Instant` en UTC en todas las marcas temporales y cubrir con pruebas que un fallo de descarga no sobrescribe datos previos.
- [ ] 5.5 Validar contra los criterios de aceptación de `spec.md`.

## [ ] Tarea 6: Política de frescura y servicio de contexto geoespacial - Depende de Tarea 2, Tarea 4 - RF-4, RF-5, RF-6, RF-8, RF-9
- [x] 6.1 Crear `EmtFreshnessPolicy` con `maxAge=5 min`: fresco si `observedAt` es posterior a `now - 5 min`; exactamente 5 minutos se considera caducado.
- [x] 6.2 Crear `ContextService` para obtener la última predicción AEMET (sin caducidad, RF-9), filtrar paradas por radio (`2dsphere`, 1 km por defecto o `radiusMeters`, RF-5/RF-6), ordenar por distancia y devolver el bloque EMT vacío si no hay datos frescos (RF-8).
- [x] 6.3 Crear DTOs y mappers del microservicio (`ContextResponse`, `WeatherResponse`, `EmtBlockResponse`, `EmtStopResponse`, `EmtArrivalResponse`) sin exponer documentos de dominio.
- [x] 6.4 Crear pruebas `EmtFreshnessPolicyTest` (dentro, límite exacto y fuera de 5 min; AEMET antiguo sí se sirve) y `ContextServiceTest` (radio por defecto/personalizado, orden y coordenadas fuera de Málaga).
- [ ] 6.5 Validar contra los criterios de aceptación de `spec.md`.

## [ ] Tarea 7: API REST y seguridad interna del microservicio - Depende de Tarea 5, Tarea 6 - RF-4, RF-7, RF-10, RNF-Seguridad, RNF-Escalabilidad de lecturas
- [x] 7.1 Crear `ContextController` con `GET /api/v1/context`, `GET /api/v1/emt/stops` (paginado) y `GET /api/v1/emt/stops/{stopCode}/arrivals`.
- [x] 7.2 Validar parámetros (`latitude`, `longitude`, `radiusMeters`, `page`, `size`) y devolver 200 con bloques vacíos ante coordenadas inválidas o fuera de Málaga.
- [x] 7.3 Crear `InternalApiKeyFilter` que exija `X-Internal-Api-Key` cuando esté configurada, excluyendo `/actuator/health`.
- [x] 7.4 Exponer `/actuator/health` y `/actuator/prometheus` con métricas de duración y fallo de ingesta.
- [x] 7.5 Crear pruebas MockMvc: respuesta completa, bloque EMT vacío por frescura, paginación y rechazo sin cabecera interna.
- [ ] 7.6 Validar contra los criterios de aceptación de `spec.md`.

## [ ] Tarea 8: Cliente de integración y DTOs en el Backend principal - Depende de Tarea 7 - RF-10
- [x] 8.1 Crear los DTOs `ExternalContextResponse`, `WeatherSnapshot`, `EmtBlock`, `EmtStopResponse` y `EmtArrivalResponse` en `org.bulbaseros.dto.external`.
- [x] 8.2 Crear `ExternalDataClient` con `RestTemplate` (timeout de conexión/lectura de 3.000 ms), URL `external-data.service-url` y cabecera `X-Internal-Api-Key`.
- [x] 8.3 Integrar el `CircuitBreaker` existente y devolver `Optional.empty()` con advertencia ante timeout, error HTTP o circuito abierto.
- [x] 8.4 Crear `ExternalDataClientTest` con `MockRestServiceServer` (200 válido, timeout, 500 y circuito abierto).
- [ ] 8.5 Validar contra los criterios de aceptación de `spec.md`.

## [ ] Tarea 9: Servicio y endpoint de contexto externo en el Backend - Depende de Tarea 8 - RF-4, RF-5, RF-6, RF-9, RF-10
- [x] 9.1 Crear `ExternalContextQueryService` que combine la respuesta de `ExternalDataClient` con `MalagaOpenDataService.resolveLocation` (barrio/distrito bajo demanda) y degrade a bloques vacíos ante fallo.
- [x] 9.2 Exponer `GET /api/v2/incidents/{id}/external-context` en `IncidentControllerV2` reutilizando las comprobaciones de acceso existentes.
- [x] 9.3 Modificar `ExternalContextService` para obtener la meteorología desde `ExternalDataClient` (fuente `AEMET`), manteniendo tráfico, persistencia y fallback silencioso.
- [x] 9.4 Crear los mappers necesarios en `org.bulbaseros.mappers` para convertir la respuesta externa a DTOs y a `ObservacionesExternas`.
- [x] 9.5 Crear pruebas de `ExternalContextQueryService` (composición, degradación y acceso) y de `IncidentControllerV2` para el nuevo endpoint.
- [ ] 9.6 Validar contra los criterios de aceptación de `spec.md`.

## [ ] Tarea 10: Frontend del contexto externo y cierre de CI/documentación - Depende de Tarea 9 - RF-4, RNF-Usabilidad y Accesibilidad
- [x] 10.1 Añadir `getIncidentExternalContext(incidentId)` en `frontend/src/services/incidentService.js` con JSDoc.
- [x] 10.2 Crear `frontend/src/components/Map/ExternalContextCard.jsx` con meteorología AEMET, barrio/distrito, paradas EMT (líneas, distancia y próximos minutos) y estado vacío “Sin datos de EMT disponibles”.
- [x] 10.3 Integrar la tarjeta en `frontend/src/components/Map/IncidentDetailModal.jsx` con carga bajo demanda y manejo silencioso de errores.
- [x] 10.4 Crear pruebas Vitest de `ExternalContextCard` (datos completos, EMT vacío y error de red) y de `getIncidentExternalContext` con Axios mockeado.
- [x] 10.5 Añadir el job `external-service` a `.github/workflows/ci.yml`, actualizar `README.md` con el comando de arranque y cerrar las variables de `.env.example`.
- [x] 10.6 Ejecutar la validación completa: `cd external-data-service && mvn test`, `cd Backend && mvn test`, `cd frontend && npm run lint && npm test`.
- [ ] 10.7 Validar contra los criterios de aceptación de `spec.md`.

---

## Mantenimiento (checklist recurrente)

- [ ] Verificar que el contrato real de AEMET y EMT sigue vigente y actualizar fixtures/cliente si cambia.
- [ ] Revisar que el refresco de EMT permanece por debajo de 5 minutos y que el umbral de frescura no se ha desajustado.
- [ ] Comprobar el crecimiento de la colección `emt_arrivals` y que la limpieza/TTL sigue activa.
