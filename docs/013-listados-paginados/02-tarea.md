# 013 — Tarea 02: endpoint ligero `/api/v2/incidents/map`

## Objetivo

Exponer un endpoint específico para la cartografía que devuelva únicamente los campos necesarios para pintar marcadores, sin datos personales del ciudadano ni colecciones derivadas (RF-1 a RF-5, RNF-3).

## Archivos modificados

- `Backend/src/main/java/org/bulbaseros/controller/v2/IncidentControllerV2.java`: nuevo `@GetMapping("/map")`, declarado antes de `@GetMapping("/{id}")`, con Javadoc y retorno `ResponseEntity<List<IncidentMapResponseV2>>`.
- `Backend/src/main/java/org/bulbaseros/service/IncidentService.java`:
  - Inyección opcional de `IncidentMapMapperV2` en el constructor principal, con fallback a `new IncidentMapMapperV2()` y actualización del constructor de 6 argumentos y de su Javadoc.
  - Nuevo `getActiveIncidentsMapV2()` con `@Transactional(readOnly = true)`: reutiliza `findByStatusNotIn(CLOSED, REJECTED)` y mapea con el mapper ligero.
- `Backend/src/test/java/org/bulbaseros/controller/v2/IncidentControllerV2Test.java`: test de contrato HTTP del nuevo endpoint.
- `Backend/src/test/java/org/bulbaseros/service/IncidentServiceTest.java`: test de servicio que verifica el uso exclusivo del mapper ligero y la no intervención de `tareasRepository`, `urbanAssetService` ni `externalContextService`.

## Decisiones

- La ruta literal `/map` se declara antes que `/{id}` para evitar ambigüedad de resolución, aunque Spring priorice los paths literales.
- El mapper se inyecta como dependencia opcional siguiendo el patrón existente de `IncidentMapperV2` y `StatusChangeMapperV2`, de modo que los tests que instancian el servicio sin él sigan funcionando.
- El endpoint no aplica filtros por rol: todos los roles reciben los mismos ocho campos, conforme a la decisión D4 de la spec. La ficha completa continúa en `GET /api/v2/incidents/{id}`.

## Verificación

Comando ejecutado:

```powershell
cd Backend
mvn -q "-Dtest=IncidentControllerV2Test,IncidentServiceTest" test
```

Resultado: `IncidentControllerV2Test` 11 tests y `IncidentServiceTest` 45 tests, **56 en verde** (0 errores, 0 fallos).

## Problemas encontrados

- El subagente asignado a esta tarea se detuvo por límite de uso del proveedor después de modificar parcialmente el controlador y el constructor del servicio. El agente principal completó el constructor de 6 argumentos, añadió el método de servicio, los tests y la documentación; no hubo cambios contradictorios ni pérdida de trabajo.
- En PowerShell, `-Dtest=A,B` debe ir entre comillas para que Maven reciba ambos selectores.
- No se ha ejecutado la validación de criterios de aceptación de la spec: queda reservada a la fase `sdd-validate`.
