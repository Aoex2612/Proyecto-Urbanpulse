# DD-013 — Evolución arquitectónica y requisitos de finalización de UrbanPulse (versión final)

| Metadato | Valor |
|---|---|
| Estado | Final — documento de referencia de la arquitectura de la release `1.0.0` |
| Autoría | Equipo UrbanPulse (Bulbaseros) |
| Fecha / última revisión | 2026-12-29 |
| Iteración | Cierre arquitectónico y requisitos de finalización |
| Revisores | Cliente / Profesorado y equipo UrbanPulse |
| Enlaces | [Arquitectura](../architecture.md), [Índice de ADR](../ADR/README.md), [ADR-13](../ADR/ADR-13-agrupacion-de-marcadores-en-el-mapa.md), [ADR-17](../ADR/ADR-17-microservicio-datos-externos-aemet-emt.md), [ADR-20](../ADR/ADR-20-microservicio-auditoria-rabbitmq-mongodb.md), [ADR-21](../ADR/ADR-21-almacenamiento-externo-cloudinary.md), [ADR-22](../ADR/ADR-22-api-dedicada-dashboard-operativo-y-aislamiento-rbac.md), [ADR-23](../ADR/ADR-23-cache-kpis-dashboard-operativo-caffeine.md), [ADR-24](../ADR/ADR-24-documentacion-openapi-swagger.md), [ADR-25](../ADR/ADR-25-observabilidad-integral-y-resiliencia-aislada.md), [ADR-26](../ADR/ADR-26-despliegue-aws-capa-gratuita.md) |

## 1. Resumen ejecutivo

UrbanPulse evoluciona desde el backend monolítico Spring Boot + PostgreSQL hacia una **arquitectura de tres servicios Spring Boot** con responsabilidades separadas:

- **Backend Core (`Backend/`)**: API REST v2, autenticación JWT y RBAC, ciclo de vida de incidencias, analítica, dashboard operativo, caché local de KPIs con Caffeine, publicación de eventos de auditoría mediante Outbox y almacenamiento externo de imágenes en Cloudinary.
- **`external-data-service`**: microservicio independiente con MongoDB propia que ingesta periódicamente datos de **AEMET** y **paradas/EMT** y los expone al Core mediante una API interna protegida con clave compartida.
- **`audit-service`**: microservicio independiente con MongoDB propia que consume eventos de **RabbitMQ**, persiste auditoría inmutable e idempotente y expone la consulta para los roles `AUDITOR` y `ADMIN`.

La comunicación asíncrona Core → Auditoría se apoya en **RabbitMQ** con colas duraderas, *Dead Letter Queue* y patrón **Outbox** en PostgreSQL. El almacenamiento de imágenes se externaliza en **Cloudinary**, se mantiene **PostgreSQL** como base relacional del Core y **MongoDB** como base documental de los dos microservicios. No se introduce Redis: la caché de KPIs del Dashboard Operativo es local en memoria con **Spring Cache + Caffeine** (`ADR-23`). La documentación de la API se estandariza con **OpenAPI 3 / Swagger UI** (`ADR-24`), la observabilidad y resiliencia se completan con **Prometheus, Grafana, logs JSON correlacionados y Circuit Breakers aislados por dependencia** (`ADR-25`), y el despliegue en **AWS capa gratuita** queda definido en el `ADR-26` con su crónica de ejecución pendiente en la Issue #128.

Este documento sustituye la versión preliminar: recoge la arquitectura y las decisiones finales, distingue explícitamente lo ya implementado en `develop` de lo que queda en curso o pendiente de integración, y enlaza cada decisión con su ADR.

## 2. Contexto y evolución arquitectónica

- **Punto de partida:** backend monolítico Spring Boot con PostgreSQL, UUID público y API v2 (`ADR-12`), paginación y contrato ligero del mapa (`ADR-13` a `ADR-16`), trazabilidad relacional de estados (`ADR-05`) y observabilidad inicial con Actuator/Micrometer, Prometheus, Grafana, node-exporter y `k6`.
- **Problemas abordados:** acoplamiento de integraciones externas (AEMET, EMT, Open Data, Open-Meteo), auditoría limitada a una tabla relacional dentro del monolito, almacenamiento de imágenes en disco local, ausencia de un dashboard operativo con KPIs, necesidad de paginación masiva y de resiliencia observable ante caídas de terceros.
- **Resultado final:** microservicios de Datos Externos y Auditoría con bases de datos independientes, broker RabbitMQ, Cloudinary, Outbox, Dashboard Operativo con caché Caffeine, documentación OpenAPI, observabilidad/resiliencia completas y plan de despliegue en AWS. Las decisiones están registradas en los ADR `ADR-17` a `ADR-26`.

## 3. Objetivos, no objetivos y alcance

**Objetivos finales**

- **O1.** Ofrecer un **Dashboard Operativo** para operadores, técnicos y administradores con KPIs, mapa y listado filtrado, con aislamiento RBAC en servidor (`ADR-22`).
- **O2.** Externalizar el almacenamiento de imágenes a **Cloudinary** manteniendo validaciones, propiedad y degradación controlada (`ADR-21`).
- **O3.** Unificar múltiples **reportes ciudadanos** en una única incidencia normalizada conservando trazabilidad y evidencias (`ADR-18`, `ADR-19`).
- **O4.** Operar un **Microservicio de Datos Externos** con MongoDB propia y actualización programada de AEMET y EMT (`ADR-17`).
- **O5.** Operar un **Microservicio de Auditoría** con MongoDB propia, RabbitMQ, Outbox, DLQ y rol `AUDITOR` (`ADR-20`).
- **O6.** Mantener paginación y contrato ligero en las lecturas masivas, UUID comunes entre servicios (`ADR-12` a `ADR-16`).
- **O7.** Incorporar una **caché local de KPIs** con Spring Cache y Caffeine, aislada por ámbito RBAC (`ADR-23`).
- **O8.** Documentar la API con **OpenAPI 3 / Swagger UI** y actualizar `docs/api.md` (`ADR-24`).
- **O9.** Completar **observabilidad y resiliencia** con métricas de todos los servicios y RabbitMQ, logs JSON correlacionados y Circuit Breakers aislados por dependencia (`ADR-25`).
- **O10.** Habilitar y documentar el **despliegue en AWS dentro de la capa gratuita** con evidencias reproducibles (`ADR-26`).

**No objetivos**

- Introducir Redis como caché distribuida: la decisión final es Caffeine local (`ADR-23`), dejando Redis como evolución solo si se escala horizontalmente.
- Migrar a Kubernetes u orquestadores gestionados.
- Incorporar OpenTelemetry/APM gestionado en esta fase.
- Otros datasets municipales distintos de barrios, paradas EMT y AEMET; notificaciones SMS/Push nativas.

**Dentro del alcance:** Backend Core, `external-data-service`, `audit-service`, RabbitMQ, Cloudinary, PostgreSQL, MongoDB (dos instancias), frontend React/Vite, stack Prometheus/Grafana/node-exporter, pruebas `k6`, documentación OpenAPI y despliegue en AWS capa gratuita.

## 4. Requisitos y drivers arquitectónicos

| ID | Tipo | Necesidad final | Decisión / ADR | Estado en `develop` (2026-12-29) |
|---|---|---|---|---|
| RF-1 | Funcional | Dashboard Operativo con KPIs, mapa, listado y filtros para `OPERATOR`, `TECHNICIAN` y `ADMIN` | [`ADR-22`](../ADR/ADR-22-api-dedicada-dashboard-operativo-y-aislamiento-rbac.md), [`ADR-23`](../ADR/ADR-23-cache-kpis-dashboard-operativo-caffeine.md) | En ramas `feature/016` y `feature/022`; pendiente de integración |
| RF-2 | Funcional | Subida y borrado de imágenes en Cloudinary con URL persistida | [`ADR-21`](../ADR/ADR-21-almacenamiento-externo-cloudinary.md) | Implementado en `develop` |
| RF-3 | Funcional | Unificación de reportes ciudadanos en incidencia normalizada con trazabilidad | [`ADR-18`](../ADR/ADR-18-unificacion-reportes-ciudadanos.md), [`ADR-19`](../ADR/ADR-19-exclusion-mutua-unificacion-reportes.md) | Implementado en `develop` |
| RF-4 | Funcional | Microservicio de datos externos (AEMET + EMT) con MongoDB propia y cron | [`ADR-17`](../ADR/ADR-17-microservicio-datos-externos-aemet-emt.md) | Implementado en `develop` |
| RF-5 | Funcional | Microservicio de auditoría con MongoDB, RabbitMQ, Outbox y rol `AUDITOR` | [`ADR-20`](../ADR/ADR-20-microservicio-auditoria-rabbitmq-mongodb.md) | Implementado en `develop` (perfil `audit`) |
| RF-6 | Funcional | Paginación en lecturas masivas y mapa por área visible | [`ADR-12`](../ADR/ADR-12-identificadores-publicos-uuid-y-versionado-api-v2.md), [`ADR-13`](../ADR/ADR-13-agrupacion-de-marcadores-en-el-mapa.md), [`ADR-14`](../ADR/ADR-14-contrato-de-lectura-de-listados-de-incidencias.md), [`ADR-15`](../ADR/ADR-15-representacion-compacta-del-mapa-y-carga-por-lote-de-ciudadanos.md), [`ADR-16`](../ADR/ADR-16-filtrado-del-mapa-sobre-el-contrato-ligero.md) | Implementado en `develop` |
| RF-7 | Funcional | UUID público común entre Core, broker y microservicios | [`ADR-12`](../ADR/ADR-12-identificadores-publicos-uuid-y-versionado-api-v2.md), [`ADR-20`](../ADR/ADR-20-microservicio-auditoria-rabbitmq-mongodb.md) | Implementado en `develop` |
| RF-8 | Funcional | API documentada con OpenAPI/Swagger y `docs/api.md` actualizado | [`ADR-24`](../ADR/ADR-24-documentacion-openapi-swagger.md) | Propuesto; pendiente Issue #129 |
| RQ-1 | Calidad | Resiliencia y degradación controlada ante fallos de dependencias | [`ADR-11`](../ADR/ADR-11-activos-urbanos-contexto-externo-y-resiliencia.md), [`ADR-17`](../ADR/ADR-17-microservicio-datos-externos-aemet-emt.md), [`ADR-20`](../ADR/ADR-20-microservicio-auditoria-rabbitmq-mongodb.md), [`ADR-21`](../ADR/ADR-21-almacenamiento-externo-cloudinary.md), [`ADR-25`](../ADR/ADR-25-observabilidad-integral-y-resiliencia-aislada.md) | Base implementada; aislamiento total y métricas de circuitos pendientes Issue #136 |
| RQ-2 | Calidad | Observabilidad con métricas, dashboards y logs JSON correlacionados | [`ADR-25`](../ADR/ADR-25-observabilidad-integral-y-resiliencia-aislada.md) | Base implementada; targets RabbitMQ/microservicios, dashboards y logs JSON/MDC pendientes Issues #133 y #134 |
| RQ-3 | Calidad | Caché de KPIs del Dashboard Operativo con aislamiento RBAC | [`ADR-23`](../ADR/ADR-23-cache-kpis-dashboard-operativo-caffeine.md) | Implementado en rama `feature/022`; pendiente integración |
| RQ-4 | Calidad | Despliegue documentado en AWS capa gratuita | [`ADR-26`](../ADR/ADR-26-despliegue-aws-capa-gratuita.md) | Propuesto; pendiente Issue #128 |
| RC-1 | Restricción | Motores de datos conocidos y arquitectura proporcional | PostgreSQL + dos MongoDB; Caffeine local, sin Redis | Implementado / decidido |

## 5. Arquitectura final y dependencias

```mermaid
flowchart LR
    Browser["Navegador (React 19 + Vite)"]

    subgraph Core["Backend Core (Spring Boot)"]
        API["API REST v2 + OpenAPI/Swagger"]
        Cache["Caché Caffeine de KPIs (Spring Cache)"]
        Outbox["Outbox de auditoría (PostgreSQL)"]
    end

    ExtMS["external-data-service (Spring Boot)"]
    AuditMS["audit-service (Spring Boot)"]
    Broker["RabbitMQ (exchange + cola + DLQ)"]

    PG[("PostgreSQL 16")]
    MongoExt[("MongoDB datos externos")]
    MongoAudit[("MongoDB auditoría")]

    Cloudinary["Cloudinary (imágenes)"]
    AEMET["AEMET + Open Data EMT"]
    Malaga["Málaga Open Data / Nominatim"]

    Obs["Prometheus + Grafana + node-exporter"]

    Browser -->|"HTTPS / JSON / Bearer JWT"| API
    Browser -->|"HTTPS / JSON / Bearer JWT"| AuditMS
    API --> Cache
    API --> PG
    API -->|"Outbox"| Outbox
    Outbox -->|"Eventos con UUID"| Broker
    Broker -->|"Consumo idempotente"| AuditMS
    API -->|"X-Internal-Api-Key"| ExtMS
    API -->|"Subida / borrado"| Cloudinary
    API -->|"Bajo demanda"| Malaga
    ExtMS --> MongoExt
    ExtMS -->|"Cron AEMET / EMT"| AEMET
    AuditMS --> MongoAudit

    Obs -.->|"Scrape /actuator/prometheus"| API
    Obs -.->|"Scrape /actuator/prometheus"| ExtMS
    Obs -.->|"Scrape /actuator/prometheus"| AuditMS
    Obs -.->|"Métricas broker"| Broker
```

**Dependencias externas:** OpenStreetMap/Leaflet, Málaga Open Data, Nominatim, Open-Meteo, AEMET OpenData, Open Data EMT Málaga y Cloudinary.

**Despliegue:** Docker Compose para desarrollo/pruebas local; despliegue objetivo en una instancia EC2 de capa gratuita con Docker Compose según `ADR-26` (pendiente de ejecución y evidencias en la Issue #128).

## 6. Decisiones arquitectónicas finales

El índice completo está en [`docs/ADR/README.md`](../ADR/README.md). La serie normalizada va de `ADR-01` a `ADR-26` sin identificadores duplicados.

| Área | Decisiones principales | ADR |
|---|---|---|
| Persistencia y modelo | Enums con VARCHAR/CHECK, trazabilidad relacional, UUID público y v2, reporte ciudadano separado, exclusión mutua en BD | `ADR-01`, `ADR-05`, `ADR-12`, `ADR-18`, `ADR-19` |
| Seguridad | JWT stateless, BCrypt, RBAC, rol `AUDITOR`, clave interna entre Core y external-data | `ADR-02`, `ADR-12`, `ADR-20` |
| API y contratos | DTOs/mappers, paginación ligera, agrupación de marcadores, DTO compacto, filtrado del mapa, API dedicada de Dashboard, OpenAPI/Swagger | `ADR-03`, `ADR-12` a `ADR-16`, `ADR-22`, `ADR-24` |
| Cartografía y UX | Leaflet/OpenStreetMap, geolocalización nativa | `ADR-04`, `ADR-07` |
| Ciclo de vida y analítica | Asignación multidepartamental, analítica/SLA, notificaciones y duplicados | `ADR-08`, `ADR-09`, `ADR-10` |
| Integraciones externas | Datos Abiertos Málaga y degradación controlada, activos/contexto con Circuit Breaker, microservicio AEMET/EMT, Cloudinary | `ADR-06`, `ADR-11`, `ADR-17`, `ADR-21` |
| Mensajería y auditoría | RabbitMQ + MongoDB + Outbox + DLQ + `AUDITOR` | `ADR-20` |
| Rendimiento y caché | Caché local Spring Cache + Caffeine para KPIs con aislamiento RBAC | `ADR-22`, `ADR-23` |
| Observabilidad y resiliencia | Prometheus/Grafana/métricas de microservicios y RabbitMQ, logs JSON con MDC, Circuit Breakers aislados y métricas | `ADR-25` |
| Despliegue | AWS capa gratuita con EC2 + Docker Compose, crónica versionada | `ADR-26` |

## 7. Diseño final por bloques

### 7.1. Backend Core

- API REST v2 con identificadores públicos UUID (`ADR-12`), autenticación JWT stateless y RBAC (`ADR-02`), DTOs y mappers desacoplados (`ADR-03`).
- Módulo de incidencias con paginación aditiva/obligatoria, mapa por *Bounding Box*, clusters en servidor y DTO ligero sin PII (`ADR-13` a `ADR-16`).
- Unificación de reportes ciudadanos mediante `Incident` + `CitizenReport` y exclusión mutua en base de datos (`ADR-18`, `ADR-19`).
- Publicación de eventos de auditoría en `audit_outbox` dentro de la transacción de negocio y reenvío programado a RabbitMQ (`ADR-20`).
- Almacenamiento de imágenes en Cloudinary mediante `CloudinaryStorageService` con validaciones, compensación y Circuit Breaker dedicado (`ADR-21`).
- Dashboard Operativo bajo `/api/v2/dashboard/operational/**` con KPIs, mapa, listado y detalle aislados por rol (`ADR-22`), y caché local de KPIs con Caffeine, TTL y invalidación tras commit (`ADR-23`).

### 7.2. `external-data-service`

Microservicio Spring Boot independiente con MongoDB 7 propia (`ADR-17`): ingesta programada de AEMET y catálogo/estimaciones EMT, política de frescura para EMT, índices geoespaciales para paradas y API de solo lectura consumida por el Core con cabecera `X-Internal-Api-Key`. Si un proveedor falla, se sirve el último dato válido persistido o un bloque vacío sin bloquear el flujo de incidencias.

### 7.3. `audit-service`

Microservicio Spring Boot independiente con MongoDB propia (`ADR-20`): consume eventos desde RabbitMQ con idempotencia por `eventId`, persiste eventos *append-only* con índice por `incidentPublicId` y `occurredAt`, no expone escritura y aplica JWT con roles `AUDITOR`/`ADMIN`. Su salida de logs es JSON ECS con `eventId` e `incidentPublicId` en MDC.

### 7.4. Mensajería, consistencia y auditoría

- Exchange `urbanpulse.audit.exchange`, cola durable `urbanpulse.audit.queue`, DLX/DLQ `urbanpulse.audit.dlx`/`urbanpulse.audit.dlq`.
- Eventos relevantes: creación de incidencia, cambio de estado, cambio de prioridad, asignación/reasignación y unificación de reportes.
- Si RabbitMQ o Auditoría caen, el Core sigue operando y el Outbox reintenta la publicación; los mensajes inválidos se aíslan en DLQ.

### 7.5. Cloudinary y adjuntos

- Validación de tipo JPEG/PNG y tamaño máximo 5 MB en el backend; subida mediante SDK oficial y persistencia de URL segura + `cloudinary_public_id`.
- Borrado remoto previo al borrado en base de datos y compensación si falla la persistencia tras una subida correcta; `/uploads/**` se conserva temporalmente en solo lectura para históricos mientras se migra.

### 7.6. Dashboard Operativo y caché

- API v2 dedicada con seis KPIs, mapa de clusters, listado paginado y detalle en solo lectura, con `OPERATOR`/`ADMIN` compartiendo ámbito global y `TECHNICIAN` aislado por asignación activa (`ADR-22`).
- Caché local Caffeine (`ADR-23`) encapsulada tras Spring Cache, con clave normalizada, TTL de 60 s, tamaño máximo de 500 entradas, invalidación tras escrituras relevantes y métricas Micrometer (`cache_gets_total`, `cache_evictions_total`, `cache_size`). Se excluye texto libre de la clave.

### 7.7. OpenAPI y documentación de API

- Integración de `springdoc-openapi` en los tres servicios Spring Boot, con `/v3/api-docs` y Swagger UI, esquema Bearer JWT y anotaciones de endpoints/DTOs (`ADR-24`).
- `docs/api.md` se mantiene como índice funcional actualizado de la API v2 y enlaza a la especificación generada.

### 7.8. Observabilidad y resiliencia

- **Base actual:** Actuator/Micrometer y `/actuator/prometheus` en Backend y `audit-service`; Prometheus scrapea Backend, `audit-service` y node-exporter; Grafana aprovisiona `node-exporter-full.json`; `audit-service` emite logs JSON ECS; Circuit Breaker disponible en integraciones externas y Cloudinary.
- **Estado final (`ADR-25`):** Prometheus scrapea también `external-data-service` y RabbitMQ; Grafana incorpora dashboards de JVM/HTTP, Circuit Breakers y RabbitMQ; los tres servicios emiten logs JSON con `correlationId` e `incidentPublicId` en MDC y propagan cabeceras de correlación; cada dependencia externa tiene timeout corto y Circuit Breaker independiente con métricas de estado, fallos y llamadas.
- **Degradación controlada:** las caídas de AEMET/EMT, `external-data-service`, Cloudinary, RabbitMQ o Auditoría nunca bloquean el alta ni la consulta de incidencias.

### 7.9. Despliegue

- **Local/pruebas:** `docker-compose.yml` con PostgreSQL, `external-mongo`, `rabbitmq`, `mongo-audit`, `audit-service` (perfil `audit`), node-exporter, Prometheus y Grafana; el Backend y el frontend se ejecutan en desarrollo o contenedores de aplicación.
- **AWS (`ADR-26`, propuesto):** instancia EC2 de capa gratuita con Docker Compose para toda la arquitectura, volumen EBS persistente, variables de entorno/secretos fuera de las imágenes, Security Group restringido, Cloudinary para imágenes y crónica versionada `docs/aws-deployment-chronicle.md` con cronología, obstáculos, costes y limitaciones.

## 8. Comportamiento ante fallos y resiliencia

| Escenario de fallo | Comportamiento final | Mecanismo |
|---|---|---|
| AEMET u Open Data EMT no responde o falla la ingesta | Se mantiene el último dato válido en MongoDB con su fecha; EMT descarta datos mayores de 5 minutos; el Core recibe bloque vacío si procede | Ingesta `@Scheduled`, persistencia local, política de frescura y degradación controlada (`ADR-17`) |
| `external-data-service` caído | El alta y consulta de incidencias continúa sin contexto externo | Timeout corto + Circuit Breaker en el Core (`ADR-11`, `ADR-17`, `ADR-25`) |
| Cloudinary no responde o falla | La incidencia se mantiene; la operación de imagen devuelve error controlado y se aplica compensación/borrado idempotente | Timeout + Circuit Breaker dedicado + fallback (`ADR-21`, `ADR-25`) |
| RabbitMQ caído | El Core no pierde eventos y sigue operando; los pendientes se reenvían al volver | Tabla `audit_outbox` + publicador programado (`ADR-20`) |
| `audit-service` caído | RabbitMQ retiene los eventos en cola durable; al volver se consumen de forma idempotente | Cola durable + DLQ + índice único `eventId` (`ADR-20`) |
| Málaga Open Data / Nominatim falla | El enriquecimiento contextual se omite sin bloquear la incidencia | Degradación controlada + Circuit Breaker (`ADR-06`, `ADR-11`, `ADR-25`) |
| Dependencia aislada degradada | El resto de integraciones no se ve afectado y el estado es observable | Circuit Breakers independientes + métricas Micrometer (`ADR-25`, Issue #136) |

## 9. Seguridad y operación

- **JWT stateless compartido** entre Backend y `audit-service` con el mismo secreto; RBAC estricto con roles `CITIZEN`, `OPERATOR`, `TECHNICIAN`, `ANALYST`, `ADMIN` y `AUDITOR`.
- `audit-service` restringe su API a `AUDITOR` y `ADMIN`; el Core mantiene el acceso de `AUDITOR` en modo solo lectura a incidencias y mapa y deniega escrituras.
- `external-data-service` no se expone como API pública: el Core lo consume con `X-Internal-Api-Key` y la clave se configura por entorno.
- Secretos (JWT, Cloudinary, RabbitMQ, MongoDB, AEMET, clave interna) fuera del código y de las imágenes; configuración por variables de entorno (12-Factor).
- Logs sin contraseñas, tokens ni datos personales de terceros; los eventos de auditoría solo incluyen identificadores y datos básicos del actor.
- Operación con healthchecks, perfiles de arranque, migración/actualización por etiquetas de imagen y rollback documentado en `docs/deployment.md`.

## 10. Estado de implantación y trazabilidad (2026-12-29)

| Bloque | Estado | Evidencia / seguimiento |
|---|---|---|
| Backend Core v2, UUID, paginación, mapa ligero, unificación de reportes | Implementado | Código y tests en `Backend/`, ADR-12 a ADR-19, features 013/015/017 |
| `external-data-service` con MongoDB, AEMET/EMT y API interna | Implementado | `external-data-service/`, ADR-17, feature 019 |
| `audit-service`, RabbitMQ, MongoDB, Outbox y DLQ | Implementado | `audit-service/`, `Backend` Outbox, ADR-20, feature 018 |
| Cloudinary y resiliencia de adjuntos | Implementado | `CloudinaryStorageService`, ADR-21, feature 020 |
| Dashboard Operativo y caché Caffeine | Pendiente de integración | Ramas `feature/016-dashboard-operativo-operadores-tecnicos` y `feature/022-cache-kpis-dashboard-operativo`; ADR-22 y ADR-23 |
| OpenAPI/Swagger y `docs/api.md` | Propuesto | ADR-24, Issue #129 |
| Completar Prometheus/Grafana, logs JSON/MDC y Circuit Breakers aislados | Parcial / propuesto | ADR-25, Issues #133, #134 y #136 |
| Pruebas `k6` de arquitectura final y comparativa | Pendiente | Issue #132 |
| Despliegue en AWS capa gratuita y crónica | Propuesto / pendiente | ADR-26, Issue #128 |
| Actualización general de README, C4, `.env.example`, guías y LICENSE | Pendiente | Issue #130 |

## 11. Estrategia de verificación

| Área | Cómo se valida | Evidencia esperada |
|---|---|---|
| Funcional y RBAC | Tests unitarios, de integración y de controlador; pruebas de permisos por rol | `mvn test`, `npm test`, `npm run lint` en verde |
| Persistencia y consistencia | Tests de Outbox, idempotencia por `eventId`, exclusión mutua, índices y mappers | Tests de `AuditOutboxAndPublisherTest`, `AuditEventListener`, `CitizenReportService` |
| Resiliencia | Simulación de caída/timeout de proveedores y servicios; verificación de degradación y fallback | Tests de CircuitBreaker, Cloudinary y contexto externo; pruebas de caída con `k6` |
| Rendimiento y caché | Pruebas `k6` sobre endpoints v2 paginados, mapa y KPIs; medición antes/después de Caffeine | Informe comparativo baseline vs final (Issue #132) y métricas de caché |
| Observabilidad | Scraping correcto de todos los targets, dashboards aprovisionados y logs JSON con MDC correlacionado | Prometheus, Grafana y logs de los tres servicios |
| Despliegue AWS | Ejecución o intento real documentado con comandos, errores, soluciones, costes y limitaciones | `docs/aws-deployment-chronicle.md` y ADR-26 actualizado |

## 12. Decisiones cerradas y riesgos residuales

| Punto | Resolución final | Referencia |
|---|---|---|
| Unificación de reportes | Automática optimista con revisión posterior del operador y exclusión mutua en BD | `ADR-18`, `ADR-19` |
| KPIs del Dashboard Operativo | Seis indicadores operativos definidos en la API dedicada, con aislamiento RBAC | `ADR-22`, feature 016 |
| Permisos del rol `AUDITOR` | Acceso al módulo de auditoría (`AUDITOR`/`ADMIN`) y lectura de incidencias/mapa en el Core sin escritura | `ADR-20` |
| Estrategia de caché | Caffeine local con Spring Cache; sin Redis en la arquitectura base | `ADR-23` |
| R-1 (experiencia del equipo) | Stack homogéneo Spring Boot + Docker Compose, contratos documentados y ADR por decisión | `ADR-17`, `ADR-20`, `ADR-26` |
| R-2 (límites de proveedores) | Ingesta programada, persistencia local, caché local y degradación controlada | `ADR-11`, `ADR-17`, `ADR-21` |
| R-3 (caché local no distribuida) | Aceptada para instancia única; Redis solo si se escala horizontalmente en el futuro | `ADR-23` |
| R-4 (límites de AWS capa gratuita) | Aceptados y a documentar con evidencias reales en la crónica de despliegue | `ADR-26`, Issue #128 |

## 13. Revisión y resultado

- **Estado:** documento final de arquitectura de UrbanPulse para la release `1.0.0`; se elimina la marca de versión preliminar.
- **Resolución:** arquitectura, decisiones y requisitos de finalización consolidados y trazados a los ADR `ADR-01` a `ADR-26`. Las tareas de implementación o integración que aún no están en `develop` se gestionan en sus issues y ramas correspondientes, sin alterar las decisiones aquí registradas.
- **Mantenimiento:** cualquier cambio futuro en estas decisiones deberá reflejarse en un nuevo ADR o en la actualización del ADR vigente, manteniendo la numeración única y los enlaces relativos.

## Checklist de aprobación

- [x] Problema y alcance delimitados.
- [x] Requisitos funcionales y de calidad con decisión y estado de implantación.
- [x] Alternativas comparadas y justificadas en los ADR enlazados.
- [x] Arquitectura final, persistencia, mensajería, caché, OpenAPI, observabilidad/resiliencia y AWS documentados.
- [x] ADR duplicados saneados y ADR faltantes creados (`ADR-23` a `ADR-26`).
- [x] Riesgos residuales y cuestiones abiertas convertidos en decisiones o seguimiento explícito.
- [x] Sin marca de estado preliminar en este documento.
