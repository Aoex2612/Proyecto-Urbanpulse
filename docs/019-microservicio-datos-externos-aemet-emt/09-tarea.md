# 019 — Tarea 9: Servicio y endpoint de contexto externo en el Backend

_Registro de lo implementado para la Tarea 9 (subtareas 9.1 a 9.5). La subtarea 9.6 (validación) queda reservada para `sdd-validate`._

## Estado

- **Rama:** `feature019/MicroservicioDatosExternos_AEMET-EMT`
- **Subtareas:** 9.1 a 9.5 completadas; 9.6 pendiente.
- **Tests:** `cd Backend && mvn -B test` → **BUILD SUCCESS** (794 tests, 0 fallos, 0 errores, 1 omitido).

## Cambios realizados

### 9.1 `ExternalContextQueryService`

Nuevo `org.bulbaseros.service.ExternalContextQueryService`:

- Carga la incidencia mediante `IncidentService.getIncidentByPublicId`, reutilizando las mismas comprobaciones de acceso y existencia que `GET /api/v2/incidents/{id}`.
- Valida las coordenadas con `MalagaOpenDataService.isWithinMalagaBounds` (mismo criterio que el resto del proyecto). Sin coordenadas o fuera de Málaga devuelve contexto vacío sin consultar fuentes externas.
- Consulta `ExternalDataClient.fetchContext(lat, lon, 1000)` (radio por defecto de 1 km, RF-5).
- Resuelve barrio/distrito bajo demanda con `MalagaOpenDataService.resolveLocation`.
- Compone `IncidentExternalContextResponse` y degrada a `weather = null` y `emt` vacío ante fallos de las fuentes externas (RF-10).

### 9.2 Endpoint en `IncidentControllerV2`

- Nuevo `GET /api/v2/incidents/{id}/external-context` que delega en `ExternalContextQueryService`.
- La ruta hereda la regla `authenticated()` de `/api/v2/incidents/**` y la existencia de la incidencia se comprueba en el servicio reutilizado, por lo que no se duplica lógica de permisos.
- Incidencia inexistente → HTTP 404 vía `IncidentNotFoundException`.

### 9.3 `ExternalContextService` con fuente AEMET

- La captura meteorológica de creación ahora delega en `ExternalDataClient` (microservicio, fuente `AEMET`) en lugar de llamar directamente a Open-Meteo.
- Se mantiene la ingesta de tráfico con `RestTemplate`, la persistencia en `external_observations` / `incident_contexts` y el fallback silencioso.
- Si el microservicio no responde, `ExternalDataClient` devuelve `Optional.empty()` y solo se persisten las observaciones disponibles (tráfico), sin bloquear la creación de la incidencia.
- Se eliminaron la URL, el parseo JSON y el setter de Open-Meteo que quedaban sin uso.

### 9.4 Mappers

Nuevo `org.bulbaseros.mappers.ExternalContextMapper`:

- `toObservations(WeatherSnapshot)`: genera `TEMPERATURE`, `PRECIPITATION` y `WIND_SPEED` con `source = "AEMET"`, valor numérico, texto con unidades y `observedAt` en UTC. Omite métricas nulas.
- `toResponse(ExternalContextResponse, ReverseGeocodeResponse)`: compone el DTO final, normaliza el bloque EMT a lista vacía y deja distrito/barrio nulos si no se resuelven.

Nuevo DTO `org.bulbaseros.dto.external.IncidentExternalContextResponse` con `weather`, `emt`, `district` y `neighborhood` (Lombok).

### 9.5 Pruebas

- `ExternalContextQueryServiceTest`: composición con territorio, degradación a bloques vacíos, coordenadas ausentes y propagación de incidencia inexistente.
- `IncidentControllerV2Test`: `GET /{id}/external-context` con datos, sin datos, incidencia inexistente (404) y petición sin autenticación (401).
- `ExternalContextServiceTest` actualizado: meteorología AEMET persistida con 3 métricas, fallback silencioso si el microservicio no responde, conservación de tráfico, circuito abierto sin llamadas de red, incidencia sin coordenadas y recuperación de contexto.

## Resultado de los tests

```
[INFO] Tests run: 794, Failures: 0, Errors: 0, Skipped: 1
[INFO] BUILD SUCCESS
```

El test omitido es la prueba de integración que requiere PostgreSQL, que se salta limpiamente sin la base de datos levantada.

## Siguiente paso

Tarea 10: frontend del contexto externo (`getIncidentExternalContext`, `ExternalContextCard`, integración en el detalle) y cierre de CI/documentación.
