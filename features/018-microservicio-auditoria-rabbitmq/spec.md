# Spec 018 — Servicio de auditoría, broker de eventos, rol AUDITOR y dashboard de auditoría
**Estado:** propuesta

## Contexto y objetivo
Actualmente la auditoría en UrbanPulse se limita a un registro básico de cambios de estado dentro del sistema principal, lo que acopla el historial operativo al flujo de trabajo diario y no permite trazabilidad completa ni un perfil dedicado de supervisión. Esta funcionalidad desacopla el registro y consulta de auditoría mediante eventos asíncronos, incorpora el nuevo rol `AUDITOR` con acceso de solo lectura e introduce un dashboard de análisis accesible únicamente para `AUDITOR` y `ADMIN`, garantizando trazabilidad por UUID de incidencia, resiliencia ante caídas y estrictas garantías de seguridad e inmutabilidad.

## Usuarios / actores
- **AUDITOR:** Supervisa la trazabilidad de las incidencias mediante el dashboard de auditoría y puede consultar incidencias en modo de solo lectura.
- **ADMIN:** Tiene el mismo acceso al dashboard de auditoría que el `AUDITOR`, además de sus permisos administrativos habituales.
- **CIUDADANO / OPERADOR / TÉCNICO:** Actores cuyas operaciones sobre incidencias generan eventos de auditoría sin acceso al dashboard ni a los registros de auditoría.

## Historias de usuario
- H1: Como `AUDITOR` quiero acceder al dashboard de auditoría y consultar incidencias en solo lectura para verificar la trazabilidad sin riesgo de alterar datos operativos.
- H2: Como `ADMIN` quiero consultar el mismo dashboard de auditoría que el `AUDITOR` para supervisar el ciclo de vida completo de las incidencias.
- H3: Como responsable del sistema quiero que cada evento clave de una incidencia quede registrado con su UUID y actor básico para reconstruir su historial completo aunque algún componente falle temporalmente.
- H4: Como responsable de seguridad quiero que los registros de auditoría sean estrictamente de solo lectura y no expongan datos confidenciales para cumplir con criterios de integridad y privacidad.

## Requisitos funcionales (criterios de aceptación en EARS)

### Registro asíncrono e inmutable de eventos (H3, H4)
- RF-1: CUANDO se crea una incidencia, EL SISTEMA emitirá un evento de auditoría que incluya el identificador único público (UUID) de la incidencia, la marca de tiempo, el tipo de evento y los datos básicos del usuario actor.
- RF-2: CUANDO cambia el estado de una incidencia, EL SISTEMA emitirá un evento de auditoría con el UUID de la incidencia, el valor anterior, el valor nuevo, la marca de tiempo y los datos básicos del usuario actor.
- RF-3: CUANDO cambia la prioridad de una incidencia, EL SISTEMA emitirá un evento de auditoría con el UUID de la incidencia, el valor anterior, el valor nuevo, la marca de tiempo y los datos básicos del usuario actor.
- RF-4: CUANDO se asigna o reasigna una incidencia a un técnico, EL SISTEMA emitirá un evento de auditoría con el UUID de la incidencia, la asignación anterior y nueva, la marca de tiempo y los datos básicos del usuario actor.
- RF-5: CUANDO se unifican reportes ciudadanos en una incidencia normalizada, EL SISTEMA emitirá un evento de auditoría con el UUID de la incidencia y el identificador de la operación de unificación, sin exponer datos personales de otros ciudadanos.
- RF-6: EL SISTEMA conservará los registros de auditoría en modo de solo lectura, impidiendo cualquier edición o borrado desde la interfaz o la API para todos los roles (incluidos `AUDITOR` y `ADMIN`).
- RF-7: EL SISTEMA evitará la creación de registros duplicados ante la recepción repetida de un mismo evento (idempotencia por identificador único de evento).

### Control de acceso y rol AUDITOR (H1, H2, H4)
- RF-8: EL SISTEMA permitirá únicamente a los roles `AUDITOR` y `ADMIN` acceder a los endpoints y a la vista del dashboard de auditoría.
- RF-9: SI un usuario con un rol distinto de `AUDITOR` o `ADMIN` intenta acceder al dashboard o a los endpoints de auditoría, ENTONCES EL SISTEMA denegará el acceso con respuesta de autorización rechazada (HTTP 403).
- RF-10: SI un usuario no autenticado intenta acceder a los endpoints de auditoría, ENTONCES EL SISTEMA denegará el acceso (HTTP 401).
- RF-11: EL SISTEMA permitirá al rol `AUDITOR` consultar el listado, el mapa y el detalle de las incidencias en modo de solo lectura.
- RF-12: SI un usuario con rol `AUDITOR` intenta crear, modificar, asignar, cambiar estado/prioridad, unificar o eliminar una incidencia, ENTONCES EL SISTEMA denegará la operación (HTTP 403).

### Dashboard y consulta de auditoría (H1, H2)
- RF-13: CUANDO un `AUDITOR` o `ADMIN` accede al dashboard de auditoría, EL SISTEMA mostrará el mismo contenido para ambos roles: total de eventos registrados y desglose de eventos por tipo.
- RF-14: CUANDO un `AUDITOR` o `ADMIN` consulta el listado de eventos, EL SISTEMA devolverá los resultados paginados por defecto y permitirá filtrar por UUID de incidencia, usuario actor, tipo de evento y rango de fechas.
- RF-15: CUANDO un `AUDITOR` o `ADMIN` selecciona una incidencia concreta, EL SISTEMA mostrará la cronología (timeline) ordenada de todos sus eventos de auditoría.

### Resiliencia ante fallos (H3)
- RF-16: MIENTRAS el módulo de auditoría no esté disponible, EL SISTEMA permitirá seguir creando y gestionando incidencias con normalidad y encolará los eventos pendientes para procesarlos cuando auditoría se recupere.
- RF-17: SI un evento de auditoría no puede procesarse por un error de formato o datos inválidos, ENTONCES EL SISTEMA aislará dicho evento para revisión sin bloquear el procesamiento del resto de eventos.
- RF-18: MIENTRAS el canal de eventos no esté disponible, EL SISTEMA no bloqueará el alta ni la gestión de incidencias y conservará los eventos pendientes para su envío posterior al restablecerse el servicio.

## Requisitos no funcionales
- **Seguridad y privacidad:** Validación de identidad sin estado y control de permisos estricto por rol en todos los endpoints de auditoría. Credenciales y secretos gestionados únicamente mediante variables de entorno. En los registros de auditoría solo se almacenan y muestran datos básicos del actor (nunca contraseñas, tokens ni datos personales confidenciales).
- **Observabilidad:** Los logs del servicio de auditoría y de la publicación/consumo de eventos se emitirán en formato estructurado JSON incluyendo el UUID de la incidencia, junto con métricas operativas consultables desde el entorno de monitorización.
- **Trazabilidad:** El UUID público de la incidencia será idéntico en el sistema principal, en los eventos en tránsito y en los registros de auditoría.
- **Idioma:** Toda la interfaz del dashboard, etiquetas y mensajes de error estarán en español.

## Casos límite
- Recepción duplicada del mismo evento por reintentos de red o reinicio del consumidor (debe descartarse de forma idempotente).
- Evento con formato corrupto o campos obligatorios ausentes (debe aislarse en cola de errores sin detener al consumidor).
- Consulta paginada con filtros sin resultados (debe devolver página vacía y total `0`, sin error).
- Acceso de un `AUDITOR` a rutas de escritura de incidencias o intento de `ADMIN` de borrar/modificar registros de auditoría (debe responder `403` o `405` según corresponda).
- Caída temporal del servicio de auditoría durante la creación o actualización masiva de incidencias (los eventos no se pierden y se procesan al recuperarse).
- Caída temporal del broker de mensajería durante operaciones sobre incidencias (las operaciones principales completan con éxito y los eventos quedan pendientes de reenvío).

## Fuera de alcance
_Lo que esta feature NO incluye en esta iteración:_
- Auditoría de eventos distintos a los 5 acordados (no se auditan por ahora subida/borrado de adjuntos, edición libre de textos ni cambios de usuarios/roles).
- Exportación de auditoría en PDF/CSV/Excel.
- Edición, borrado o purga automática de registros de auditoría.
- Notificaciones o alertas en tiempo real (WebSockets/email) ante eventos de auditoría.
- Integración de otros microservicios externos (p. ej. Datos Externos / AEMET / EMT, cubiertos en la spec 019).

## Criterios de aceptación
- [ ] Los 5 tipos de evento acordados (creación, cambio de estado, cambio de prioridad, asignación/reasignación y unificación) generan registro en auditoría con UUID y datos básicos del actor.
- [ ] Un mismo evento entregado más de una vez no produce registros duplicados.
- [ ] Un evento inválido se aísla sin bloquear la cola ni afectar al resto de eventos.
- [ ] El rol `AUDITOR` puede acceder al dashboard de auditoría y consultar incidencias en solo lectura, y recibe `403` ante cualquier operación de escritura.
- [ ] Roles distintos de `AUDITOR` y `ADMIN` reciben `403` al intentar consultar auditoría; usuarios sin autenticar reciben `401`.
- [ ] No existe ningún endpoint ni acción de interfaz que permita editar o borrar registros de auditoría.
- [ ] El dashboard muestra el mismo contenido para `AUDITOR` y `ADMIN`: total de eventos, desglose por tipo, tabla paginada filtrable (UUID, actor, tipo, fechas) y timeline por incidencia.
- [ ] La caída temporal de auditoría o del broker no impide crear ni gestionar incidencias.
- [ ] Todos los RF cuentan con tests en verde y se ha realizado una verificación manual del flujo principal.

## Dudas abiertas
- Ninguna por el momento; todos los requisitos clave han sido acordados en la entrevista previa.
