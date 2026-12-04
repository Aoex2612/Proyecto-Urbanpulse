# 013 — Tarea 05: paginación opcional en `/api/v2/incidents/search`

## Objetivo

Añadir `page`/`size` opcionales a la búsqueda multicriterio, devolviendo el mismo contrato de paginación que el listado principal sin romper el comportamiento histórico sin parámetros (RF-10, RF-11, RNF-4 y RNF-6, ADR-12).

## Archivos modificados

- `Backend/src/main/java/org/bulbaseros/controller/v2/IncidentControllerV2.java`: `search(...)` acepta `page` y `size` opcionales y devuelve `ResponseEntity<?>`. Sin parámetros sigue delegando en la sobrecarga que devuelve `List<IncidentResponseV2>`; con cualquiera de ellos delega en la nueva sobrecarga paginada.
- `Backend/src/main/java/org/bulbaseros/service/IncidentService.java`:
  - Nueva sobrecarga `searchIncidentsV2(..., page, size)` que reutiliza `buildStablePageable` (base 0, tamaño 1–100, orden `createdAt DESC, id DESC`) y `toPageResponse` con asignaciones precargadas por lote.
  - Helper `buildSearchCriteria(...)` extraído de la búsqueda completa: resuelve el UUID de departamento con las mismas reglas RBAC y devuelve `null` si el departamento no existe (C-4). Ambas sobrecargas lo comparten.
- `Backend/src/test/java/org/bulbaseros/controller/v2/IncidentControllerV2Test.java`: tests de contrato HTTP para búsqueda paginada (metadatos `PageResponse`) y `size=0` con 400 estructurado.
- `Backend/src/test/java/org/bulbaseros/service/IncidentServiceTest.java`: tests de orden estable y total correcto (capturando el `Pageable`), página fuera de rango, parámetros inválidos y departamento inexistente en modalidad paginada.

## Decisiones

- La paginación es aditiva: si no se envían `page` ni `size`, la respuesta sigue siendo la lista completa, igual que en la tarea 04 (D1/ADR-12).
- Se reutiliza `buildStablePageable` en lugar de duplicar la validación, garantizando que `/incidents` y `/incidents/search` tengan exactamente los mismos límites y orden.
- El caso C-4 (UUID de departamento inexistente) en modalidad paginada devuelve `content` vacío con los metadatos de la petición (`page`, `size`) en lugar de una lista vacía, manteniendo la forma del contrato.
- La resolución de departamento se extrajo a un helper para que la búsqueda completa y la paginada no puedan divergir en las reglas de acceso.

## Verificación

Comando ejecutado:

```powershell
cd Backend
mvn -q "-Dtest=IncidentControllerV2Test,IncidentServiceTest,IncidentMapperV2Test,IncidentMapMapperV2Test,IncidentMapResponseV2Test" test
```

Resultado: 90 tests en verde (0 errores, 0 fallos): `IncidentControllerV2Test` 16, `IncidentServiceTest` 54, `IncidentMapperV2Test` 4, `IncidentMapMapperV2Test` 13 e `IncidentMapResponseV2Test` 3.

## Problemas encontrados

- Durante la edición del servicio, una sobrecarga no coincidió por una diferencia de indentación (16 espacios en la continuación de la llamada a `buildFilterCriteria`, no 17). Se corrigió la edición usando la indentación real del fichero.
- Los tests existentes de búsqueda sin paginación siguen pasando porque el controlador conserva la llamada a la sobrecarga de 10 argumentos cuando no hay `page`/`size`.
- No se ha ejecutado aún la validación de criterios de aceptación de la spec: queda reservada a la fase `sdd-validate`.
