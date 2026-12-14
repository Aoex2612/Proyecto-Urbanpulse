# Spec 020 — Unificación de reportes ciudadanos en incidencias normalizadas con trazabilidad
**Estado:** propuesta

## Contexto y objetivo
Actualmente, cuando el motor de detección de duplicados identifica una incidencia repetida, únicamente permite marcarla como rechazada (`REJECTED`). Esto provoca la pérdida de evidencias (fotografías y descripciones adicionales), oculta el número real de ciudadanos afectados e impide que quienes reportaron un suceso ya registrado puedan seguir su progreso o recibir notificaciones de resolución.

Esta funcionalidad separa conceptualmente el **reporte ciudadano** de la **incidencia normalizada** para unificar múltiples reportes de un mismo suceso en una única incidencia consolidada, conservando la trazabilidad completa, las evidencias aportadas y el seguimiento individual para todos los reportantes sin comprometer su privacidad.

## Usuarios / actores
- **Ciudadano:** Envía reportes de incidencias urbanas, consulta el estado de sus reportes en *"Mis incidencias"* y recibe notificaciones sobre su evolución.
- **Operador:** Revisa las incidencias normalizadas y sus reportes vinculados, confirma o corrige unificaciones automáticas y gestiona el ciclo de vida de la incidencia consolidada.

## Historias de usuario
- H1: Como ciudadano, quiero que mi reporte se vincule a la incidencia real aunque otra persona la haya reportado antes, para poder seguir su estado y recibir notificaciones cuando se resuelva.
- H2: Como operador, quiero ver todos los reportes ciudadanos agrupados en una única incidencia normalizada junto con su contador total, para evaluar la magnitud real del problema y revisar sus evidencias sin perder información.
- H3: Como operador, quiero poder revisar y corregir una unificación automática si dos reportes no corresponden al mismo suceso, para mantener la precisión de las incidencias.

## Requisitos funcionales (criterios de aceptación en EARS)
### Registro y unificación automática de reportes (H1, H2)
- RF-1: CUANDO un ciudadano envía un nuevo reporte, EL SISTEMA registrará el reporte con su autor, texto descriptivo, coordenadas, fecha y fotografías asociadas.
- RF-1b: CUANDO un usuario autenticado asocia un adjunto a un reporte específico (`reportId`), EL SISTEMA verificará que el usuario sea el autor de dicho reporte, salvo que posea rol `OPERATOR` o `ADMIN`; en caso contrario, EL SISTEMA rechazará la operación por falta de permisos.
- RF-2: CUANDO se registra un nuevo reporte y existe una incidencia normalizada activa (no resuelta, cerrada ni rechazada) que coincide en zona, ventana temporal y categoría, EL SISTEMA vinculará automáticamente el reporte a dicha incidencia normalizada e incrementará su contador de reportes.
- RF-3: SI no existe ninguna incidencia normalizada activa que coincida en zona, ventana temporal y categoría, ENTONCES EL SISTEMA creará una nueva incidencia normalizada identificada por su identificador público único y vinculará el reporte a ella.
- RF-4: CUANDO un reporte se unifique automáticamente con una incidencia normalizada existente, EL SISTEMA emitirá un evento de auditoría registrando la unificación.

### Revisión y gestión por parte del operador (H2, H3)
- RF-5: CUANDO un operador consulta el detalle de una incidencia normalizada, EL SISTEMA mostrará el contador total de reportes vinculados y permitirá consultar el listado paginado de dichos reportes (incluyendo autor, descripción, fecha, coordenadas y fotografías de cada uno).
- RF-6: CUANDO un operador revisa una unificación automática y determina que un reporte corresponde al mismo suceso, EL SISTEMA permitirá marcar la unificación como confirmada.
- RF-7: CUANDO un operador determina que un reporte vinculado no corresponde a esa incidencia normalizada, EL SISTEMA permitirá desvincularlo para crear una nueva incidencia normalizada independiente o vincularlo a otra incidencia activa existente, actualizando los contadores correspondientes y emitiendo el evento de auditoría.

### Seguimiento ciudadano y privacidad (H1)
- RF-8: CUANDO un ciudadano consulta *"Mis incidencias"*, EL SISTEMA mostrará todas las incidencias normalizadas en las que haya participado con al menos un reporte, reflejando el estado actual de la incidencia consolidada.
- RF-9: EL SISTEMA impedirá que un ciudadano visualice descripciones, fotografías o datos personales de reportes enviados por otros ciudadanos dentro de la misma incidencia normalizada.
- RF-10: CUANDO cambie el estado de una incidencia normalizada o se resuelva, EL SISTEMA notificará a todos los ciudadanos que tengan al menos un reporte vinculado a dicha incidencia.

## Requisitos no funcionales
- **Privacidad:** Ningún ciudadano podrá acceder a información identificativa ni a evidencias aportadas por otros reportantes a través de las vistas de seguimiento o notificaciones, ni asociar adjuntos a reportes de terceros.
- **Trazabilidad:** Toda unificación automática, confirmación o desvinculación de reportes debe quedar registrada en el sistema de auditoría. La migración de datos históricos en bases existentes debe preservar incidencias, contadores y la reasociación de adjuntos a su reporte correspondiente.
- **Rendimiento y concurrencia:** La consulta de reportes vinculados a una incidencia normalizada debe estar siempre paginada. La exclusión mutua en la unificación y desvinculación debe garantizarse a nivel de base de datos para soportar despliegues con múltiples réplicas.

## Casos límite
- **Incidencia previa cerrada, resuelta o rechazada:** Si llega un nuevo reporte que coincide en zona, ventana temporal y categoría con una incidencia que ya está resuelta, cerrada o rechazada, no se unificará con ella; se creará una nueva incidencia normalizada.
- **Mismo ciudadano reportando dos veces:** Si un mismo ciudadano envía un segundo reporte sobre el mismo suceso, se registrará como un nuevo reporte vinculado a la incidencia normalizada; las notificaciones de cambio de estado deberán evitar duplicados por usuario para una misma incidencia.
- **Último reporte desvinculado:** No se debe permitir dejar una incidencia normalizada activa sin ningún reporte vinculado (si se desvincula el único reporte, este pasa a una nueva incidencia o se gestiona el cierre de la original), protegiendo la operación frente a desvinculaciones concurrentes.
- **Concurrencia:** Si dos ciudadanos reportan el mismo suceso simultáneamente (incluso en distintas réplicas del backend), ambos reportes deben quedar vinculados a la misma incidencia normalizada sin perder ningún reporte ni desajustar el contador total.

## Fuera de alcance
_Lo que esta feature NO incluye, para evitar que crezca. Si algo se difiere, enlaza a dónde (roadmap/backlog)._
- Fusión manual arbitraria de dos incidencias normalizadas ya existentes con múltiples reportes cada una (si se requiere, se abordará en una iteración posterior).
- Modificación de los umbrales de distancia o ventana temporal del motor de detección de duplicados (se mantienen los criterios configurados actualmente).
- Visualización pública en el mapa de los reportes individuales (el mapa sigue mostrando únicamente incidencias normalizadas).

## Criterios de aceptación

_Condiciones verificables que deben cumplirse para dar la feature por terminada. Redacta cada una de forma que se pueda comprobar con un sí/no. Marca `[x]` al cumplirse._

- [ ] Al enviar un reporte que coincide en zona, ventana temporal y categoría con una incidencia activa, se vincula automáticamente a ella y se incrementa su contador de reportes.
- [ ] Al enviar un reporte que coincide con una incidencia resuelta, cerrada o rechazada, se crea una nueva incidencia normalizada independiente.
- [ ] El operador puede ver el contador total y el listado paginado de reportes vinculados con sus evidencias y autores.
- [ ] El operador puede confirmar una unificación o desvincular un reporte erróneamente unificado.
- [ ] Todos los ciudadanos con reportes vinculados ven la incidencia en *"Mis incidencias"* y reciben notificaciones de cambio de estado, sin ver datos ni evidencias de otros reportantes.
- [ ] Las operaciones de unificación y desvinculación emiten el correspondiente evento de auditoría.
- [ ] Todos los RF con test en verde + demo manual del flujo principal.

## Dudas abiertas
- Ninguna; los criterios de unificación automática con revisión de operador, tratamiento de incidencias cerradas/rechazadas y privacidad ciudadana han sido aclarados.
