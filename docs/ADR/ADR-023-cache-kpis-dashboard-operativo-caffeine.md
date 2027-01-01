# ADR-023: Caché local en memoria con Spring Cache y Caffeine para KPIs del Dashboard Operativo

* Estado: aceptado
* Fecha: 2026-12-28

## Contexto
El Dashboard Operativo introducido en la Feature 016 (`OperationalDashboardService.getOperationalKpis`) calcula los seis indicadores generales (incidencias activas, pendientes de validar, asignadas/en progreso, críticas o en riesgo de SLA, resueltas recientes y cumplimiento de SLA) ejecutando consultas agregadas completas sobre el conjunto filtrado de incidencias y su historial de transiciones de estado (`CambiosEstado`).

Ante consultas repetidas o concurrentes de operadores, administradores y técnicos, recalcular siempre desde PostgreSQL introduce carga repetitiva innecesaria y penaliza la latencia bajo volumen elevado. Además, la entrega final del proyecto requiere explícitamente disponer de una capa de caché para el dashboard, manteniendo al mismo tiempo:
- Aislamiento estricto por ámbito de seguridad (`OPERATOR`/`ADMIN` comparten ámbito global; `TECHNICIAN` queda aislado por su identificador propio e ignora filtros de departamento).
- Coherencia de datos ante escrituras sobre incidencias y desfase temporal máximo acotado para métricas dependientes del reloj (SLA en riesgo y resueltas recientes).
- Resiliencia sin errores para el usuario ante fallos o desactivación de la caché.
- Observabilidad de aciertos, fallos de búsqueda, expulsiones y tamaño en Micrometer/Prometheus.
- Viabilidad operativa en despliegues con recursos muy limitados (Docker Compose local y capa gratuita de AWS, donde ya conviven PostgreSQL, dos instancias de MongoDB, RabbitMQ, Prometheus, Grafana y tres servicios JVM).

## Opciones consideradas
* **Opción 1 — Spring Cache + Caffeine (caché local en memoria dentro del Backend Core)** con capacidad máxima acotada, TTL de 60 segundos, invalidación coordinada tras commit transaccional y exportación nativa de métricas a Micrometer/Prometheus.
* **Opción 2 — Spring Cache + Redis (caché externa distribuida en contenedor dedicado)** compartida entre múltiples réplicas del Backend Core.
* **Opción 3 — Sin caché en aplicación**, delegando todo el rendimiento exclusivamente a índices SQL y vistas materializadas en PostgreSQL.

## Decisión tomada
Optamos por **Spring Cache + Caffeine (Opción 1)** encapsulado tras la abstracción estándar `CacheManager` de Spring y un componente dedicado (`OperationalDashboardKpisCache`), porque cubre todos los requisitos funcionales, de seguridad, rendimiento y observabilidad del Dashboard Operativo con la menor latencia posible y sin añadir un nuevo servicio ni sobrecarga de memoria en entornos con recursos acotados.

### Razón / Por qué se tomó la decisión
* **Ajuste real a la topología de despliegue:** El Backend Core de UrbanPulse opera como instancia única en desarrollo local y en el despliegue en capa gratuita de AWS. En instancia única, Redis no aporta beneficios de coherencia distribuida frente a Caffeine y sí introduce un contenedor adicional, consumo extra de RAM, saltos de red, serialización/deserialización de DTOs con fechas (`OffsetDateTime`) y un nuevo punto de fallo externo.
* **Latencia mínima y control de memoria integrado:** Caffeine ofrece lecturas en memoria del orden de microsegundos con política de expulsión W-TinyLFU (`maximumSize` configurable, 500 por defecto) y caducidad automática (`expireAfterWrite` configurable, 60 s por defecto), evitando crecimiento descontrolado de memoria ante combinaciones variadas de filtros.
* **Observabilidad directa sin exporters adicionales:** Con `recordStats()` y la integración de Spring Boot Actuator + Micrometer ya presente en el proyecto, se exponen automáticamente `cache_gets_total` (`hit`/`miss`), `cache_evictions_total` y `cache_size` en `/actuator/prometheus`.
* **Validación y aislamiento RBAC antes de consultar la caché:** Al resolver primero la validación de rango de fechas y el ámbito del llamante (`CallerScope`) y delegar después en la caché mediante una clave normalizada (`OperationalDashboardKpisCacheKey`), se evita el acoplamiento a proxies AOP `@Cacheable` sobre el email del usuario, se garantiza que `OPERATOR` y `ADMIN` compartan caché global, que cada `TECHNICIAN` quede aislado por su `technicianId` y que las peticiones inválidas o con texto libre no entren nunca en la caché.
* **Evolución limpia hacia Redis sin reescribir la lógica:** Al apoyarse en la abstracción `CacheManager` de Spring Cache y en configuración externalizada por propiedades/variables de entorno (12-Factor), si el Backend Core escalase horizontalmente en el futuro bastaría sustituir el proveedor del `CacheManager` por Redis sin modificar `OperationalDashboardService` ni los puntos de invalidación.

## Consecuencias
* **Buen, positivo o alivio:** Menor latencia en consultas repetidas de KPIs, reducción de carga sobre PostgreSQL, cero contenedores nuevos en `docker-compose.yml` y AWS Free Tier, pruebas unitarias deterministas de caducidad mediante `Ticker` inyectable (sin esperas reales) y métricas inmediatas en Prometheus/Grafana.
* **Malo, negativo o riesgo:** Al ser una caché local en proceso, si en el futuro se despliegan múltiples réplicas simultáneas del Backend Core, cada réplica mantendrá su propia copia y la invalidación local no se propagará automáticamente a las demás instancias. Además, la invalidación global de la caché de KPIs (`clear`) ante cualquier escritura relevante sobre incidencias puede expulsar entradas de filtros no afectados por esa incidencia concreta.
* **Neutral / Compromiso:** Se excluyen deliberadamente las búsquedas de texto libre para evitar contaminar la caché con claves de alta entropía; se acepta que la marca temporal `generatedAt` de una respuesta servida desde caché refleje el instante del último cálculo (dentro del margen de 60 s) y que la comparativa completa de carga con k6 se ejecute en la tarea dedicada de pruebas k6 de arquitectura final (Issue `#132`).
* **Actualización de concurrencia (revisión PR #137, 2027-01-01):** `OperationalDashboardKpisCache` emplea la carga atómica nativa `cache.get(key, Callable)` de Spring Cache / Caffeine para evitar el cálculo duplicado ante múltiples *misses* concurrentes (*thundering herd*, `RF-22`), desenvolviendo `Cache.ValueRetrievalException` para propagar fallos del `loader` sin bloquear intentos posteriores (`RF-23`). Si una invalidación total (`evictNow()`) coincide durante el cálculo en vuelo de una lectura previa, se asume explícitamente **consistencia eventual acotada al TTL configurable (60 s)** en lugar de añadir coordinación manual con generaciones (`AtomicLong`), `ReadWriteLock` y futuros en vuelo, manteniendo una implementación simple y proporcional al caso de uso.
