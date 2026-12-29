# Spec 016 — Dashboard operativo para operadores y técnicos
**Estado:** implementado ✅

## Contexto y objetivo
Actualmente el mapa interactivo de incidencias, el panel de triaje operativo y la vista de analítica urbana funcionan en pantallas separadas, y el perfil técnico (`TECHNICIAN`) carece de acceso a indicadores generales que le permitan evaluar el estado de su carga de trabajo. Esta funcionalidad crea un **Dashboard Operativo** unificado e independiente —conviviendo con las vistas existentes— que centraliza para operadores municipales, técnicos y administradores los indicadores clave de rendimiento (KPIs), un mapa interactivo con agrupación visual por área visible, un listado paginado de solo consulta y filtros multicriterio sincronizados, dando respuesta a la issue #100 y al requisito `RF-1` (`O1`) del diseño preliminar `DD-013`.

## Usuarios / actores
- **Operador municipal (`OPERATOR`):** Monitoriza la situación operativa global de toda la ciudad, filtra incidencias por múltiples criterios (incluyendo departamento), inspecciona detalles en modo solo lectura y accede al panel de triaje cuando precisa actuar sobre una incidencia.
- **Administrador (`ADMIN`):** Dispone de las mismas capacidades de supervisión global del Dashboard Operativo que el operador municipal.
- **Técnico de mantenimiento (`TECHNICIAN`):** Supervisa exclusivamente las incidencias que tiene asignadas activamente, con sus indicadores generales, ubicación en el mapa, filtros combinables, detalle en modo solo lectura y acceso directo a sus asignaciones para gestionarlas.
- **Roles no autorizados (`CITIZEN`, `ANALYST` y cualquier otro rol fuera de la lista autorizada) y usuarios no autenticados:** Sin acceso al Dashboard Operativo ni a sus datos operativos dedicados.

## Historias de usuario
- **H1:** Como operador municipal o administrador, quiero consultar en una única vista los indicadores generales de la ciudad, el mapa interactivo y un listado paginado sincronizados con filtros multicriterio, para supervisar la carga operativa sin alternar entre pantallas.
- **H2:** Como técnico de mantenimiento, quiero acceder al Dashboard Operativo acotado exclusivamente a mis incidencias asignadas con sus indicadores generales, mapa y filtros, para priorizar mi trabajo diario sin necesitar acceso a la vista completa de Analítica.
- **H3:** Como operador o técnico, quiero inspeccionar el detalle completo de cualquier incidencia en modo solo lectura desde el mapa o el listado —incluyendo su contexto externo disponible— y saltar al Panel de Operador o a Mis Asignaciones cuando deba gestionarla, para agilizar el seguimiento operativo.

## Requisitos funcionales (criterios de aceptación en EARS)

### Acceso, navegación y control de acceso por rol (H1, H2)
- **RF-1:** EL SISTEMA habilitará el acceso a la vista independiente de Dashboard Operativo desde la navegación principal exclusivamente para usuarios autenticados con rol `OPERATOR`, `TECHNICIAN` o `ADMIN`.
- **RF-2:** SI un usuario no autenticado intenta acceder al Dashboard Operativo o consultar sus datos, ENTONCES EL SISTEMA redirigirá la interfaz a la pantalla de inicio de sesión y rechazará las consultas por falta de autenticación.
- **RF-3:** SI un usuario autenticado con un rol distinto de `OPERATOR`, `TECHNICIAN` o `ADMIN` (como `CITIZEN`, `ANALYST` o cualquier otro rol fuera de la lista autorizada) intenta acceder al Dashboard Operativo o consultar sus datos, ENTONCES EL SISTEMA denegará el acceso mostrando un aviso de acceso restringido.
- **RF-4:** EL SISTEMA mantendrá denegado el acceso del rol `TECHNICIAN` a la vista completa de Analítica, otorgándole únicamente permiso de lectura sobre los indicadores generales operativos del Dashboard Operativo.
- **RF-5:** MIENTRAS el usuario autenticado tenga rol `TECHNICIAN`, EL SISTEMA restringirá de forma obligatoria los indicadores generales, el mapa, el listado paginado y el detalle operativo del Dashboard Operativo exclusivamente a las incidencias con asignación técnica activa para dicho usuario.
- **RF-6:** SI un usuario con rol `TECHNICIAN` intenta consultar el detalle operativo de una incidencia sin asignación técnica activa para dicho usuario, ENTONCES EL SISTEMA denegará el acceso.
- **RF-7:** MIENTRAS el usuario autenticado tenga rol `TECHNICIAN`, EL SISTEMA mostrará activo el indicador de ámbito *"Mis asignadas"* sin permitir desactivarlo.
- **RF-8:** MIENTRAS el usuario autenticado tenga rol `OPERATOR` o `ADMIN`, EL SISTEMA ocultará el indicador de ámbito *"Mis asignadas"*.
- **RF-9:** MIENTRAS el usuario autenticado tenga rol `OPERATOR` o `ADMIN`, EL SISTEMA aplicará por defecto el ámbito completo de incidencias de la ciudad.

### Indicadores generales operativos / KPIs (H1, H2)
- **RF-10:** CUANDO el Dashboard Operativo cargue correctamente, EL SISTEMA mostrará seis tarjetas informativas uniformes para todos los roles autorizados: incidencias activas (`REPORTED`, `VALIDATED`, `ASSIGNED`, `IN_PROGRESS`, `REOPENED`), pendientes de validar (`REPORTED`), asignadas o en progreso (`ASSIGNED`, `IN_PROGRESS`), críticas o en riesgo de SLA, resueltas recientes (`RESOLVED`, `CLOSED`) y porcentaje de cumplimiento de SLA.
- **RF-11:** EL SISTEMA calculará el indicador de *"Críticas o en riesgo de SLA"* contabilizando las incidencias activas con prioridad `CRITICAL`, las incidencias activas con el plazo SLA vencido o las incidencias activas a las que les reste estrictamente menos del 20% de su plazo SLA (más del 80% consumido) según los umbrales vigentes por prioridad (`CRITICAL`: 72 h, `HIGH`: 168 h, `MEDIUM`: 360 h, `LOW`: 720 h; prioridad ausente evaluada como `MEDIUM`).
- **RF-12:** CUANDO no exista un rango de fechas aplicado en los filtros, EL SISTEMA calculará el indicador de *"Resueltas recientes"* contabilizando las incidencias en estado `RESOLVED` o `CLOSED` cuya fecha de resolución (primera transición a `RESOLVED` o `CLOSED` en el historial de estados; en su ausencia, última fecha de actualización o de creación) se encuentre dentro de los últimos 7 días naturales.
- **RF-13:** CUANDO exista un rango de fechas aplicado en los filtros, EL SISTEMA calculará el indicador de *"Resueltas recientes"* contabilizando las incidencias en estado `RESOLVED` o `CLOSED` cuya fecha de creación quede comprendida dentro de dicho rango filtrado.
- **RF-14:** EL SISTEMA calculará el porcentaje de cumplimiento de SLA (en el rango 0% a 100%) excluyendo las incidencias en estado `REJECTED`.
- **RF-15:** SI no existen incidencias evaluables para el cálculo de SLA dentro del ámbito filtrado, ENTONCES EL SISTEMA mostrará un marcador explícito de ausencia de dato (`—`) en el indicador de cumplimiento de SLA.
- **RF-16:** CUANDO el usuario aplique, modifique o limpie cualquier filtro de la barra de filtrado, EL SISTEMA recalculará los seis indicadores generales sobre el conjunto filtrado resultante.
- **RF-17:** MIENTRAS el usuario desplace o amplíe el mapa interactivo, EL SISTEMA mantendrá sin recalcular los seis indicadores generales.
- **RF-18:** EL SISTEMA mantendrá las tarjetas de indicadores generales como elementos exclusivamente informativos sin activar filtros al pulsar sobre ellas.

### Filtrado multicriterio y estado inicial (H1, H2)
- **RF-19:** CUANDO el usuario abra el Dashboard Operativo sin filtros aplicados, EL SISTEMA mostrará en el mapa y el listado las incidencias activas (excluyendo los estados `CLOSED` y `REJECTED`) sin restricción de rango de fechas por defecto.
- **RF-20:** EL SISTEMA ofrecerá filtros combinables por estado, prioridad, categoría, distrito, rango de fechas (inicio y fin, admitiendo rangos parciales con solo inicio o solo fin) y búsqueda por texto libre aplicables conjuntamente sobre indicadores generales, mapa y listado paginado.
- **RF-21:** CUANDO el usuario escriba en el campo de búsqueda por texto libre, EL SISTEMA aplicará un retardo de control de 300 ms antes de relanzar las consultas del dashboard.
- **RF-22:** MIENTRAS el usuario autenticado tenga rol `OPERATOR` o `ADMIN`, EL SISTEMA ofrecerá adicionalmente el filtro por departamento municipal, incluyendo la opción de filtrar incidencias sin departamento asignado.
- **RF-23:** CUANDO el usuario seleccione explícitamente `CLOSED` o `REJECTED` en el filtro de estado, EL SISTEMA mostrará las incidencias correspondientes a dicho estado en el mapa y el listado paginado.
- **RF-24:** CUANDO el usuario accione el control de limpiar filtros, EL SISTEMA restablecerá todos los criterios de filtrado al estado inicial correspondiente a su rol, conservando activo el ámbito *"Mis asignadas"* para `TECHNICIAN`.
- **RF-25:** SI el usuario introduce un rango de fechas en el que la fecha de inicio es posterior a la fecha de fin, ENTONCES EL SISTEMA impedirá lanzar la consulta mostrando un aviso de rango de fechas inválido.

### Mapa interactivo y listado paginado sincronizados (H1, H2, H3)
- **RF-26:** CUANDO se cargue el Dashboard Operativo, cambien los filtros activos o el usuario desplace o amplíe el mapa, EL SISTEMA consultará únicamente las incidencias coincidentes dentro del área visible del mapa aplicando un retardo de control de 300 ms ante movimientos del mapa.
- **RF-27:** EL SISTEMA agrupará visualmente en el mapa del Dashboard Operativo los marcadores de incidencias cercanos para mantener la legibilidad ante altas densidades en el área visible.
- **RF-28:** CUANDO se cargue el Dashboard Operativo o cambien los filtros activos, EL SISTEMA mostrará un listado paginado de solo consulta (10 incidencias por página por defecto, ordenadas por fecha de creación descendente) con al menos título, estado, prioridad, categoría, distrito y fecha de creación.
- **RF-29:** MIENTRAS el usuario desplace o amplíe el mapa, EL SISTEMA mantendrá el listado paginado y su página actual sin alterarlos ni reiniciarlos.
- **RF-30:** CUANDO el usuario navegue a otra página del listado paginado, EL SISTEMA cargará únicamente la página solicitada preservando los filtros activos, el estado del mapa y los indicadores generales.

### Detalle de incidencia en modo solo lectura, contexto externo y acceso a gestión (H3)
- **RF-31:** CUANDO el usuario seleccione una incidencia desde el mapa o desde el listado paginado, EL SISTEMA abrirá el detalle completo de dicha incidencia en modo estrictamente solo lectura, mostrando su información, comentarios, activos urbanos vinculados, reportes asociados cuando aplique al rol, historial y contexto externo disponible (meteorología de AEMET, paradas de autobús de EMT cercanas con tiempos de llegada y territorio) sin formularios ni botones para publicar, editar, confirmar o desvincular.
- **RF-32:** SI los datos externos de AEMET o EMT no están disponibles al abrir el detalle de una incidencia, ENTONCES EL SISTEMA mostrará el resto del detalle de la incidencia con un estado vacío explícito en el bloque de contexto externo sin provocar error en el Dashboard Operativo.
- **RF-33:** EL SISTEMA proporcionará desde el Dashboard Operativo y desde el detalle de incidencia un enlace directo al Panel de Operador (para `OPERATOR` y `ADMIN`) o a Mis Asignaciones (para `TECHNICIAN`) para ejecutar acciones de triaje, comentarios o resolución.

### Actualización manual, estados vacíos y manejo de errores (H1, H2)
- **RF-34:** CUANDO el usuario pulse el botón manual de actualización del Dashboard Operativo, EL SISTEMA recargará los indicadores generales, los marcadores del área visible actual del mapa y la página vigente del listado con los filtros activos.
- **RF-35:** EL SISTEMA no realizará refrescos automáticos periódicos de los datos del Dashboard Operativo.
- **RF-36:** SI falla la carga de cualquiera de los tres bloques principales del Dashboard Operativo (indicadores generales, mapa o listado paginado), ENTONCES EL SISTEMA mostrará un estado de error global con un aviso explícito del fallo y un botón manual de reintento conservando los filtros seleccionados.
- **RF-37:** SI falla la consulta del detalle de una incidencia individual o la carga del catálogo de departamentos, ENTONCES EL SISTEMA mostrará un aviso de error local (con opción de reintento en el detalle o deshabilitando el selector de departamentos) sin activar el error global del Dashboard Operativo.
- **RF-38:** SI los filtros activos o las asignaciones de un técnico no arrojan ninguna incidencia en toda la ciudad, ENTONCES EL SISTEMA mostrará los indicadores numéricos a cero (con SLA en `—`) y un aviso explícito de ausencia de resultados tanto en el mapa como en el listado.
- **RF-39:** SI existen incidencias coincidentes con los filtros activos fuera de la zona actual pero ninguna dentro del área visible del mapa, ENTONCES EL SISTEMA mostrará en el mapa un aviso diferenciado indicando que no hay incidencias en el área visible sin alterar los indicadores ni el listado.

## Requisitos no funcionales
- **Seguridad y aislamiento por rol:** El control de acceso para `OPERATOR`, `TECHNICIAN` y `ADMIN`, así como el acotamiento obligatorio de `TECHNICIAN` a sus propias incidencias asignadas (en indicadores, mapa, listado y detalle operativo), deben aplicarse tanto en la presentación como en los servicios de consulta, impidiendo el acceso a datos ajenos mediante peticiones directas.
- **Lecturas acotadas y paginadas:** El listado de incidencias y la consulta del mapa por área visible deben ejecutarse de forma paginada/acotada sin transferir el catálogo completo de incidencias en una única lectura.
- **Consistencia frente a respuestas desfasadas:** Si se modifican filtros o se desplaza el mapa mientras existe una consulta previa en curso, el resultado anterior debe descartarse silenciosamente para no sobrescribir el estado más reciente ni activar falsos errores.
- **Accesibilidad e idioma:** Toda la interfaz, avisos y etiquetas deben redactarse en español, ser operables mediante teclado, contar con etiquetas accesibles para lectores de pantalla y adaptarse a pantallas de escritorio y dispositivos móviles.
- **Aislamiento de fallos secundarios y de datos externos:** La indisponibilidad del contexto externo (AEMET o EMT), del catálogo de departamentos o de una consulta individual de detalle no debe afectar a la disponibilidad global del Dashboard Operativo.

## Casos límite
- **Sin filtro de estado frente a filtro de estado explícito:** Sin filtro de estado seleccionado, el mapa y el listado excluyen `CLOSED` y `REJECTED`, pero los indicadores generales evalúan el conjunto filtrado para calcular con precisión *"Resueltas recientes"* (últimos 7 días o rango filtrado) y el porcentaje de cumplimiento de SLA. Si el usuario selecciona explícitamente un estado (por ejemplo `REPORTED`, `CLOSED` o `REJECTED`), todos los bloques reflejan exclusivamente ese estado; en el caso de `REJECTED`, el porcentaje de cumplimiento de SLA se muestra como no aplicable (`—`).
- **Técnico sin incidencias asignadas y tarjeta «Pendientes de validar»:** Un `TECHNICIAN` visualiza siempre las 6 tarjetas uniformes (manteniendo *"Pendientes de validar"* en `0`). Si no tiene asignaciones activas, visualiza el dashboard sin errores, con todos los contadores en `0`, cumplimiento de SLA en `—`, ámbito *"Mis asignadas"* bloqueado como activo y aviso explícito de ausencia de incidencias.
- **Borde exacto de riesgo SLA y prioridad ausente:** Una incidencia activa con exactamente el 20% del plazo SLA restante (80% consumido) **no** cuenta como en riesgo; solo cuenta si le resta estrictamente menos del 20% (más del 80% consumido) o si ya superó su umbral. Si una incidencia activa no tiene prioridad definida, se evalúa con el umbral `MEDIUM` (360 horas).
- **Incidencia resuelta sin registro de transición de estado:** Si una incidencia en estado `RESOLVED` o `CLOSED` carece de registro de transición en su historial, se toma su última fecha de actualización y, en su defecto, su fecha de creación para evaluar *"Resueltas recientes"* y el cumplimiento de SLA.
- **Incidencias sin coordenadas válidas:** Si existen incidencias filtradas sin coordenadas válidas, contabilizan en los indicadores generales y aparecen en el listado paginado, pero se omiten del mapa sin producir errores.
- **Rangos de fechas parciales, mismo día e invertidos:** Con solo fecha de inicio se filtra desde las 00:00 de ese día sin cota superior; con solo fecha de fin se filtra hasta las 23:59:59 de ese día sin cota inferior; cuando inicio y fin coinciden en el mismo día se incluye la jornada completa; cuando inicio es posterior a fin se bloquea la consulta mostrando aviso de validación sin perder la vista previa.
- **Área visible vacía con resultados en otra zona:** Si existen incidencias filtradas en la ciudad (`KPIs > 0` y listado con resultados) pero ninguna dentro de la región actual del mapa, el mapa muestra el aviso de área visible vacía mientras indicadores y listado siguen mostrando los datos filtrados.
- **Fallo de un bloque principal frente a fallo secundario:** Si falla la carga de indicadores, mapa o listado tras filtrar o paginar, se activa el error global con reintento conservando los filtros seleccionados. Si falla abrir el detalle de una incidencia (inexistente o error temporal) o cargar el catálogo de departamentos, el aviso se limita localmente a ese bloque sin tumbar el dashboard.
- **Cambio de página cuando cambian los filtros:** Al modificar cualquier criterio de la barra de filtros, el listado paginado vuelve automáticamente a la primera página para evitar quedar posicionado en una página fuera de rango.

## Fuera de alcance
_Lo que esta feature NO incluye, para evitar que crezca. Si algo se difiere, enlaza a dónde (roadmap/backlog)._
- Creación o alta de nuevas incidencias desde el mapa del Dashboard Operativo (se mantiene en la vista de Mapa).
- Ejecución directa de acciones de triaje, asignación, cambio de estado, resolución, publicación/edición de comentarios o confirmación/desvinculación de activos y reportes dentro del Dashboard Operativo (se mantiene en el Panel de Operador / Mis Asignaciones).
- Exportación de informes en PDF o CSV desde el Dashboard Operativo (se mantiene en la vista de Analítica).
- Acceso del rol `TECHNICIAN` a la vista completa de Analítica (informes, rendimiento de asistencia inteligente y desgloses analíticos avanzados).
- Interacción de filtrado rápido al pulsar sobre las tarjetas de indicadores generales.
- Refresco automático periódico o actualizaciones en tiempo real sin acción del usuario.
- Incorporación de capas de caché adicionales para indicadores (se evaluará en el roadmap solo si las pruebas de rendimiento posteriores demuestran necesidad real).
- Nuevas capas cartográficas de datos externos sobre el mapa (como pines independientes de paradas de autobús o paneles meteorológicos globales no implementados previamente en la interfaz) y métricas del módulo de auditoría (cubiertos en sus respectivas features).

## Criterios de aceptación

_Condiciones verificables que deben cumplirse para dar la feature por terminada. Redacta cada una de forma que se pueda comprobar con un sí/no. Marca `[x]` al cumplirse._

- [x] Los roles `OPERATOR`, `TECHNICIAN` y `ADMIN` pueden acceder al Dashboard Operativo desde la navegación principal; usuarios no autenticados redirigen a inicio de sesión y roles no autorizados (`CITIZEN`, `ANALYST` y cualquier otro fuera de la lista) reciben acceso denegado con aviso explícito.
- [x] Un usuario `TECHNICIAN` accede a los indicadores generales del Dashboard Operativo viendo únicamente datos de sus incidencias asignadas (con *"Mis asignadas"* activo y bloqueado, 6 tarjetas uniformes con «Pendientes de validar» en `0` y detalle operativo bloqueado para incidencias ajenas) y mantiene denegado el acceso a la vista completa de Analítica.
- [x] Un usuario `OPERATOR` o `ADMIN` visualiza los datos de toda la ciudad sin el control *"Mis asignadas"*, con el filtro de departamento disponible y los seis indicadores generales informativos calculados con borde estricto `< 20%` restante para riesgo SLA y ventana de 7 días (sin filtro) o rango filtrado por creación (con filtro) para resueltas recientes.
- [x] Aplicar, combinar o limpiar filtros (estado, prioridad, categoría, distrito, departamento para operador/administrador, rango de fechas completo o parcial y texto libre con retardo de 300 ms) actualiza de forma sincronizada los indicadores generales, el mapa por área visible y el listado paginado (10 por página, creación descendente, volviendo a la primera página).
- [x] Desplazar o ampliar el mapa recarga únicamente las incidencias del área visible tras 300 ms con agrupación visual de marcadores cercanos, sin recalcular los indicadores generales ni reiniciar el listado paginado, y diferenciando el aviso de área visible vacía frente al estado vacío global.
- [x] Seleccionar una incidencia en el mapa o en el listado abre su detalle completo en modo estrictamente solo lectura (sin formularios de comentarios ni botones de gestión de activos/reportes), con el contexto externo AEMET/EMT degradado de forma controlada ante indisponibilidad y enlace directo al Panel de Operador / Mis Asignaciones.
- [x] Un rango de fechas invertido impide la consulta con aviso explícito; un fallo en cualquiera de los 3 bloques principales muestra error global con reintento manual conservando filtros y sin refresco automático; un fallo en el detalle o en el catálogo de departamentos se muestra localmente sin activar el error global.
- [x] Todos los RF cuentan con pruebas automatizadas en verde más verificación manual del flujo principal para `OPERATOR`, `TECHNICIAN` y `ADMIN`.

## Dudas abiertas
- Ninguna; todos los criterios funcionales, bordes de cálculo, modo solo lectura del detalle, aislamiento de seguridad y gestión de errores han quedado aclarados y alineados con `/constitution`.
