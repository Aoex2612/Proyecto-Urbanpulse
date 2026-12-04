# ADR-14: Filtrado del mapa sobre el contrato ligero

* Estado: aceptado
* Fecha: 2026-11-28
* Decisiones relacionadas: ADR-03 (desacoplamiento DTOs/mappers), ADR-12 (contrato de lectura aditivo), ADR-13 (representacion compacta del mapa), Spec 013 (lectura paginada y respuesta ligera de incidencias)

## Contexto

La validacion final de la Spec 013 detecto que la carga inicial del mapa usaba `GET /api/v2/incidents/map` con el DTO ligero, pero la ruta filtrada (`MapPage.jsx`, lineas 218-220) llamaba a `incidentService.searchIncidents(...)` contra `/api/v2/incidents/search`. Esa respuesta contiene descripcion, correo del ciudadano, activos urbanos, contexto urbano y asignaciones activas, por lo que RF-2 y NFR-3 quedaban incumplidos en cuanto el usuario aplicaba cualquier filtro. La suite estaba en verde porque los tests de `MapPage` solo cubrian la carga inicial.

La spec exige filtros multicriterio en el mapa (texto, categoria, distrito, estado, prioridad y departamento) y, al mismo tiempo, prohibe que la respuesta destinada al mapa incluya datos personales o colecciones desglosadas. La compactacion de ADR-13 reduce el payload de `/map`, pero no puede aplicarse al DTO completo de `/search` sin romper el contrato retrocompatible de ADR-12.

## Opciones consideradas

* **Opcion 1: mantener `/search` y limpiar la respuesta en el cliente.** No transmite PII a la interfaz, pero el correo y la descripcion siguen viajando por la red y se mantienen en memoria; incumple el espiritu de RF-2/NFR-3.
* **Opcion 2: filtrar en el navegador el array ya cargado por `/map`.** No anade endpoints, pero el DTO ligero no trae descripcion, distrito ni asignaciones, por lo que texto, distrito y departamento no se pueden resolver con el mismo criterio que `/search`.
* **Opcion 3: ampliar `/map` con los filtros de `/search` y devolver siempre `IncidentMapResponseV2`.** El servidor aplica los criterios y el RBAC existentes y serializa unicamente los siete campos ligeros compactados por ADR-13.
* **Opcion 4: crear un endpoint nuevo `/map/search`.** Equivalente en comportamiento a la Opcion 3, pero duplica rutas y documentacion para un contrato identico.

## Decision tomada

Optamos por la **Opcion 3**: `GET /api/v2/incidents/map` acepta los mismos parametros opcionales que `/search` (`text`, `category`, `start`, `end`, `status`, `district`, `priority`, `departmentId` y `unassignedDepartment`) y devuelve siempre `List<IncidentMapResponseV2>`, con la representacion compacta de ADR-13. El servicio reutiliza `buildSearchCriteria` y `IncidentSpecifications.build(criteria)`, anade la restriccion de estados no finales y mapea con `IncidentMapMapperV2`, que no resuelve relaciones. Sin filtros se conserva la consulta actual `findByStatusNotIn`.

`MapPage` sustituye `searchIncidents(...)` por `getMapIncidents(filtros)` y aplica `adaptMapIncident` tanto a la carga inicial como a la filtrada. El servicio frontend omite parametros vacios y solo envia el objeto `params` cuando hay filtros, de modo que la peticion inicial no cambia.

### Razón / Por qué se tomó la decisión

* **RF-2 y NFR-3 se cumplen de forma estructural:** el DTO de mapa no tiene campos para `citizenEmail`, `description`, `urbanAssets`, `urbanContext` ni `activeAssignments`, con independencia de la ruta utilizada.
* **Coherencia de filtros:** se reutilizan las especificaciones y el control RBAC de `/search`, incluido el tratamiento de departamentos inexistentes y la ignorancia silenciosa de filtros internos para ciudadanos.
* **Retrocompatibilidad:** `/search` y `/incidents` no se modifican; `/map` solo anade parametros opcionales y mantiene su forma de respuesta.
* **Coste acotado:** no se crea un nuevo endpoint ni un nuevo DTO; se reutilizan el mapper ligero y el decodificador del frontend ya probados en ADR-13.

## Consecuencias

* **Positivo:** la ruta filtrada del mapa deja de descargar el listado completo y expone cero datos personales; se puede certificar con pruebas de contrato en backend y de interfaz en frontend.
* **Positivo:** el comportamiento de los filtros del mapa coincide con el del panel de operador y con las reglas de acceso ya aprobadas.
* **Negativo:** el estado `CLOSED`/`REJECTED` sigue excluido del mapa aunque se solicite explicitamente como filtro; es coherente con la definicion de mapa de incidencias activas de la spec.
* **Neutral:** la barra de filtros mantiene el debounce de 300 ms y el indicador de carga; ahora ambas peticiones (inicial y filtrada) comparten adaptador y contrato.
* **Riesgo:** un consumidor externo que enviase parametros desconocidos a `/map` seguira recibiendo la lista completa; se mitiga documentando los parametros aceptados en el controlador y en `plan.md`.
