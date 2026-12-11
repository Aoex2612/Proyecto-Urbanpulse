# 019 — Tarea 6: Política de frescura y servicio de contexto geoespacial

_Registro de lo implementado para la Tarea 6 (subtareas 6.1 a 6.4). La subtarea 6.5 (validación) queda reservada para `sdd-validate`._

## Estado

- **Rama:** `feature019/MicroservicioDatosExternos_AEMET-EMT`
- **Subtareas:** 6.1 a 6.4 completadas; 6.5 pendiente.
- **Tests:** `cd external-data-service && mvn -B test` → **BUILD SUCCESS** (35 tests, 0 fallos, 0 errores, 5 omitidos por no haber Docker disponible).

## Cambios realizados

### 6.1 `EmtFreshnessPolicy`

- `org.bulbaseros.externaldata.service.EmtFreshnessPolicy` con `Clock` inyectable y antigüedad
  máxima configurable mediante `external-data.emt.max-age-ms` (5 minutos por defecto).
- Un dato es fresco solo si `observedAt` es estrictamente posterior a `now - maxAge`; en el
  límite exacto de 5 minutos se considera caducado. Un `observedAt` nulo también es caducado.
- Se ofrecen `isFresh(observedAt)` (usa el reloj inyectado) e `isFresh(observedAt, now)` para
  pruebas deterministas.

### 6.2 `ContextService`

- `org.bulbaseros.externaldata.service.ContextService#getContext(latitude, longitude, radiusMeters)`.
- Obtiene la última predicción de AEMET del municipio configurado
  (`external-data.aemet.municipio`) sin aplicar caducidad (RF-9).
- Valida coordenadas dentro de Málaga (lat 36.5–36.9, lon -4.7–-4.2). Si son inválidas o quedan
  fuera, devuelve bloques vacíos sin error.
- Filtra paradas con `EmtStopRepository.findByLocationNear` usando el radio indicado o el de por
  defecto (`external-data.context.default-radius-meters`, 1 km, RF-5/RF-6).
- Calcula `distanceMeters` con la fórmula de Haversine (helper estático) y ordena las paradas por
  distancia ascendente.
- Para cada parada descarta las llegadas caducadas con `EmtFreshnessPolicy`; solo incluye paradas
  con al menos una llegada fresca. Si ninguna parada conserva llegadas frescas, el bloque EMT queda
  vacío (RF-8).

### 6.3 DTOs y mappers

- DTOs en `org.bulbaseros.externaldata.dto`: `ContextResponse`, `WeatherResponse`,
  `EmtBlockResponse`, `EmtStopResponse` y `EmtArrivalResponse`.
- `org.bulbaseros.externaldata.mapper.ContextMapper` convierte documentos de dominio a DTOs, de modo
  que ningún documento MongoDB se expone directamente.

### 6.4 Pruebas

- `EmtFreshnessPolicyTest` (4 tests): dentro de 5 minutos, límite exacto caducado, fuera de 5
  minutos y sin datos.
- `ContextServiceTest` (7 tests): radio por defecto y personalizado, orden por distancia, cálculo de
  Haversine, coordenadas fuera de Málaga, bloque EMT vacío por frescura y predicción antigua de
  AEMET servida sin caducidad.

### Configuración

- `application.yml`: nueva clave `external-data.context.default-radius-meters`
  (`CONTEXT_DEFAULT_RADIUS_METERS`, 1000). Se mantienen intactas las claves existentes.

## Resultado de los tests

```
[INFO] Tests run: 35, Failures: 0, Errors: 0, Skipped: 5
[INFO] BUILD SUCCESS
```

Los 5 tests omitidos son las pruebas de persistencia con Testcontainers, que se saltan limpiamente sin Docker.

## Siguiente paso

Tarea 7: API REST y seguridad interna del microservicio.
