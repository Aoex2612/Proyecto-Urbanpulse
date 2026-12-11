# 019 — Tarea 3: Cliente AEMET y normalización de la predicción

_Registro de lo implementado para la Tarea 3 (subtareas 3.1 a 3.3). La subtarea 3.4 (validación) queda reservada para `sdd-validate`._

## Estado

- **Rama:** `feature019/MicroservicioDatosExternos_AEMET-EMT`
- **Subtareas:** 3.1 a 3.3 completadas; 3.4 pendiente.
- **Tests:** `cd external-data-service && mvn -B test` → **BUILD SUCCESS** (11 tests, 0 fallos, 0 errores, 5 omitidos por no haber Docker disponible).

## Cambios realizados

### 3.1 Cliente `AemetClient`

- `org.bulbaseros.externaldata.client.AemetClient` implementa el flujo de dos pasos de AEMET OpenData:
  1. `GET {base-url}/api/prediccion/especifica/municipio/horaria/{municipio}?api_key={key}`.
  2. Lectura del campo `datos` y `GET` a esa URL para descargar la predicción.
- `AemetClientConfig` crea un `RestTemplate` dedicado (`aemetRestTemplate`) con timeouts de conexión y
  lectura configurables mediante `external-data.aemet.connect-timeout-ms` y `read-timeout-ms` (3000 ms por defecto).
- Nueva configuración en `application.yml`: `base-url`, `connect-timeout-ms` y `read-timeout-ms`, con variables
  de entorno opcionales `AEMET_BASE_URL`, `AEMET_CONNECT_TIMEOUT_MS` y `AEMET_READ_TIMEOUT_MS`.
- `AemetClientException` (excepción propia) envuelve fallos HTTP, de comunicación y de parseo para que la ingesta
  pueda conservar la última predicción válida.

### 3.2 Normalización a `AemetWeather`

- Recorre `prediccion.dia[].hora[]`, toma `temperatura.value`, `precipitacion.value`, `viento.velocidad` y
  `estadoCielo.descripcion` (aceptando `velocidad` como número o como objeto con `value`).
- Descarta registros incompletos antes de comparar horas.
- Construye la marca temporal combinando `fecha` y `periodo` en UTC y elige la hora más cercana a
  `clock.instant()` (reloj `Clock` en UTC sustituible en pruebas).
- Devuelve `AemetWeather` con `municipalityCode` configurado (29067) y `observedAt` en UTC.
- Devuelve `Optional.empty()` únicamente si la respuesta es válida pero no contiene ningún registro utilizable.

### 3.3 Fixtures y pruebas

- Fixtures en `src/test/resources/fixtures/aemet/`: `respuesta-inicial-valida.json`, `prediccion-valida.json`,
  `prediccion-incompleta.json` y `prediccion-corrupta.json`.
- `AemetClientTest` con `MockRestServiceServer` cubre: flujo de dos pasos y normalización de la hora más cercana,
  respuesta incompleta sin excepción (`Optional.empty()`), predicción corrupta (`AemetClientException`) y
  errores HTTP 401 y 429 (`AemetClientException`).

## Resultado de los tests

```
[INFO] Tests run: 11, Failures: 0, Errors: 0, Skipped: 5
[INFO] BUILD SUCCESS
```

Los 5 tests omitidos son las pruebas de persistencia con Testcontainers, que se saltan limpiamente sin Docker.

## Siguiente paso

Tarea 4: cliente EMT y normalización de paradas y llegadas.
