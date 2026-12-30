# Spec 021 — Aislamiento de Circuit Breakers por dependencia y métricas observables
**Estado:** implementado ✅

## Contexto y objetivo
En la arquitectura distribuida de UrbanPulse, varias integraciones externas (almacenamiento de imágenes, microservicio de datos externos y fuentes de contexto urbano como datos abiertos, geocodificación y meteorología) comparten mecanismos de protección contra fallos que no están completamente aislados ni exponen métricas de su estado. Cuando una dependencia externa falla o tarda demasiado en responder, puede degradar innecesariamente otras integraciones no relacionadas y no existe visibilidad cuantitativa del estado de cada circuito. El objetivo de esta funcionalidad es garantizar que cada dependencia externa tenga su propio circuito de resiliencia independiente con tiempos de espera acotados y métricas observables, manteniendo el comportamiento degradado existente.

## Usuarios / actores
- **Operadores / equipo de desarrollo y operaciones:** monitorizan la salud y el estado de las integraciones externas ante incidencias o caídas de terceros.
- **Ciudadanos y usuarios de la plataforma:** continúan utilizando las funciones no afectadas cuando una dependencia externa concreta está caída.

## Historias de usuario
- **H1:** Como operador de la plataforma, quiero que cada dependencia externa tenga un circuito independiente con umbrales y tiempos de espera acotados para que el fallo de un proveedor no afecte al resto de integraciones.
- **H2:** Como operador de la plataforma, quiero consultar métricas actualizadas del estado, las llamadas y la tasa de fallos de cada circuito para diagnosticar rápidamente qué dependencia está degradada.
- **H3:** Como usuario de la plataforma, quiero que el sistema degrade de forma controlada cuando una dependencia externa no responda para poder seguir operando en el resto de funcionalidades.

## Requisitos funcionales (criterios de aceptación en EARS)

### Aislamiento y comportamiento de resiliencia (H1, H3)
- **RF-1:** EL SISTEMA mantendrá un circuito de resiliencia independiente para cada dependencia externa (almacenamiento de imágenes, microservicio de datos externos, datos abiertos de Málaga, geocodificación y meteorología).
- **RF-2:** EL SISTEMA aplicará por defecto en cada circuito una ventana móvil de 10 llamadas, un umbral de apertura del 50% de fallos y un periodo de enfriamiento de 30 segundos antes de intentar recuperarse.
- **RF-3:** EL SISTEMA permitirá configurar de forma independiente los umbrales, el tiempo de enfriamiento y el tiempo máximo de espera de cada dependencia externa.
- **RF-4:** SI una llamada a una dependencia externa falla o supera su tiempo máximo de espera configurado, ENTONCES EL SISTEMA registrará el fallo únicamente en el circuito de esa dependencia.
- **RF-5:** MIENTRAS el circuito de una dependencia externa esté en estado abierto, EL SISTEMA rechazará de inmediato las llamadas a esa dependencia sin realizar la petición remota.
- **RF-6:** SI el circuito de una dependencia externa pasa a estado abierto, ENTONCES EL SISTEMA mantendrá en estado cerrado y operativos los circuitos del resto de dependencias externas.
- **RF-7:** CUANDO expira el periodo de enfriamiento de un circuito abierto, EL SISTEMA permitirá una llamada de prueba en estado semiabierto para comprobar la recuperación de la dependencia.
- **RF-8:** CUANDO la llamada de prueba en estado semiabierto tiene éxito, EL SISTEMA restablecerá el circuito de esa dependencia a estado cerrado y limpiará su historial de fallos.
- **RF-9:** SI la llamada de prueba en estado semiabierto falla, ENTONCES EL SISTEMA devolverá el circuito de esa dependencia a estado abierto reiniciando su periodo de enfriamiento.
- **RF-10:** MIENTRAS el circuito de una dependencia externa rechace llamadas por estar abierto, EL SISTEMA devolverá el comportamiento degradado controlado existente para esa integración (error controlado en subida de imágenes; datos previos disponibles o respuesta parcial en contexto y datos externos).

### Observabilidad de circuitos (H2)
- **RF-11:** EL SISTEMA expondrá para cada dependencia externa el estado actual de su circuito (cerrado, abierto o semiabierto) identificado por el nombre de la dependencia.
- **RF-12:** EL SISTEMA contabilizará por separado las llamadas exitosas, fallidas y rechazadas de cada circuito identificadas por el nombre de la dependencia.
- **RF-13:** EL SISTEMA expondrá la tasa de fallos actual en la ventana de evaluación de cada circuito identificada por el nombre de la dependencia.

### Documentación (H1, H2)
- **RF-14:** EL SISTEMA contará con documentación actualizada que describa cada dependencia aislada, sus umbrales, tiempos de espera y comportamiento ante fallos.

## Requisitos no funcionales
- **Concurrencia:** la evaluación y actualización de estado de cada circuito debe ser segura bajo peticiones concurrentes simultáneas.
- **Rendimiento:** una llamada rechazada por un circuito abierto no debe generar espera de red ni bloquear la ejecución del resto de integraciones.
- **Trazabilidad:** las métricas expuestas deben permitir distinguir de forma inequívoca cada dependencia externa.

## Casos límite
- **Menos de 10 llamadas registradas:** los fallos iniciales antes de llenar la ventana de 10 peticiones no deben abrir el circuito prematuramente.
- **Concurrencia durante la expiración del enfriamiento:** múltiples peticiones simultáneas tras cumplirse los 30 segundos no deben dejar el circuito en un estado inconsistente.
- **Dependencia externa lenta (timeout):** una respuesta que supera el tiempo máximo de espera debe contabilizarse igual que un fallo de red.
- **Caída simultánea de dos dependencias:** cada circuito debe abrirse, exponerse en métricas y recuperarse de forma independiente.
- **Parámetros de configuración inválidos:** valores no válidos en tamaño de ventana, umbral o enfriamiento deben rechazarse explícitamente.

## Fuera de alcance
_Lo que esta feature NO incluye, para evitar que crezca:_
- Configuración de scraping en Prometheus y creación o modificación de dashboards en Grafana (cubierto en la **Issue #133**).
- Logs estructurados en JSON y propagación de identificadores de correlación (cubierto en la **Issue #134**).
- Pruebas de carga con k6 e inyección de fallos a nivel de contenedores Docker Compose (cubierto en la **Issue #132**).
- Cambios en la interfaz de usuario del frontend.
- Sistemas de alertas activas o notificaciones automáticas ante apertura de circuitos.

## Criterios de aceptación
- [x] Cada dependencia externa dispone de su propio circuito independiente sin compartir estado con las demás.
- [x] Cuando una dependencia falla o supera su tiempo de espera, su circuito se abre mientras las demás dependencias continúan respondiendo con normalidad.
- [x] El comportamiento degradado existente de cada integración se mantiene cuando su circuito está abierto.
- [x] Las métricas de estado, tasa de fallos y llamadas (exitosas, fallidas, rechazadas) se exponen diferenciadas por dependencia.
- [x] Existen pruebas automatizadas que cubren fallos/timeouts, aislamiento entre dependencias, transiciones de estado y registro de métricas.
- [x] Los umbrales, tiempos de espera y comportamiento ante fallos de cada dependencia están documentados.

## Dudas abiertas
- Ninguna pendiente de bloqueo para pasar a la fase de plan.
