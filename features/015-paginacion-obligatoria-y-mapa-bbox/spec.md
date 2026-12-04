# Spec 015 — Paginación obligatoria en servicios REST masivos y mapa por área visible (Bounding Box)

**Estado:** Pendiente de aprobación

**Origen:** Issue #105 ([Feature]: Paginación obligatoria en servicios REST masivos y mapa por área visible (Bounding Box)) y documento de diseño `docs/SWDD/DD-013-evolucion-arquitectonica-requisitos-finalizacion.md` (`RF-6`, `O6`).

## Contexto y objetivo

La entrega anterior (`013-listados-paginados`) introdujo paginación opcional en `/api/v2/incidents` y `/api/v2/incidents/search`, además de un DTO ligero en `/api/v2/incidents/map`. Sin embargo, las llamadas sin parámetros siguen devolviendo listados completos sin límite, endpoints como notificaciones o comentarios no están paginados y el mapa continúa descargando todas las incidencias activas de golpe.

Esta especificación establece la **paginación obligatoria por defecto** en todos los endpoints REST de lectura masiva existentes y adapta la consulta del mapa para filtrar por **área visible (*Bounding Box*) + paginación**, manteniendo la experiencia cartográfica mediante agrupación visual (*clustering*) y control de peticiones (*debounce*).

## Usuarios / actores

- **Ciudadano autenticado:** consulta el mapa de incidencias y sus notificaciones con tiempos de respuesta acotados y sin pérdida de incidencias en la zona visible.
- **Operador y técnico:** inspeccionan el mapa y los listados de incidencias y comentarios navegando por páginas sin descargar el catálogo completo.
- **Consumidores del API REST:** reciben siempre respuestas paginadas con metadatos estándar (`content`, `page`, `size`, `totalElements`, `totalPages`) en los endpoints de lectura masiva.

## Historias de usuario

- **H1:** Como operador o ciudadano, quiero que todos los listados masivos devuelvan respuestas paginadas por defecto aunque no indique parámetros, para evitar sobrecargas de red y memoria.
- **H2:** Como usuario del mapa, quiero que solo se carguen las incidencias de la zona que estoy mirando en pantalla, para que el mapa sea ágil sin ocultar incidencias de esa área.
- **H3:** Como consumidor del API, quiero recibir errores claros cuando envíe parámetros de paginación o de área visible inválidos.

## Requisitos funcionales (criterios de aceptación en EARS)

### Paginación por defecto en listados masivos (H1, H3)

- RF-1: CUANDO un cliente solicite `GET /api/v2/incidents`, `GET /api/v2/incidents/search`, `GET /api/v2/notifications` o `GET /api/v2/incidents/{uuid}/comments` sin indicar `page` ni `size`, EL SISTEMA aplicará paginación por defecto (`page = 0`, `size = 20`) y devolverá la respuesta paginada estándar.
- RF-2: CUANDO un cliente indique `page` y/o `size` válidos en cualquiera de los endpoints anteriores, EL SISTEMA devolverá la página solicitada junto con `totalElements`, `totalPages`, `page` y `size`.
- RF-3: SI el parámetro `page` es negativo o `size` no está comprendido entre 1 y 100, ENTONCES EL SISTEMA rechazará la petición con un error de validación comprensible (HTTP 400) sin aplicar valores silenciosos.
- RF-4: SI la página solicitada está fuera del rango disponible, ENTONCES EL SISTEMA devolverá una página vacía con los metadatos de paginación coherentes.

### Mapa por área visible (*Bounding Box*) + paginación (H2, H3)

- RF-5: CUANDO un cliente solicite `GET /api/v2/incidents/map`, EL SISTEMA exigirá las coordenadas del área visible (`minLat`, `maxLat`, `minLng`, `maxLng`) y devolverá una respuesta paginada con el DTO ligero de mapa.
- RF-6: SI falta cualquiera de las coordenadas del área visible en `GET /api/v2/incidents/map`, ENTONCES EL SISTEMA rechazará la petición con un error de validación (HTTP 400).
- RF-7: SI las coordenadas del área visible son inválidas (`minLat > maxLat`, `minLng > maxLng`, latitud fuera de `[-90, 90]` o longitud fuera de `[-180, 180]`), ENTONCES EL SISTEMA rechazará la petición con un error de validación (HTTP 400).
- RF-8: CUANDO se consulte `GET /api/v2/incidents/map` sin indicar `page` ni `size`, EL SISTEMA aplicará paginación por defecto (`page = 0`, `size = 100`).
- RF-9: EL SISTEMA filtrará las incidencias activas cuyas coordenadas estén dentro del área visible (`minLat <= lat <= maxLat` y `minLng <= lng <= maxLng`) manteniendo la omisión de incidencias sin coordenadas válidas y sin exponer datos personales.

### Frontend del mapa (H2)

- RF-10: CUANDO el usuario cargue, desplace o amplíe el mapa, EL SISTEMA enviará las coordenadas del área visible actual al endpoint del mapa aplicando un retardo de control (*debounce*) para evitar peticiones redundantes.
- RF-11: EL SISTEMA agrupará visualmente los marcadores cercanos (*clustering*) en el mapa para mantener la legibilidad ante altas densidades de incidencias en la zona visible.

## Requisitos no funcionales

- NFR-1: Las consultas geográficas por *Bounding Box* deben apoyarse en un índice geográfico en PostgreSQL para evitar escaneos completos de tabla.
- NFR-2: Ningún endpoint REST de lectura masiva incluido en esta spec podrá devolver una lista sin límite de elementos.

## Fuera de alcance

- Nuevos endpoints de lectura masiva aún no implementados en el Core (reportes unificados, eventos de auditoría de microservicios y datos externos), que deberán nacer paginados en sus respectivas features.
- Soporte para áreas que crucen el antimeridiano (`minLng > maxLng`).
- Paginación de catálogos pequeños o configuraciones estáticas (p. ej. lista de departamentos o categorías).
