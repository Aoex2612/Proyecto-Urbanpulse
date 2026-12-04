# 013 — Tarea 06: servicio frontend y adaptador de paginación

## Objetivo

Dotar al cliente de un acceso al DTO ligero del mapa y de un adaptador que siempre entregue el contrato canónico de paginación, eligiendo el endpoint según haya filtros y sin romper los consumidores existentes (RF-7 a RF-11, RNF-4).

## Archivos modificados

- `frontend/src/services/incidentService.js`:
  - `getMapIncidents()`: GET a `/api/v2/incidents/map`, sin transformación adicional.
  - `normalizeIncidentPage(data, requestedPage, requestedSize)`: acepta un `PageResponse` o una lista legacy y siempre devuelve `{ content, totalElements, totalPages, page, size }`.
  - `getIncidentsPage(params)`: separa `page`/`size` del resto de criterios; omite valores `undefined`, `null` y `''`; consulta `/incidents` si no hay filtros y `/incidents/search` si los hay; normaliza la respuesta.
  - Nuevas funciones exportadas también en el objeto `incidentService` por defecto.
- `frontend/src/services/incidentService.test.js`: 20 tests, incluyendo endpoint ligero, selección de endpoint, envío de `start`/`end` y demás filtros, omisión de filtros vacíos, normalización de lista y de página, valores por defecto y compatibilidad de `getAllIncidents`/`searchIncidents`.

## Decisiones

- Se conservan `getAllIncidents()` y `searchIncidents()` intactos: la feature es aditiva y otros componentes siguen consumiendo la lista completa.
- La decisión de endpoint se toma en el cliente exclusivamente por la presencia de filtros con valor; `false` (`unassignedDepartment`) cuenta como filtro explícito, pero `''`, `null` y `undefined` no.
- Los parámetros se pasan mediante la opción `params` de axios, que se encarga de serializar y codificar la query; no se construye ni se analiza la cadena de consulta a mano.
- Una lista legacy se interpreta como una única página: `totalElements` es su longitud, `totalPages` es 1 si hay elementos y 0 si está vacía, y `size` respeta el solicitado si se indicó.

## Verificación

Comandos ejecutados:

```powershell
cd frontend
npm ci
npm test -- --run src/services/incidentService.test.js
npm run lint
```

Resultado: 20 tests en verde y ESLint sin incidencias. Se instalaron las dependencias porque `node_modules` no estaba presente en el entorno.

## Problemas encontrados

- `npm test` falló inicialmente con «vitest no se reconoce como comando» por la ausencia de `node_modules`; se resolvió con `npm ci` usando el `package-lock.json` existente.
- `npm audit` reporta 6 vulnerabilidades (3 moderadas y 3 altas) en dependencias ya bloqueadas en el repositorio; no se han modificado versiones porque quedan fuera del alcance de esta tarea.
- No se ha ejecutado aún la validación de criterios de aceptación de la spec: queda reservada a la fase `sdd-validate`.

### Modern Web Guidance

- Se revisó la guía `js`, en particular la sección de construcción y análisis de query strings con `URLSearchParams`. No se aplicó directamente porque el adaptador delega la serialización en la opción `params` de axios, sin manipular ni analizar cadenas de consulta manualmente; se evitó así introducir una capa de codificación duplicada.
