# 019 — Tarea 8: Cliente de integración y DTOs en el Backend principal

_Registro de lo implementado para la Tarea 8 (subtareas 8.1 a 8.4). La subtarea 8.5 (validación) queda reservada para `sdd-validate`._

## Estado

- **Rama:** `feature019/MicroservicioDatosExternos_AEMET-EMT`
- **Subtareas:** 8.1 a 8.4 completadas; 8.5 pendiente.
- **Tests:** `cd Backend && mvn -B test` → **BUILD SUCCESS** (786 tests, 0 fallos, 0 errores, 1 omitido).

## Cambios realizados

### 8.1 DTOs de integración

Nuevos DTOs en `org.bulbaseros.dto.external`, con Lombok (`@Data`, `@Builder`, `@NoArgsConstructor`, `@AllArgsConstructor`) y Javadoc:

- `ExternalContextResponse`: `weather` y `emt`.
- `WeatherSnapshot`: `temperature`, `precipitation`, `windSpeed`, `skyState`, `observedAt` (`Instant`).
- `EmtBlock`: `stops`.
- `EmtStopResponse`: `stopCode`, `name`, `lines`, `distanceMeters`, `arrivals`.
- `EmtArrivalResponse`: `line`, `destination`, `minutes`, `observedAt` (`Instant`).

Los nombres y tipos replican exactamente el JSON que expone `ContextResponse` en el microservicio, de modo que la deserialización es directa. El `PageResponse` del microservicio no se replica porque el listado paginado aún no lo consume el Backend (Tarea 9).

### 8.2 `ExternalDataClient`

Nuevo `org.bulbaseros.client.ExternalDataClient`:

- `RestTemplate` con timeout de conexión y lectura de 3.000 ms (`SimpleClientHttpRequestFactory` + `RestTemplateBuilder`), siguiendo el patrón de `ExternalContextService`.
- URL base desde `external-data.service-url` (`http://localhost:8081` por defecto).
- Cabecera `X-Internal-Api-Key` solo si `external-data.internal-api-key` tiene valor.
- `fetchContext(double latitude, double longitude, int radiusMeters)` consulta `GET /api/v1/context` con `UriComponentsBuilder`.
- Constructor con `RestTemplate` ya construido para pruebas con `MockRestServiceServer`.

### 8.3 Integración del `CircuitBreaker`

- Comprueba `allowExecution()` antes de la llamada; si está abierto registra advertencia y devuelve `Optional.empty()` sin petición HTTP.
- Registra `recordSuccess()` al recibir cuerpo; `recordFailure()` ante `RestClientException` (timeout, error HTTP 4xx/5xx, fallo de red) o cuerpo vacío.
- En todos los fallos devuelve `Optional.empty()` con advertencia, sin propagar excepciones (RF-10).

### 8.4 Pruebas

`ExternalDataClientTest` con `MockRestServiceServer`:

- 200 válido: deserializa meteorología (temperatura, cielo, `Instant`) y paradas/llegadas, y verifica la cabecera interna.
- Error 500 → `Optional.empty()`.
- Timeout (`SocketTimeoutException`) → `Optional.empty()`.
- Circuito abierto → `Optional.empty()` sin realizar petición.

## Configuración

En `Backend/src/main/resources/application.properties`:

```properties
external-data.service-url=${EXTERNAL_DATA_SERVICE_URL:http://localhost:8081}
external-data.internal-api-key=${EXTERNAL_INTERNAL_API_KEY:}
```

`EXTERNAL_DATA_SERVICE_URL` y `EXTERNAL_INTERNAL_API_KEY` ya estaban declaradas en `.env.example`; no requieren cambios.

## Resultado de los tests

```
[INFO] Tests run: 786, Failures: 0, Errors: 0, Skipped: 1
[INFO] BUILD SUCCESS
```

El test omitido es la prueba de integración que requiere PostgreSQL, que se salta limpiamente sin la base de datos levantada.

## Siguiente paso

Tarea 9: `ExternalContextQueryService`, endpoint `GET /api/v2/incidents/{id}/external-context` y migración de `ExternalContextService` a `ExternalDataClient`.
