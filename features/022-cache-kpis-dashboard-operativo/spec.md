# Spec 022 — Caché de KPIs del dashboard operativo
**Estado:** implementado ✅

## Contexto y objetivo
En el Dashboard Operativo (Feature 016), cada consulta de los seis indicadores generales (KPIs) recorre y agrega todas las incidencias coincidentes con los filtros activos y evalúa su historial para el cumplimiento de SLA y las resueltas recientes. Ante cargas concurrentes o consultas repetidas con la vista por defecto o filtros estructurados frecuentes, recalcular siempre desde cero añade carga innecesaria sobre los datos persistidos y empeora los tiempos de respuesta. Esta funcionalidad incorpora una capa de almacenamiento temporal (caché) específica para los indicadores generales del Dashboard Operativo, respetando estrictamente el aislamiento por rol, garantizando frescura mediante invalidación inmediata ante cambios y caducidad automática de 60 segundos, degradando de forma transparente ante fallos y exponiendo métricas de observabilidad (alineada con la tarjeta de Trello `#51` — Feature 22 y el alcance de KPIs operativos de la issue `#131`).

## Usuarios / actores
- **Operador municipal (`OPERATOR`):** Consulta los KPIs globales del Dashboard Operativo beneficiándose de respuestas cacheadas compartidas en ámbito global ante filtros estructurados equivalentes.
- **Administrador (`ADMIN`):** Comparte el mismo ámbito global de caché de KPIs que el operador municipal y monitoriza las métricas de eficiencia de la caché a través de la observabilidad del sistema.
- **Técnico de mantenimiento (`TECHNICIAN`):** Consulta sus KPIs acotados a sus asignaciones activas con aislamiento estricto por usuario, sin posibilidad de recibir ni afectar datos cacheados de otros técnicos o del ámbito global.
- **Roles no autorizados (`CITIZEN`, `ANALYST` y cualquier otro rol fuera de la lista autorizada) y usuarios no autenticados:** Siguen sin acceso a los KPIs del Dashboard Operativo y nunca interactúan con la caché.

## Historias de usuario
- **H1:** Como operador municipal o administrador, quiero que las consultas repetidas de los indicadores generales del Dashboard Operativo con los mismos filtros estructurados reutilicen resultados vigentes, para reducir la carga repetitiva sobre el origen de datos manteniendo los indicadores actualizados.
- **H2:** Como técnico de mantenimiento, quiero que la caché de los indicadores generales del Dashboard Operativo mantenga estrictamente separados los resultados de mis incidencias asignadas, para garantizar confidencialidad y exactitud en mi carga de trabajo.
- **H3:** Como administrador de plataforma, quiero que la caché se invalide automáticamente cuando cambien las incidencias, soporte degradación sin errores ante fallos y exponga métricas de aciertos, fallos y ocupación, para verificar su funcionamiento en producción y pruebas de rendimiento.

## Requisitos funcionales (criterios de aceptación en EARS)

### Almacenamiento temporal y criterios de filtrado (H1, H2)
- **RF-1:** CUANDO un usuario autorizado consulte los indicadores generales del Dashboard Operativo sin texto libre de búsqueda y exista una entrada vigente en caché para su ámbito y combinación normalizada de filtros, EL SISTEMA devolverá el resultado almacenado sin recalcular los indicadores sobre el origen de datos.
- **RF-2:** CUANDO un usuario autorizado consulte los indicadores generales del Dashboard Operativo sin texto libre de búsqueda y no exista una entrada vigente en caché para su ámbito y combinación normalizada de filtros, EL SISTEMA calculará los indicadores sobre el origen de datos y almacenará el resultado en la caché para consultas posteriores.
- **RF-3:** EL SISTEMA normalizará los criterios estructurados antes de identificar la entrada de caché correspondiente: recortando espacios redundantes e ignorando mayúsculas/minúsculas en filtros textuales, unificando tildes y el prefijo `"distrito "` en el filtro de distrito, y equiparando fechas que representen el mismo instante en distintos husos horarios.
- **RF-4:** CUANDO una consulta de indicadores generales del Dashboard Operativo incluya un filtro de búsqueda por texto libre no vacío (tras recortar espacios exteriores), EL SISTEMA calculará el resultado directamente sobre el origen de datos sin consultar ni escribir en la caché.
- **RF-5:** EL SISTEMA acotará el número máximo de entradas simultáneas en la caché de indicadores generales mediante un límite entero positivo configurable (500 entradas por defecto), expulsando entradas excedentes cuando se alcance dicho límite.
- **RF-6:** EL SISTEMA mantendrá exactamente el mismo formato y contrato de respuesta de los indicadores generales del Dashboard Operativo tanto cuando el resultado provenga de la caché como cuando se calcule directamente.

### Aislamiento por ámbito y seguridad (H1, H2)
- **RF-7:** MIENTRAS el usuario autenticado tenga rol `OPERATOR` o `ADMIN`, EL SISTEMA utilizará un ámbito global compartido en la caché para las consultas con la misma combinación normalizada de filtros.
- **RF-8:** MIENTRAS el usuario autenticado tenga rol `TECHNICIAN`, EL SISTEMA aislará las entradas de caché exclusivamente al identificador propio de dicho técnico, impidiendo que se compartan con otros técnicos o con el ámbito global.
- **RF-9:** MIENTRAS el usuario autenticado tenga rol `TECHNICIAN`, EL SISTEMA ignorará cualquier parámetro de filtro de departamento o de incidencias sin departamento al identificar su entrada en la caché.
- **RF-10:** SI una consulta de indicadores generales es rechazada por falta de autenticación, rol no autorizado o parámetros inválidos (como un rango de fechas con inicio posterior al fin), ENTONCES EL SISTEMA no consultará ni almacenará ninguna entrada en la caché.

### Frescura, caducidad e invalidación ante cambios (H1, H3)
- **RF-11:** EL SISTEMA expirará automáticamente cada entrada de la caché de indicadores generales tras un periodo entero positivo configurable de 60 segundos desde su escritura, recalculando los indicadores en la siguiente consulta una vez vencido dicho plazo.
- **RF-12:** CUANDO se cree una nueva incidencia urbana, EL SISTEMA invalidará las entradas almacenadas en la caché de indicadores generales del Dashboard Operativo.
- **RF-13:** CUANDO se modifique el estado de una incidencia mediante actualización directa o mediante el flujo de triaje (validación, rechazo, reevaluación, inicio de trabajo, resolución, cierre, reapertura o marcado como duplicada), EL SISTEMA invalidará las entradas almacenadas en la caché de indicadores generales del Dashboard Operativo.
- **RF-14:** CUANDO se modifique la prioridad de una incidencia, EL SISTEMA invalidará las entradas almacenadas en la caché de indicadores generales del Dashboard Operativo.
- **RF-15:** CUANDO se creen o desactiven asignaciones de departamentos o técnicos sobre una incidencia, EL SISTEMA invalidará las entradas almacenadas en la caché de indicadores generales del Dashboard Operativo.
- **RF-16:** CUANDO se desvincule un reporte ciudadano creando o modificando una incidencia normalizada, EL SISTEMA invalidará las entradas almacenadas en la caché de indicadores generales del Dashboard Operativo.
- **RF-17:** SI una operación de creación o modificación de incidencia falla y se revierte sin persistir cambios, ENTONCES EL SISTEMA no mantendrá en la caché indicadores inconsistentes con el estado persistido.

### Resiliencia, configurabilidad y observabilidad (H3)
- **RF-18:** SI ocurre un fallo interno en el mecanismo de caché al leer, escribir o invalidar entradas, ENTONCES EL SISTEMA calculará y devolverá los indicadores directamente desde el origen de datos sin producir error para el usuario.
- **RF-19:** DONDE la caché de indicadores generales se encuentre desactivada mediante configuración, EL SISTEMA ejecutará todas las consultas directamente sobre el origen de datos preservando la operativa habitual del Dashboard Operativo.
- **RF-20:** SI se configura un valor no válido (menor o igual que cero) para el tiempo de caducidad o para el límite máximo de entradas, ENTONCES EL SISTEMA aplicará automáticamente el valor seguro por defecto (60 segundos o 500 entradas respectivamente) registrando un aviso.
- **RF-21:** EL SISTEMA expondrá en la capa de observabilidad métricas cuantitativas de la caché de indicadores generales: contador de aciertos, contador de fallos de búsqueda, contador de expulsiones y tamaño actual de entradas almacenadas.

### Concurrencia y manejo de errores del cálculo (H1, H3)
- **RF-22:** CUANDO múltiples consultas simultáneas soliciten la misma combinación normalizada de filtros y ámbito sin una entrada vigente en caché, EL SISTEMA ejecutará un único cálculo sobre el origen de datos y compartirá su resultado con todas las consultas concurrentes.
- **RF-23:** SI el cálculo de los indicadores sobre el origen de datos lanza una excepción durante un fallo de caché, ENTONCES EL SISTEMA propagará el error original sin almacenar ningún resultado parcial ni bloquear intentos posteriores.

## Requisitos no funcionales
- **Seguridad y confidencialidad por rol:** Ningún usuario con rol `TECHNICIAN` puede recibir en ningún escenario una entrada de caché generada para otro técnico ni para el ámbito global (`OPERATOR`/`ADMIN`), ni viceversa.
- **Control de memoria:** La caché debe operar siempre con capacidad acotada (límite máximo configurable de entradas) y caducidad automática acotada (60 segundos por defecto) para impedir crecimiento ilimitado de memoria bajo combinaciones variadas de filtros.
- **Coherencia temporal de indicadores sensibles al reloj:** El desfase máximo permitido por el paso del tiempo en indicadores dependientes del instante actual (riesgo de SLA y ventana móvil de resueltas recientes) queda acotado al tiempo de caducidad configurado (60 segundos por defecto).
- **Transparencia operativa:** La activación, desactivación o fallo de la caché no debe introducir cambios visibles de contrato ni errores HTTP adicionales en el Dashboard Operativo.
- **Verificabilidad:** Todos los comportamientos de acierto, fallo de búsqueda, exclusión de texto libre, caducidad, invalidación ante escrituras, aislamiento por ámbito y respaldo ante fallos deben ser verificables mediante pruebas automatizadas deterministas.

## Casos límite
- **Dos usuarios con distinto rol y mismos filtros:** Un `OPERATOR` y un `ADMIN` con los mismos filtros estructurados comparten acierto de caché; un `TECHNICIAN` con esos mismos filtros obtiene un fallo de búsqueda inicial y genera su propia entrada aislada, sin afectar la del ámbito global.
- **Dos técnicos distintos con mismos filtros:** El técnico A y el técnico B consultan sin filtros; cada uno recibe y almacena exclusivamente los indicadores correspondientes a sus propias asignaciones activas.
- **Técnico enviando filtro de departamento manipulado:** Si un `TECHNICIAN` envía un filtro de departamento junto a la consulta, dicho filtro se ignora al identificar la entrada de caché para evitar entradas duplicadas inútiles y garantizar el mismo resultado que su consulta sin departamento.
- **Diferencias de formato en filtros equivalentes:** Consultar distrito `" Centro "`, `"centro"`, `"Distrito Centro"` o variantes con/sin tildes, o fechas equivalentes en distinto huso horario con los mismos criterios restantes, reutiliza la misma entrada normalizada de caché.
- **Texto libre compuesto solo por espacios:** Un filtro de texto libre vacío o compuesto únicamente por espacios en blanco se trata como ausencia de texto libre y sí participa en la caché.
- **Departamento inexistente en filtros de operador/administrador:** Si el departamento filtrado no existe y el resultado de KPIs es vacío (todos los contadores a cero), el sistema devuelve el resultado vacío sin errores y de forma coherente con las reglas de validación y caché.
- **Marca temporal de generación en respuestas cacheadas:** Cuando una respuesta proviene de la caché dentro de la ventana vigente de 60 segundos, conserva la marca temporal del momento en que los indicadores fueron calculados, reflejando con fidelidad la frescura real del dato.
- **Botón manual de actualización del Dashboard Operativo:** Pulsar el botón manual de actualización reutiliza la consulta habitual de KPIs sin añadir parámetros de omisión de caché; devolverá el valor cacheado vigente si no hubo cambios en los últimos 60 segundos y el valor recalculado en cuanto exista cualquier modificación o expire el plazo.
- **Valores de configuración inválidos (`<= 0`):** Configurar un tiempo de caducidad o límite de entradas igual o inferior a cero no bloquea el arranque ni deja la caché sin cota; se sustituye de forma segura por 60 segundos o 500 entradas con registro de aviso.
- **Escrituras externas directas en base de datos:** Los cambios realizados directamente en base de datos sin pasar por los flujos de aplicación (por ejemplo, scripts administrativos) no disparan invalidación inmediata y pasan a ser visibles al vencer la caducidad automática de 60 segundos.
- **Concurrencia de lecturas y escrituras:** Varias lecturas simultáneas sobre la misma clave en fallo de caché comparten un único cálculo (*single-flight* nativo por clave). Si una escritura confirma e invalida la caché mientras un cálculo de lectura previo ya está en vuelo, se acepta **consistencia eventual acotada al TTL configurable (60 segundos por defecto)** en lugar de introducir bloqueos globales o seguimiento manual de generaciones, dado que los KPIs son informativos y ya admiten hasta 60 segundos de desfase temporal por el reloj.
- **Fallo del origen de datos durante un miss en caché:** Si el cálculo de KPIs falla (por ejemplo, error de base de datos), el error original se propaga sin envolver ni almacenar en caché, y la siguiente petición vuelve a intentar el cálculo con normalidad.
- **Invalidación innecesaria o sobre acciones ajenas a los KPIs:** Acciones que no alteran ninguno de los seis KPIs (como añadir un comentario, subir una foto adjunta o confirmar un reporte ya vinculado) no invalidan la caché de indicadores.
- **Saturación de combinaciones de filtros (p. ej. múltiples rangos de fechas):** Al superar el límite máximo configurado de entradas, las entradas sobrantes se expulsan de forma controlada sin lanzar errores ni agotar memoria.

## Fuera de alcance
- Cacheo de las consultas agregadas de la vista de Analítica Urbana (queda fuera del alcance de esta tarjeta y podrá abordarse en una feature independiente si se decide posteriormente).
- Cacheo de las agrupaciones geográficas del mapa por área visible y del listado paginado del Dashboard Operativo.
- Caché distribuida compartida entre múltiples instancias concurrentes del servicio.
- Inclusión de campos o indicadores visuales nuevos en el frontend o en la respuesta de KPIs para señalar si el dato provino de caché.
- Ejecución y documentación de la batería comparativa de pruebas de carga con k6 antes/después (diferida a la tarea dedicada de pruebas k6 de arquitectura final, Issue `#132` / tarjeta Trello `#50`).
- Mecanismos de omisión forzada de caché (`forceRefresh` / `Cache-Control: no-cache`) desde el botón manual de actualización del frontend.
- Invalidación selectiva parcial por subconjunto específico de filtros (se invalida el conjunto de entradas de KPIs al producirse una escritura relevante sobre incidencias).

## Criterios de aceptación

- [x] Dos consultas consecutivas de KPIs del Dashboard Operativo sin texto libre con filtros estructurados equivalentes (por el mismo usuario o entre `OPERATOR` y `ADMIN`) producen un acierto de caché sin recalcular sobre el origen de datos.
- [x] Las consultas con texto libre no vacío evitan la caché y se calculan directamente sobre el origen de datos; un texto libre de solo espacios sí se normaliza como ausente y utiliza la caché.
- [x] Los filtros estructurados equivalentes (espacios, mayúsculas/minúsculas, tildes y prefijo `"distrito "` en distrito, y fechas equivalentes en distinto huso horario) reutilizan la misma entrada de caché.
- [x] Un `TECHNICIAN` nunca recibe ni sobreescribe entradas de caché de otro `TECHNICIAN` ni del ámbito global (`OPERATOR`/`ADMIN`), e ignora filtros de departamento al resolver la clave de caché.
- [x] Las entradas de caché expiran automáticamente tras 60 segundos (configurable, con fallback seguro si se configuran valores `<= 0`) y se invalidan inmediatamente al crear una incidencia o al modificar su estado, triaje, prioridad, asignaciones o al desvincular un reporte ciudadano.
- [x] Un fallo interno en el mecanismo de caché o su desactivación por configuración permiten que la consulta de KPIs responda correctamente calculando en vivo sin error para el usuario.
- [x] La capa de observabilidad expone las métricas de aciertos, fallos de búsqueda, expulsiones y tamaño actual de la caché de indicadores generales.
- [x] Múltiples consultas concurrentes sobre el mismo fallo de caché ejecutan un único cálculo sobre el origen de datos, y un fallo del cálculo propaga el error original sin bloquear intentos posteriores.
- [x] Todos los RF cuentan con pruebas automatizadas en verde y verificación manual del flujo principal.

## Dudas abiertas
- Ninguna; el alcance (solo KPIs del Dashboard Operativo), exclusión de texto libre, caducidad de 60 segundos con invalidación en escrituras, aislamiento RBAC, observabilidad, respaldo ante fallos y exclusión de k6 final han quedado acordados.
