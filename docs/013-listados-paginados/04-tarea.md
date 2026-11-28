# 013 — Tarea 04: paginación opcional en `/api/v2/incidents`

## Objetivo

Permitir que el listado principal de incidencias devuelva una página acotada cuando se envían `page`/`size`, manteniendo el contrato histórico (lista completa sin límite) cuando no se envían parámetros (RF-6 a RF-9, RNF-4 y RNF-6, ADR-12).

## Archivos modificados

- `Backend/src/main/java/org/bulbaseros/repository/IncidenciaRepository.java`: nueva sobrecarga `findByStatusNotIn(Collection<EstadoIncidencia>, Pageable)` con documentación del orden estable requerido.
- `Backend/src/main/java/org/bulbaseros/controller/v2/IncidentControllerV2.java`: `getActiveIncidents(page, size)` acepta ambos parámetros opcionales; sin ellos devuelve la lista legacy y con cualquiera de ellos delega en la variante paginada. Devuelve `ResponseEntity<?>`.
- `Backend/src/main/java/org/bulbaseros/service/IncidentService.java`:
  - `getActiveIncidentsV2(Integer page, Integer size)` consulta la nueva sobrecarga del repositorio y mapea con las asignaciones precargadas por lote.
  - Helper `buildStablePageable(page, size)`: valores por defecto `page=0`, `size=10`, validación `page >= 0` y `size` en `[1, 100]` con `ResponseStatusException(HttpStatus.BAD_REQUEST)`, orden `createdAt DESC, id DESC`.
- `Backend/src/test/java/org/bulbaseros/controller/v2/IncidentControllerV2Test.java`: tests de contrato HTTP para página válida (`PageResponse` con metadatos), `size=0` y `page=-1` (400 con `ErrorResponse`).
- `Backend/src/test/java/org/bulbaseros/service/IncidentServiceTest.java`: tests de servicio para orden estable (capturando el `Pageable`), página fuera de rango con metadatos coherentes y parámetros inválidos.

## Decisiones

- La paginación es **aditiva**: si no se envía ningún parámetro no se acota la respuesta, preservando la retrocompatibilidad estricta acordada en D1/ADR-12.
- Si se envía solo `page`, `size` por defecto es 10; si se envía solo `size`, `page` por defecto es 0. Así se evita una página por defecto de tamaño descontrolado.
- `size` se limita a 100 para impedir respuestas desproporcionadas; valores fuera de rango se rechazan con 400 antes de consultar la BD.
- Se usa `ResponseStatusException` para que el `@ControllerAdvice` existente produzca el `ErrorResponse` estructurado (`status`, `error`, `message`, `path`).
- El orden por `createdAt DESC, id DESC` garantiza estabilidad entre páginas cuando hay incidencias con la misma fecha (NFR-6 / H3).

## Verificación

Comando ejecutado:

```powershell
cd Backend
mvn -q "-Dtest=IncidentControllerV2Test,IncidentServiceTest,IncidentMapperV2Test,IncidentMapMapperV2Test,IncidentMapResponseV2Test" test
```

Resultado: 84 tests en verde (0 errores, 0 fallos): `IncidentControllerV2Test` 14, `IncidentServiceTest` 50, `IncidentMapperV2Test` 4, `IncidentMapMapperV2Test` 13 e `IncidentMapResponseV2Test` 3.

## Problemas encontrados

- El test de `size` inválido esperaba `$.error == "Bad Request"`, pero el manejador global de errores serializa el campo como `"400 BAD_REQUEST"`. Se ajustó la aserción al formato real del `ErrorResponse` del proyecto.
- No se ha ejecutado aún la validación de criterios de aceptación de la spec: queda reservada a la fase `sdd-validate`.
