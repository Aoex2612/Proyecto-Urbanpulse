# 019 — Tarea 4: Cliente EMT y normalización de paradas y llegadas

_Registro de lo implementado para la Tarea 4 (subtareas 4.1 a 4.3). La subtarea 4.4 (validación) queda reservada para `sdd-validate`._

## Estado

- **Rama:** `feature019/MicroservicioDatosExternos_AEMET-EMT`
- **Subtareas:** 4.1 a 4.3 completadas; 4.4 pendiente.
- **Tests:** `cd external-data-service && mvn -B test` → **BUILD SUCCESS** (17 tests, 0 fallos, 0 errores, 5 omitidos por no haber Docker disponible).

## Cambios realizados

### 4.1 Cliente `EmtClient`

- `org.bulbaseros.externaldata.client.EmtClient` encapsula las dos llamadas a EMT:
  - `GET {catalog-url}` para el catálogo de paradas GeoJSON de Datos Abiertos de Málaga.
  - `GET {arrivals-url}` para los tiempos de llegada; la URL es una plantilla configurable que
    recibe el código de parada (por ejemplo `...?stopCode={stopCode}`).
- `EmtClientConfig` crea un `RestTemplate` dedicado (`emtRestTemplate`) con timeouts de conexión y
  lectura configurables (`external-data.emt.connect-timeout-ms` y `read-timeout-ms`, 3000 ms por
  defecto) y un `ExecutorService` fijo (`emtExecutor`) acotado por `external-data.emt.max-concurrency`.
- `fetchArrivals(Collection<String>)` descarga las llegadas de varias paradas en paralelo sobre ese
  ejecutor, limitando la carga concurrente contra el proveedor.
- Nueva configuración en `application.yml`: `connect-timeout-ms`, `read-timeout-ms` y plantilla de
  llegadas con `{stopCode}`, más variables de entorno `EMT_CONNECT_TIMEOUT_MS` y `EMT_READ_TIMEOUT_MS`.
- `EmtClientException` envuelve fallos HTTP, de comunicación y de JSON inválido para que la ingesta
  conserve la última copia válida.

### 4.2 Parseo tolerante y validación

- **Catálogo:** recorre `features[].properties`, acepta `codParada`/`codigo`/`stopCode`/`id`,
  `nombreParada`/`nombre`/`name`, `lat`/`latitude`/`y` y `lon`/`lng`/`longitude`/`x`, con respaldo en
  `geometry.coordinates` (`[lon, lat]`). Deduplica por `stopCode` y agrega las líneas de
  `lineas`, `nombreLinea` y `codLinea` (array, número o texto separado por comas o punto y coma).
- **Llegadas:** acepta la raíz como array o envuelta en `arrivals`, `llegadas`, `estimaciones`,
  `data`, `datos`, `items` o `results`. Normaliza `linea`/`codLinea`/`line`, `destino`/`destination` y
  `minutos`/`tiempo`/`espera`/`minutes` (número o texto tipo `"7 min"`). Descarta elementos sin línea
  o sin minutos y devuelve lista vacía si no reconoce el formato.
- **Validación:** se descartan paradas sin código, sin nombre o con coordenadas fuera de Málaga
  (latitud 36.5–36.9, longitud -4.7–-4.2). Las marcas temporales se generan con `Clock` en UTC.
- **Contrato real pendiente:** el endpoint de llegadas de EMT no está documentado públicamente. La URL
  se deja como plantilla configurable y el Javadoc del cliente recuerda que debe validarse con el
  contrato real; los fixtures son propios y no reproducen una respuesta oficial.

### 4.3 Fixtures y pruebas

- Fixtures en `src/test/resources/fixtures/emt/`: `catalogo-valido.json` (con parada duplicada),
  `catalogo-incompleto.json`, `catalogo-fuera-malaga.json`, `llegadas-valida.json` y
  `llegadas-formato-inesperado.json`.
- `EmtClientTest` con `MockRestServiceServer` cubre: catálogo válido con deduplicación y agregación
  de líneas, catálogo incompleto que descarta registros inválidos, coordenadas fuera de Málaga,
  catálogo con formato inesperado, llegadas en varias formas de JSON y llegadas con formato no
  reconocido.

## Resultado de los tests

```
[INFO] Tests run: 17, Failures: 0, Errors: 0, Skipped: 5
[INFO] BUILD SUCCESS
```

Los 5 tests omitidos son las pruebas de persistencia con Testcontainers, que se saltan limpiamente sin Docker.

## Siguiente paso

Tarea 5: servicios de ingesta programada y conservación ante fallos.
