# ADR-26: Despliegue de la arquitectura completa en AWS dentro de la capa gratuita

* Estado: propuesto (pendiente de ejecución y evidencias en la Issue #128)
* Fecha: 2026-12-29
* Decisiones relacionadas: [DD-013](../SWDD/DD-013-evolucion-arquitectonica-requisitos-finalizacion.md), [ADR-17](ADR-17-microservicio-datos-externos-aemet-emt.md), [ADR-20](ADR-20-microservicio-auditoria-rabbitmq-mongodb.md), [ADR-21](ADR-21-almacenamiento-externo-cloudinary.md), [ADR-23](ADR-23-cache-kpis-dashboard-operativo-caffeine.md)

## Contexto
La entrega final exige acreditar un despliegue real o un intento documentado de UrbanPulse en la nube dentro de la capa gratuita de AWS. El proyecto se ejecuta actualmente con Docker Compose e incluye tres servicios JVM (`Backend`, `external-data-service`, `audit-service`), PostgreSQL, dos instancias de MongoDB, RabbitMQ, Prometheus, Grafana y node-exporter, además de Cloudinary como almacenamiento externo de imágenes.

La Issue #128 plantea preparar la rama `feature/despliegue-aws`, refactorizar lo necesario para ejecutar la arquitectura completa en AWS, realizar el despliegue o intento real y reunir evidencias en una crónica versionada (`docs/aws-deployment-chronicle.md`). No existe todavía evidencia de despliegue ni infraestructura AWS en el repositorio.

## Opciones consideradas
* **Opción 1 — Instancia EC2 Linux de capa gratuita con Docker Compose:** desplegar toda la arquitectura contenerizada en una única instancia, con volumen EBS persistente, variables de entorno fuera de la imagen y acceso restringido por Security Group.
* **Opción 2 — Servicios gestionados de AWS (RDS, DocumentDB, Amazon MQ, ECS/Fargate y ALB):** mayor elasticidad y separación de responsabilidades, pero fuera de la capa gratuita o con costes y complejidad de configuración elevados para el alcance.
* **Opción 3 — Desplegar solo el Backend en una plataforma gestionada:** menos esfuerzo, pero no representa la arquitectura completa que se entrega (microservicios, RabbitMQ, MongoDB y observabilidad).

## Decisión tomada
Optamos por la **Opción 1 como estrategia base para la Issue #128: ejecutar la arquitectura completa con Docker Compose sobre una instancia EC2 Linux de capa gratuita**, porque permite reproducir fielmente el stack local con coste controlado y sin introducir servicios gestionados fuera del alcance gratuito.

### Razón / Por qué se tomó la decisión
* **Fidelidad a la arquitectura entregada:** mantiene los tres servicios, PostgreSQL, los dos MongoDB, RabbitMQ y el stack de observabilidad, además de Cloudinary para adjuntos.
* **Coste y simplicidad operativa:** una única instancia con Docker Compose reduce la configuración de red, IAM y servicios gestionados, y se ajusta a las restricciones de la capa gratuita.
* **Aislamiento de secretos y configuración:** las credenciales y URLs se inyectan mediante variables de entorno/`.env` en la instancia, nunca en las imágenes; se reutiliza la configuración 12-Factor existente.
* **Persistencia y exposición controlada:** los volúmenes Docker/EBS conservan PostgreSQL, MongoDB y RabbitMQ; el Security Group solo expone los puertos estrictamente necesarios para la aplicación y el acceso administrativo.
* **Caché local sin nuevos servicios:** se mantiene Caffeine en el Backend (ADR-23), coherente con una instancia única y con la capa gratuita.

### Alcance y evidencias pendientes
* Crear la rama `feature/despliegue-aws` desde `develop` y adaptar variables de entorno, healthchecks, imágenes y límites de recursos para la instancia.
* Ejecutar el despliegue o intento real y documentar en `docs/aws-deployment-chronicle.md` cronología, comandos, obstáculos, soluciones, costes aproximados, limitaciones y estado final.
* Validar el arranque de los servicios, la conectividad entre contenedores y la ausencia de secretos versionados.
* Completar este ADR con el estado real del despliegue y las decisiones tomadas durante la ejecución antes de cerrar la release `1.0.0`.

## Consecuencias
* **Bueno, positivo o alivio:** despliegue reproducible de la arquitectura completa, cercano al entorno local y con coste dentro de la capa gratuita si se respetan sus límites.
* **Malo, negativo o riesgo:** la instancia única es un punto de fallo y no ofrece escalado horizontal; la capa gratuita impone límites de CPU, RAM, almacenamiento, tráfico y duración que pueden obligar a degradar temporalmente observabilidad o servicios; hay que controlar el vencimiento de créditos y evitar cargos accidentales.
* **Neutral / Compromiso:** la crónica de despliegue y la validación real prevalecen sobre este plan inicial; si la capa gratuita impide ejecutar el stack completo, la Issue #128 deberá documentar el intento, las limitaciones encontradas y las alternativas evaluadas.
