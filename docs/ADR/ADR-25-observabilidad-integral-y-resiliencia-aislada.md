# ADR-25: Observabilidad integral y Circuit Breakers aislados por dependencia

* Estado: propuesto (parcialmente iniciado; pendiente de completar en las Issues #133, #134 y #136)
* Fecha: 2026-12-29
* Decisiones relacionadas: [DD-013](../SWDD/DD-013-evolucion-arquitectonica-requisitos-finalizacion.md), [ADR-11](ADR-11-activos-urbanos-contexto-externo-y-resiliencia.md), [ADR-17](ADR-17-microservicio-datos-externos-aemet-emt.md), [ADR-20](ADR-20-microservicio-auditoria-rabbitmq-mongodb.md), [ADR-21](ADR-21-almacenamiento-externo-cloudinary.md)

## Contexto
La arquitectura final está formada por tres servicios Spring Boot (`Backend`, `external-data-service` y `audit-service`), RabbitMQ, dos instancias de MongoDB, PostgreSQL y un stack de observabilidad con Prometheus, Grafana y node-exporter. En `develop` ya existe la base de observabilidad (Actuator/Micrometer y `/actuator/prometheus` en Backend y `audit-service`, logs JSON ECS en `audit-service`, `Prometheus` y `Grafana` en Docker Compose) y el `CircuitBreaker` propio se usa en integraciones externas y en Cloudinary.

Sin embargo, quedan brechas para el estado final: Prometheus no scrapea `external-data-service` ni RabbitMQ, Grafana solo aprovisiona el dashboard de node-exporter, Backend y `external-data-service` emiten logs en texto plano sin `correlationId` ni `incidentPublicId`, y el Circuit Breaker compartido no expone métricas ni aísla todos los fallos por dependencia. Un fallo en una integración puede afectar a otras y no hay evidencia observable de su comportamiento.

## Opciones consideradas
* **Opción 1 — Observabilidad integral con Micrometer/Prometheus/Grafana y logs JSON correlacionados, con Circuit Breakers independientes y métricas por dependencia:** mantener el stack open source existente y ampliarlo a todos los servicios y al broker.
* **Opción 2 — Mantener la observabilidad actual basada solo en Backend y `audit-service` y un Circuit Breaker compartido:** menor esfuerzo, pero incumple los requisitos de trazabilidad y resiliencia aislada de la entrega.
* **Opción 3 — Introducir una plataforma APM gestionada (OpenTelemetry/Datadog/etc.):** mayor capacidad de trazas, pero añade dependencias, costes y configuración no justificados para el alcance del proyecto.

## Decisión tomada
Optamos por la **Opción 1: completar el stack Prometheus/Grafana para los tres servicios y RabbitMQ, estructurar los logs JSON con correlación en todos los servicios y aislar los Circuit Breakers por dependencia con métricas Micrometer**, porque aprovecha la infraestructura existente y cubre los requisitos de observabilidad y degradación controlada sin introducir una plataforma externa nueva.

### Razón / Por qué se tomó la decisión
* **Diagnóstico transversal:** `Micrometer` + `/actuator/prometheus` ya están integrados en los servicios; ampliar los targets de Prometheus y los dashboards de Grafana es incremental y reproducible.
* **Trazabilidad extremo a extremo:** los logs JSON con `correlationId` e `incidentPublicId` en el MDC permiten seguir una petición desde el Backend hasta `external-data-service` y `audit-service`, propagando las cabeceras de correlación entre servicios.
* **Resiliencia proporcional:** timeouts cortos y un Circuit Breaker por dependencia (Cloudinary, `external-data-service` para AEMET/EMT, Málaga Open Data, Nominatim/Open-Meteo y cualquier integración externa restante) evitan que un fallo contamine integraciones no relacionadas, manteniendo los fallbacks de degradación controlada existentes.
* **Evidencia ante caídas:** exponer estado, tasa de fallos y llamadas de cada circuito a Micrometer/Prometheus permite validar con Grafana y pruebas `k6` que el sistema degrada sin bloquear el alta y consulta de incidencias.
* **Reutilización de mecanismos ya probados:** se conservan el Outbox y la DLQ de RabbitMQ, la persistencia de último dato válido en MongoDB para datos externos y la degradación controlada de Cloudinary.

### Alcance acordado
* **Métricas y dashboards:** añadir a `observability/prometheus/prometheus.yml` los targets de `external-data-service`, `audit-service` y RabbitMQ; aprovisionar dashboards de Grafana de JVM/HTTP, Circuit Breakers y RabbitMQ, manteniendo el de node-exporter.
* **Logs estructurados:** configurar salida JSON en Backend y `external-data-service` como ya ocurre en `audit-service`; añadir `correlationId` e `incidentPublicId` al MDC y propagarlos en cabeceras entre servicios.
* **Circuit Breakers aislados:** configurar instancias independientes con umbrales y timeouts documentados por dependencia, exponer sus métricas y añadir pruebas de caída/timeout por dependencia.
* **Documentación:** registrar umbrales, formato de logs, cabeceras de correlación y dashboards en la documentación técnica.

## Consecuencias
* **Bueno, positivo o alivio:** diagnóstico completo de la arquitectura final, detección temprana de dependencias degradadas y evidencia objetiva de resiliencia y rendimiento.
* **Malo, negativo o riesgo:** más configuración de observabilidad y anotaciones en código; los dashboards y umbrales requieren mantenimiento y los logs JSON aumentan ligeramente el volumen de salida.
* **Neutral / Compromiso:** las métricas y dashboards propuestos se validarán junto con las pruebas `k6` de arquitectura final (Issue #132); no se incorpora trazabilidad distribuida con OpenTelemetry en esta fase.
