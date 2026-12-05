# 019 — Tarea 2: Documentos MongoDB, índices geoespaciales y repositorios

_Registro de lo implementado para la Tarea 2 (subtareas 2.1 a 2.5). La subtarea 2.6 (validación) queda reservada para `sdd-validate`._

## Estado

- **Rama:** `feature019/MicroservicioDatosExternos_AEMET-EMT`
- **Subtareas:** 2.1 a 2.5 completadas; 2.6 pendiente.
- **Tests:** `cd external-data-service && mvn -B test` → **BUILD SUCCESS** (6 tests, 0 fallos, 0 errores).
  Las pruebas de persistencia se ejecutan con Docker disponible y se omiten limpiamente si no lo está.

## Cambios realizados

### 2.1 Documento `EmtStop`

- `org.bulbaseros.externaldata.document.EmtStop` sobre la colección `emt_stops`.
- Campos: `id`, `stopCode` (índice único `stop_code_unique`), `name`, `location`
  (`GeoJsonPoint` con índice geoespacial `2dsphere` `location_2dsphere`), `lines` y `fetchedAt`.

### 2.2 Documento `EmtArrival`

- `org.bulbaseros.externaldata.document.EmtArrival` sobre la colección `emt_arrivals`.
- Campos: `id`, `stopCode`, `line`, `destination`, `minutes` y `observedAt`.
- Índice compuesto `stop_observed` sobre `(stopCode, observedAt)`.
- Índice TTL `observed_at_ttl` sobre `observedAt` con expiración a 1 hora, complementado por el
  borrado explícito `deleteByObservedAtBefore` para pruebas y limpieza programada.

### 2.3 Documento `AemetWeather`

- `org.bulbaseros.externaldata.document.AemetWeather` sobre la colección `aemet_weather`.
- Campos: `id`, `municipalityCode` (índice único `municipality_code_unique`), `temperature`,
  `precipitation`, `windSpeed`, `skyState` y `observedAt`; un documento por municipio para el upsert.

### 2.4 Repositorios

- `EmtStopRepository`: `findByLocationNear` (lista y variante paginada con `Pageable`) usando el índice
  `2dsphere`, ordenada por distancia ascendente, y `findByStopCode`.
- `EmtArrivalRepository`: `findByStopCodeOrderByObservedAtDesc` y `deleteByObservedAtBefore`.
- `AemetWeatherRepository`: `findByMunicipalityCode`.

### 2.5 Pruebas de persistencia

- `ExternalDataPersistenceTest` con `@DataMongoTest` y `@Testcontainers(disabledWithoutDocker = true)`
  sobre `mongo:7.0`, con `auto-index-creation` activado.
- Cubre: creación de índices (único, `2dsphere`, compuesto y TTL), consulta de proximidad dentro de 1 km,
  orden por distancia, paginación, borrado de llegadas de más de 1 hora y recuperación por municipio.
- Se añadieron las dependencias de test `org.testcontainers:mongodb` y `org.testcontainers:junit-jupiter`
  (versiones gestionadas por Spring Boot) y se fijó Lombok como annotation processor explícito en el pom.
- El test de contexto existente excluye ahora también `MongoRepositoriesAutoConfiguration` para seguir
  arrancando sin un MongoDB real.

## Resultado de los tests

```
[INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```

## Siguiente paso

Tarea 3: cliente AEMET y normalización de la predicción.
