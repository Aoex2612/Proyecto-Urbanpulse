# 019 — Microservicio de Datos Externos (AEMET y EMT) — Plan

_Cómo se implementa lo descrito en `spec.md`. Respeta la `constitution/` y se sustenta en [ADR-15](../../docs/ADR/ADR-15-microservicio-datos-externos-aemet-emt.md)._

## Enfoque

Se crea un microservicio Spring Boot independiente (`external-data-service/`) con MongoDB propio. El servicio ingesta periódicamente AEMET (predicción municipal de Málaga) y EMT (paradas en formato GeoJSON y tiempos de llegada), normaliza los datos y los expone por REST. El Backend principal consume ese contrato con timeout corto y Circuit Breaker, sustituyendo la llamada directa a Open-Meteo y manteniendo la resolución territorial bajo demanda (`MalagaOpenDataService`). La frescura de EMT se evalúa en lectura: si los datos superan 5 minutos, el bloque EMT se devuelve vacío; AEMET sirve siempre la última predicción. El frontend muestra ambos bloques en el detalle de la incidencia.

## Implementación

### 1. Nuevo microservicio

- Crear proyecto Maven `external-data-service/` (Spring Boot 3.4.3, Java 21, paquete base `org.bulbaseros.externaldata`).
  - Dependencias: `spring-boot-starter-web`, `spring-boot-starter-data-mongodb`, `spring-boot-starter-validation`, `spring-boot-starter-actuator`, `micrometer-registry-prometheus`, Lombok.
  - Archivos: `external-data-service/pom.xml`, `ExternalDataServiceApplication.java` con `@EnableScheduling`.
- Configuración por entorno en `external-data-service/src/main/resources/application.yml`:
  - `server.port=8081`, `spring.data.mongodb.uri` propio, `spring.data.mongodb.auto-index-creation=true`.
  - `external-data.aemet.api-key`, `municipio=29067`, `refresh-ms` (por defecto 3600000).
  - `external-data.emt.catalog-url`, `arrivals-url`, `refresh-ms` (por defecto 180000, inferior al umbral de 5 min), `max-age-ms=300000`, `max-concurrency`.
  - `external-data.internal-api-key` para autenticación entre servicios.
- Perfil `application-dev.yml` con URI local de MongoDB o MongoDB embebido/Testcontainers para tests y arranque local.

### 2. Modelo de datos y persistencia (MongoDB propio)

- Colecciones y documentos:
  - `emt_stops`: `id`, `stopCode` (índice único), `name`, `location` (`GeoJsonPoint` con índice geoespacial `2dsphere`), `lines`, `fetchedAt`.
  - `emt_arrivals`: `id`, `stopCode`, `line`, `destination`, `minutes`, `observedAt`; índice compuesto por `(stopCode, observedAt)` e índice TTL opcional o limpieza programada para llegadas anteriores a 1 hora.
  - `aemet_weather`: `id`, `municipalityCode` (índice único), `temperature`, `precipitation`, `windSpeed`, `skyState`, `observedAt`; un documento por municipio (upsert).
- Repositorios Spring Data MongoDB (`MongoRepository`) con consultas geoespaciales por proximidad (`Near` / `GeoWithin` sobre `2dsphere`) y ordenación por distancia.

### 3. Ingesta programada

- `AemetIngestionService` + `AemetClient`:
  - Flujo de dos pasos de AEMET OpenData: petición al endpoint de predicción horaria de municipio (`29067`) con `api_key`, lectura de la URL devuelta en `datos` y descarga del JSON.
  - Normalización de temperatura, precipitación, viento y estado del cielo de la hora vigente; upsert en `aemet_weather`.
  - `@Scheduled(fixedDelayString = "${external-data.aemet.refresh-ms}")`; por defecto cada hora.
- `EmtIngestionService` + `EmtClient`:
  - Descarga del catálogo de paradas (GeoJSON/CSV de Datos Abiertos de Málaga) y de los tiempos de llegada por parada mediante el endpoint público de EMT; ambas URLs configurables.
  - Normalización, validación de coordenadas dentro de Málaga y descarte de registros incompletos.
  - `@Scheduled(fixedDelayString = "${external-data.emt.refresh-ms}")`; por defecto cada 3 minutos. Concurrencia acotada (`max-concurrency`) para no saturar al proveedor.
- RF-3: cada ejecución solo reemplaza documentos cuando la descarga y el parseo han sido correctos; ante error se registra y se conserva la copia válida anterior.
- Marca temporal siempre en UTC (`Instant`), independiente de la zona horaria del servidor.

### 4. API de consulta del microservicio

- `ContextController`:
  - `GET /api/v1/context?latitude=...&longitude=...&radiusMeters=1000` → bloque `weather` (última predicción AEMET, sin caducidad) y bloque `emt` (paradas cercanas con sus tiempos de llegada o vacío si supera 5 minutos).
  - `GET /api/v1/emt/stops?latitude=...&longitude=...&radiusMeters=...&page=&size=` → listado paginado (RF-7).
  - `GET /api/v1/emt/stops/{stopCode}/arrivals` → tiempos de llegada vigentes de una parada.
- `ContextService`: consulta geoespacial `2dsphere` sobre el radio solicitado (1 km por defecto), ordenación por distancia y cálculo de `distanceMeters`.
- Frescura (RF-8): `EmtFreshnessPolicy.isFresh(observedAt, now, maxAge=5 min)`; en el límite exacto de 5 minutos se considera caducado. AEMET no aplica política de frescura (RF-9).
- Coordenadas inválidas o fuera de Málaga: respuesta 200 con bloques vacíos, sin error interno (casos límite de la spec).
- DTOs + mappers dedicados; controladores sin documentos de dominio MongoDB expuestos directamente (constitución).
- Filtro `InternalApiKeyFilter` que exige `X-Internal-Api-Key` cuando `internal-api-key` está configurada; excluye `/actuator/health`.
- Actuator y Prometheus en `/actuator/health` y `/actuator/prometheus`.

### 5. Integración con el Backend principal

- Crear cliente `ExternalDataClient` en `Backend/src/main/java/org/bulbaseros/client/ExternalDataClient.java`:
  - `RestTemplate` con timeout de conexión/lectura de 3.000 ms y URL base `external-data.service-url`.
  - Cabecera `X-Internal-Api-Key` y Circuit Breaker existente (`service/resilience/CircuitBreaker`).
  - Ante timeout, error HTTP o circuito abierto devuelve `Optional.empty()` y registra advertencia (RF-10).
- DTOs de integración en `org.bulbaseros.dto.external`: `ExternalContextResponse`, `WeatherSnapshot`, `EmtBlock`, `EmtStopResponse`, `EmtArrivalResponse`.
- Crear `ExternalContextQueryService`:
  - Carga la incidencia, obtiene coordenadas y consulta `ExternalDataClient` + `MalagaOpenDataService.resolveLocation` (territorio bajo demanda, como hasta ahora).
  - Compone la respuesta final (`weather`, `emt`, `district`, `neighborhood`) y degrada a bloques vacíos ante fallo.
- Exponer `GET /api/v2/incidents/{id}/external-context` en `IncidentControllerV2`, reutilizando las comprobaciones de acceso a la incidencia existentes.
- Modificar `ExternalContextService`: la captura meteorológica de creación pasa a usar `ExternalDataClient` (fuente `AEMET`); se mantiene la ingesta de tráfico y la persistencia en `external_observations` / `incident_contexts`. Si el microservicio no responde, se guardan solo las observaciones disponibles sin bloquear la incidencia.
- Mappers en `org.bulbaseros.mappers` para convertir la respuesta externa a DTOs y a `ObservacionesExternas`.

### 6. Frontend

- Añadir `getIncidentExternalContext(incidentId)` en `frontend/src/services/incidentService.js` (JSDoc incluido).
- Crear `frontend/src/components/Map/ExternalContextCard.jsx`:
  - Bloque meteorológico AEMET (temperatura, precipitación, viento).
  - Bloque EMT con paradas cercanas, líneas, distancia y próximos minutos de llegada; estado vacío “Sin datos de EMT disponibles”.
  - Barrio/distrito cuando exista.
- Integrar la tarjeta en `frontend/src/components/Map/IncidentDetailModal.jsx` con carga bajo demanda y manejo de error silencioso.
- Mantener estilos y estructura de los componentes existentes (`IncidentContextCard`, `IncidentAssetCard`).

### 7. Infraestructura, configuración y CI

- `docker-compose.yml`: añadir `external-mongo` (MongoDB 7, puerto 27017, volumen `external_mongo_data`) y declararlo en `urbanpulse_network`.
- `.env.example`: `AEMET_API_KEY`, `EXTERNAL_DATA_MONGO_URI`, `EXTERNAL_DATA_SERVICE_URL`, `EXTERNAL_INTERNAL_API_KEY`, `EMT_CATALOG_URL`, `EMT_ARRIVALS_URL`, `EMT_REFRESH_MS`, `AEMET_REFRESH_MS`.
- `.github/workflows/ci.yml`: nuevo job `external-service` con `mvn -B clean test` en `external-data-service/`.
- `README.md`: comando de arranque (`cd external-data-service && mvn spring-boot:run`) y variables necesarias.

## Cobertura de requisitos

| Requisito | Dónde se cubre |
| --- | --- |
| RF-1 | `AemetIngestionService` programado |
| RF-2 | `EmtIngestionService` programado (< 5 min) |
| RF-3 | Escritura atómica por ejecución + conservación de copia válida |
| RF-4 | `GET /api/v1/context` + composición territorial en el core |
| RF-5 / RF-6 | Radio 1 km por defecto y parámetro `radiusMeters` |
| RF-7 | Paginación en listados de paradas |
| RF-8 | `EmtFreshnessPolicy` (5 min, caducado en el límite) |
| RF-9 | AEMET sin caducidad |
| RF-10 | `ExternalDataClient` con timeout + Circuit Breaker + fallback vacío |

## Decisiones

- **Microservicio con base de datos propia en lugar de tablas en el Backend** — aísla fallos y despliegues; se descarta compartir el esquema de incidencias para no acoplar ciclos de vida. Registrado en ADR-15.
- **REST/JSON con timeout y Circuit Breaker en lugar de mensajería** — encaja con el stack y evita introducir Kafka/RabbitMQ; se descarta el broker por complejidad operativa no justificada.
- **`@Scheduled` en lugar de Quartz** — suficiente para una instancia y sin dependencias nuevas; se documenta el límite de escalado horizontal.
- **Frescura evaluada en lectura en lugar de borrado programado** — conserva histórico reciente y garantiza que un fallo de ingesta nunca sirva EMT obsoleto; el borrado de llegadas antiguas solo limita el crecimiento.
- **Territorio resuelto en el core bajo demanda** — evita duplicar la lógica de `MalagaOpenDataService` y respeta el “fuera de alcance” de la spec.

## Riesgos

- **El endpoint de tiempos de EMT no está documentado públicamente** — se encapsula en `EmtClient` con URL configurable y parser tolerante; si cambia el contrato, solo se ajusta el cliente. Validar el contrato real durante la implementación con una fixture.
- **Límite de peticiones o carga por refresco cada 3 minutos** — concurrencia acotada, reintento en el siguiente ciclo y métricas de duración/fallo en Actuator.
- **AEMET requiere API key y puede devolver 429** — clave por variable de entorno, refresco horario y conservación de la última predicción válida.
- **Duplicación de ingesta si se escalan instancias** — una instancia por defecto; si se escala, añadir bloqueo distribuido (ShedLock) en una iteración posterior.
- **Latencia añadida al detalle de la incidencia** — timeout de 3 s, Circuit Breaker y carga bajo demanda; el detalle se muestra aunque el contexto llegue vacío.

## Estrategia de tests

- **Unitarios del microservicio:**
  - `AemetClientTest` / `EmtClientTest`: parseo de fixtures válidas, incompletas y corruptas; dos pasos de AEMET; descarte de registros inválidos.
  - `EmtFreshnessPolicyTest`: datos dentro de 5 min, exactamente 5 min (caducado), más de 5 min y sin datos; AEMET antiguo sí se sirve.
  - `ContextServiceTest`: Haversine, radio por defecto y personalizado, coordenadas fuera de Málaga, paginación y orden por distancia.
  - `AemetIngestionServiceTest` / `EmtIngestionServiceTest`: un fallo de descarga no sobrescribe los datos válidos previos.
- **Integración del microservicio:** `ContextControllerTest` con repositorios mockeados o MongoDB de test (Testcontainers), listado paginado, bloques vacíos por frescura y rechazo sin `X-Internal-Api-Key`.
- **Backend principal:**
  - `ExternalDataClientTest` con `MockRestServiceServer`: 200 válido, timeout/500, circuito abierto → `Optional.empty()`.
  - `ExternalContextQueryServiceTest`: composición con territorio, degradación a bloques vacíos y acceso a incidencia inexistente.
  - `IncidentControllerV2Test`: `GET /{id}/external-context` con y sin datos.
- **Integración real:** microservicio con MongoDB de test (Testcontainers) y núcleo con PostgreSQL mediante `@EnabledIfPostgresAvailable`, igual que el resto del proyecto.
- **Frontend (Vitest):** renderizado de `ExternalContextCard` con datos completos, bloque EMT vacío y error de red; test de `getIncidentExternalContext` con Axios mockeado.
