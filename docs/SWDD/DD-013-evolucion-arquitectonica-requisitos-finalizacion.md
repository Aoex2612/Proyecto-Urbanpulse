# DD-013 — Diseño preliminar de los requisitos de finalización de UrbanPulse

| Metadato | Valor |
|---|---|
| Estado | Borrador (versión preliminar para revisión) |
| Autoría | Equipo UrbanPulse (Bulbaseros) |
| Fecha / última revisión | 2026-12-02 |
| Iteración | Requisitos de finalización |
| Revisores | Cliente / Profesorado y equipo UrbanPulse |
| Enlaces | [Arquitectura actual](../architecture.md), [ADR-12 (UUID v2)](../ADR/ADR-12-identificadores-publicos-uuid-y-versionado-api-v2.md), [PR #98 (Paginación y mapa ligero)](https://github.com/Aoex2612/Proyecto-Urbanpulse/pull/98) |

## 1. Resumen ejecutivo

Para abordar los requisitos de finalización, proponemos evolucionar el monolito actual de UrbanPulse (Spring Boot + PostgreSQL) hacia una arquitectura sencilla con **dos microservicios nuevos** (**Datos Externos** y **Auditoría**), desacoplados mediante **RabbitMQ** como broker de eventos, usando solo dos motores de base de datos que el equipo conoce (**PostgreSQL** en el Core y **MongoDB** en los dos nuevos microservicios) y **Cloudinary** para imágenes. En Datos Externos, **MongoDB actúa directamente como copia local/caché persistente** renovada por tareas periódicas (*cron*), evitando introducir Redis salvo que las pruebas de carga demuestren necesidad real. Además, se incorporan la **unificación de reportes ciudadanos** con trazabilidad, un **dashboard para operadores y técnicos**, **paginación** en todas las lecturas masivas (adaptando el mapa por área visible) y **logs estructurados** sobre el entorno actual de observabilidad (`k6`, `Micrometer`, `Prometheus`, `Grafana`).

## 2. Contexto y problema

- **Situación actual:** Backend monolítico en Spring Boot con una única PostgreSQL, fotos guardadas en disco local (`uploads/`), auditoría limitada a una tabla `status_changes` dentro del monolito, contexto externo acoplado (Open-Meteo y barrios bajo demanda, sin AEMET ni paradas de autobús) y duplicados gestionados únicamente marcándolos como `REJECTED`. En `develop` ya existen el `UUID` público (`ADR-12`) y la base de observabilidad (`Prometheus`, `Grafana`, `Micrometer`, `k6`).
- **Problema:** Los requisitos de finalización exigen aislar Datos Externos y Auditoría en microservicios con bases de datos independientes, subir imágenes a un servicio externo, unificar reportes repetidos sin perder trazabilidad, añadir el rol `AUDITOR` con su dashboard, paginar todas las lecturas masivas sin romper el mapa y garantizar resiliencia ante caídas.
- **Motivación:** Plasmar en esta versión preliminar las decisiones de diseño de alto nivel para su revisión y validación por el cliente antes de consolidar la implementación definitiva.

## 3. Objetivos, no objetivos y alcance

**Objetivos**
- **O1.** Integrar un **Dashboard operativo** (mapa + indicadores generales + filtros) para operadores y técnicos.
- **O2.** Externalizar el almacenamiento de imágenes a **Cloudinary**.
- **O3.** Unificar múltiples **reportes ciudadanos** en una única **incidencia normalizada** conservando su trazabilidad.
- **O4.** Crear el **Microservicio de Datos Externos** (BD independiente en MongoDB) con **AEMET** y **paradas de autobús** actualizados periódicamente (*cron*).
- **O5.** Crear el **Microservicio de Auditoría** (BD independiente en MongoDB) alimentado vía **RabbitMQ**, con nuevo rol **`AUDITOR`** y dashboard para `AUDITOR` y `ADMIN`.
- **O6.** Aplicar **paginación** en todos los REST de lectura masiva (incluido el mapa), mantener el **UUID** entre microservicios, diseñar **resiliencia ante fallos** y completar la **observabilidad**.

**No objetivos (en esta versión preliminar)**
- Detallar contratos JSON definitivos, migraciones SQL ni código de bajo nivel.
- Incorporar una capa de caché adicional en memoria (Redis) desde el inicio; solo se añadirá si las pruebas con `k6` evidencian un cuello de botella real.
- Migrar fuera de Docker Compose (no se contempla Kubernetes en esta fase).

**Dentro del alcance:** Core Backend, Microservicio Datos Externos, Microservicio Auditoría, RabbitMQ, Cloudinary, PostgreSQL, MongoDB, Frontend (dashboards y mapa) y stack de observabilidad.
**Fuera del alcance:** Otros datasets municipales distintos a barrios (que siguen bajo demanda) y paradas de autobús; notificaciones SMS/Push nativas.

## 4. Requisitos y drivers arquitectónicos

| ID | Tipo | Necesidad | Evidencia esperada | Prioridad |
|---|---|---|---|---|
| RF-1 | Funcional | Dashboard para operadores y técnicos con mapa, indicadores generales y filtros | Vista unificada accesible a `OPERATOR` y `TECHNICIAN` | Alta |
| RF-2 | Funcional | Servicio externo para subir imágenes de incidencias | Imágenes alojadas en Cloudinary y URL guardada en BD | Alta |
| RF-3 | Funcional | Unificación de reportes de distintos ciudadanos en una incidencia normalizada con trazabilidad | Varios reportes vinculados a 1 incidencia manteniendo autor y evidencias | Alta |
| RF-4 | Funcional | Microservicio de datos externos (AEMET + paradas de autobús) con BD propia y actualización periódica | Servicio independiente con MongoDB propia y *cron* de actualización | Alta |
| RF-5 | Funcional | Microservicio de auditoría con BD propia, dashboard y nuevo rol `AUDITOR` | Servicio independiente con MongoDB propia; dashboard solo para `AUDITOR` y `ADMIN` | Alta |
| RF-6 | Funcional | Paginación en todos los endpoints REST de lectura masiva | Respuesta paginada por defecto en listados y mapa por zona visible | Alta |
| RF-7 | Funcional | UUID de incidencia para trazabilidad entre microservicios | Mismo `public_id` (UUID) en Core, broker, Auditoría y Datos Externos | Alta |
| RQ-1 | Calidad | Fiabilidad y resiliencia ante caída de externos o microservicios | Caída de externos/microservicios no bloquea el alta de incidencias | Alta |
| RQ-2 | Calidad | Observabilidad (`k6`, `Micrometer`, logs estructurados, `Prometheus`, `Grafana`) | Métricas de servicios, logs JSON y pruebas `k6` en entorno local | Alta |
| RC-1 | Restricción | Uso de bases de datos conocidas por el equipo y arquitectura proporcional al problema | Stack PostgreSQL y MongoDB (Redis solo si se justifica tras medir) | Alta |

## 5. Arquitectura actual y dependencias

- **Arquitectura actual:** Monolito Spring Boot + PostgreSQL 16 + SPA React ([`docs/architecture.md`](../architecture.md)), con observabilidad inicial en `docker-compose.yml` (`Prometheus`, `Grafana`, `k6`).
- **Dependencias:** OpenStreetMap/Leaflet, Málaga Open Data (barrios bajo demanda), y nuevas dependencias externas previstas: **Cloudinary**, **AEMET OpenData** y **Open Data de paradas de autobús (EMT Málaga)**.

## 6. Alternativas consideradas

### 6.1. Bases de datos por microservicio y estrategia de caché
| Alternativa | Descripción | Ventajas | Inconvenientes |
|---|---|---|---|
| **A (Elegida)** | **PostgreSQL** (Core) + **MongoDB** (Datos Externos) + **MongoDB** (Auditoría), sin Redis inicial | Cada BD encaja con sus datos: SQL relacional para el negocio principal; **MongoDB** para documentos GeoJSON (paradas con consultas por proximidad), datos de AEMET (actuando ya como copia local/caché renovada por *cron*) y registros *append-only* de auditoría. Reduce componentes en Docker Compose y usa solo BDs conocidas por el equipo. | Si las consultas de contexto o KPIs bajo alta carga fuesen lentas, habría que añadir Redis más adelante. |
| B | Añadir **Redis** desde el inicio como caché intermedia en Datos Externos | Menor latencia de lectura en memoria frente a disco. | Complejidad prematura: el *cron* ya evita llamadas en vivo a AEMET/Open Data y MongoDB resuelve las lecturas rápidas de forma nativa. Se deja como evolución solo si `k6` demuestra necesidad. |
| C | Todo en 3 instancias separadas de PostgreSQL | Un único motor de BD. | Menos flexible para eventos de auditoría con estructura variable y consultas geoespaciales sin añadir PostGIS. |

### 6.2. Broker de eventos (Core → Auditoría)
| Alternativa | Descripción | Ventajas | Inconvenientes |
|---|---|---|---|
| **A (Elegida)** | **RabbitMQ** | Muy sencillo de integrar con Spring Boot (`spring-boot-starter-amqp`), colas duraderas y *Dead Letter Queue* de serie, y **panel web visual** muy útil al ser nuestra primera vez usando un broker. | Añade un contenedor más al despliegue. |
| B | **Redis Streams** | Evitaría RabbitMQ si ya se usara Redis. | Al no incluir Redis inicialmente, obligaría a añadirlo igualmente y ofrece una gestión más manual de reintentos y cola de errores. |
| C | Llamadas REST directas Core → Auditoría | Sin broker. | Si Auditoría cae o va lento, afecta directamente al Core o se pierden registros. |

### 6.3. Servicio externo de imágenes
| Alternativa | Descripción | Ventajas | Inconvenientes |
|---|---|---|---|
| **A (Elegida)** | **Cloudinary** | Muy fácil de configurar (SDK oficial y 3 variables de entorno), capa gratuita suficiente, URLs seguras con CDN y validaciones mantenidas en el backend. | Dependencia de un servicio externo y su cuota gratuita. |
| B | AWS S3 / MinIO | Muy potente y estándar cloud. | Más complejo de configurar (buckets, permisos y políticas) para una primera integración. |
| C | Disco local / BLOB en PostgreSQL | Sin externos. | No cumple el requisito y no escala en contenedores. |

### 6.4. Paginación en el mapa
| Alternativa | Descripción | Ventajas | Inconvenientes |
|---|---|---|---|
| **A (Elegida)** | **Filtro por zona visible (*Bounding Box*) + paginación** (más agrupación visual/*clustering*) | Cumple la paginación en lecturas masivas sin descargar toda la ciudad de golpe y **evita perder incidencias** de la zona que se está mirando. | Lanza nuevas consultas al mover/hacer zoom (controlado con *debounce*). |
| B | Paginación plana global (página 1, 2, 3...) sin zona | Sencilla en backend. | Inviable en un mapa: cortaría pines arbitrariamente y ocultaría incidencias pasadas de la zona visible. |

### 6.5. Unificación de reportes ciudadanos
| Alternativa | Descripción | Ventajas | Inconvenientes |
|---|---|---|---|
| **A (Elegida)** | Separar **Reporte Ciudadano** (N) vinculado a **Incidencia Normalizada** (1) | Conserva trazabilidad de quién reportó, sus fotos y notifica a todos los afectados sin duplicar trabajo operativo. | Requiere evolucionar el modelo actual de duplicados. |
| B | Mantener rechazo de duplicados (`REJECTED`) | Sin cambios. | No cumple el requisito de unificación ni trazabilidad. |

**Elección global:** Se priorizan **simplicidad evolutiva** (introducir solo las piezas necesarias —como evitar Redis hasta medir con `k6`—), **facilidad de adopción** (primera experiencia con microservicios, Cloudinary y RabbitMQ) y **tecnologías conocidas** (PostgreSQL y MongoDB).

## 7. Diseño propuesto

### 7.1. Visión general (C4 Contenedores simplificado)

```mermaid
flowchart LR
    Frontend["Frontend React (Mapa, Dashboard Ops/Tec y Dashboard Auditoria)"]
    Core["Core Backend (Spring Boot)"]
    ExtMS["MS Datos Externos (AEMET + Paradas Bus + Cron)"]
    AuditMS["MS Auditoria (Eventos + API Dashboard)"]
    Broker["Broker (RabbitMQ)"]

    PG[("PostgreSQL (Core)")]
    MongoExt[("MongoDB (Datos Externos)")]
    MongoAudit[("MongoDB (Auditoria)")]

    Cloudinary["Cloudinary (Imagenes)"]
    AEMET["AEMET + OpenData Paradas"]
    Barrios["OpenData Barrios (Bajo demanda)"]

    Frontend --> Core
    Frontend --> AuditMS
    Core --> PG
    Core --> Cloudinary
    Core --> Barrios
    Core -->|"Consulta contexto"| ExtMS
    Core -->|"Publica eventos (UUID)"| Broker
    Broker -->|"Consume eventos"| AuditMS
    ExtMS --> MongoExt
    ExtMS -->|"Cron periodico"| AEMET
    AuditMS --> MongoAudit
```

### 7.2. Qué se hace en cada bloque (alto nivel)

- **Dashboard para operadores y técnicos:** Vista operativa con mapa interactivo, indicadores generales (activas, pendientes de validar, en progreso, críticas/SLA, resueltas) y filtros combinables (estado, prioridad, categoría, distrito, fechas y *"Mis asignadas"* para técnicos). Se habilitará acceso a los KPIs también para el rol `TECHNICIAN`.
- **Imágenes en Cloudinary:** El backend recibe la foto, mantiene las validaciones actuales (JPEG/PNG, máx. 5 MB), la sube a Cloudinary y guarda solo la URL segura y metadatos en PostgreSQL.
- **Unificación de reportes ciudadanos y trazabilidad:** Cada aviso ciudadano se registra como un **Reporte** (con autor, texto, fecha y fotos). Si ya existe una **Incidencia Normalizada** equivalente en la misma zona/tiempo/categoría, el reporte se vincula a ella en lugar de crearse o rechazarse aparte. Así se conoce cuántas personas reportan cada incidencia, se conservan todas las evidencias y cada ciudadano puede seguir su estado sin ver datos personales de otros vecinos.
- **Microservicio de Datos Externos:** Servicio independiente con **MongoDB**. Mediante tareas programadas (*cron*), descarga y normaliza periódicamente el tiempo de **AEMET** y el catálogo de **paradas de autobús** (Open Data), guardándolos en MongoDB. De este modo, **MongoDB funciona a la vez como almacenamiento independiente y caché local renovada periódicamente**, respondiendo rápido y sin depender en vivo de las APIs externas. Los barrios/distritos siguen consultándose bajo demanda como hasta ahora.
- **Microservicio de Auditoría y rol `AUDITOR`:** Servicio independiente con **MongoDB** que escucha eventos desde **RabbitMQ** (creación, cambios de estado, prioridad, asignaciones, unificaciones), guardando siempre el **UUID** de la incidencia, el cambio y el usuario actor. Se añade el rol **`AUDITOR`** y un dashboard de análisis accesible únicamente para **`AUDITOR`** y **`ADMIN`**.
- **Paginación y UUID:** Todos los endpoints REST de lectura masiva pasarán a devolver respuesta paginada por defecto; el mapa consultará por **área visible (*Bounding Box*) + paginación** manteniendo el DTO ligero de la PR #98. El `public_id` (UUID) ya existente (`ADR-12`) sirve como identificador común entre todos los microservicios.

### 7.3. Fiabilidad y resiliencia (qué pasa si algo falla)

- **Si cae AEMET o el portal Open Data de paradas:** Como la ingesta se hace por *cron*, si una actualización falla se reintenta en el siguiente ciclo y el microservicio sigue sirviendo el **último dato válido guardado en MongoDB** con su fecha de actualización.
- **Si cae el Microservicio de Datos Externos:** Timeouts cortos y *Circuit Breaker* dedicado en el Core; la incidencia se crea y consulta igualmente sin contexto externo (*degradación controlada*), sin bloquear nunca al ciudadano.
- **Si cae Cloudinary:** Timeout y *Circuit Breaker* propios; la incidencia se registra igualmente y se devuelve un aviso controlado para reintentar la foto.
- **Si cae Auditoría:** **RabbitMQ** guarda los eventos de forma duradera en cola y los entrega cuando Auditoría vuelva a estar disponible (con *Dead Letter Queue* para mensajes erróneos). El Core sigue funcionando con normalidad.
- **Si cae RabbitMQ:** El Core registra los eventos pendientes localmente en PostgreSQL (*Outbox* simple) para reenviarlos cuando vuelva la conexión, sin detener la operativa o si lo vemos un poco complicado el patrón Outbox buscaremos otro patrón que nos pueda servir.

### 7.4. Seguridad, operación y observabilidad (resumen)

- **Seguridad:** Validación del mismo JWT *stateless* en todos los microservicios, control RBAC estricto (`AUDITOR` y `ADMIN` para auditoría) y claves de Cloudinary/AEMET/BDs en variables de entorno (`.env`).
- **Observabilidad:** Sobre el entorno ya montado (`Prometheus`, `Grafana`, `Micrometer`, `k6`), se añadirán métricas de los nuevos microservicios y de RabbitMQ, nuevos paneles en Grafana y **logs estructurados en formato JSON** con el UUID de la incidencia.
- **Despliegue:** Todo orquestado con Docker Compose y herramientas gratuitas / *open source*. *(Contratos exactos, diseño detallado de tablas/colecciones y posibles optimizaciones como Redis se concretarán en iteraciones posteriores según los resultados medidos).*

## 8. Decisiones y trade-offs

| Decisión | Beneficio | Coste | ¿Requiere ADR? |
|---|---|---|---|
| Dos nuevos microservicios (Datos Externos y Auditoría) con BD propia | Aislamiento de fallos y cumplimiento de requisitos | Más servicios que desplegar y mantener | Sí (en fase detallada) |
| PostgreSQL + MongoDB (sin Redis inicial) | Ajuste a cada tipo de dato con solo 2 motores conocidos; MongoDB cubre el cacheo periódico | Si `k6` detecta lentitud bajo mucha carga, habrá que incorporar Redis después | Sí (en fase detallada) |
| RabbitMQ como broker | Desacoplamiento, durabilidad y panel visual fácil para empezar | Un contenedor adicional | Sí (en fase detallada) |
| Cloudinary para imágenes | Muy rápido de configurar y sin disco local | Dependencia de servicio externo | Sí (en fase detallada) |
| Mapa por *Bounding Box* + paginación | Paginación real sin ocultar incidencias | Peticiones al mover el mapa (con *debounce*) | Sí (actualiza ADR-13/14) |

## 9. Plan de implementación (tentativo)

1. Revisión de esta versión preliminar y merge de la PR #98.
2. Core: añadir rol `AUDITOR`, unificación de reportes, Cloudinary y paginación por defecto (incluido mapa por *Bounding Box*).
3. Levantar Microservicio de Datos Externos (MongoDB + *cron* de AEMET y paradas de autobús).
4. Levantar RabbitMQ y Microservicio de Auditoría (MongoDB + publicación/consumo de eventos con UUID).
5. Frontend y observabilidad: Dashboard de operadores/técnicos, Dashboard de auditoría, logs JSON y pruebas `k6` + resiliencia (evaluando si hace falta añadir Redis).

## 10. Estrategia de verificación (preliminar)

| Área | Cómo se validará | Evidencia |
|---|---|---|
| Funcional y RBAC | Tests automáticos y pruebas de permisos (`AUDITOR`, `TECHNICIAN`, `OPERATOR`, `ADMIN`) | Tests CI en verde |
| Resiliencia | Apagar contenedores de Auditoría, Datos Externos o simular fallo de Cloudinary/AEMET en Docker Compose | El Core sigue creando incidencias; al volver Auditoría no se pierden eventos |
| Rendimiento y observabilidad | Pruebas `k6` sobre listados paginados, mapa y contexto + revisión en Grafana y logs JSON | Informes `k6`, paneles Grafana y trazas con UUID |

*(Nota: la latencia real y cuotas de Cloudinary/AEMET en producción solo pueden medirse completamente en despliegue cloud real frente a pruebas locales).*

## 11. Riesgos y cuestiones abiertas para la revisión

| ID | Tipo | Descripción | Seguimiento |
|---|---|---|---|
| Q-1 | Pregunta | Confirmar si la unificación de reportes ciudadanos se prefiere **automática** o **confirmada por el operador** | A concretar en la revisión del cliente |
| Q-2 | Pregunta | Confirmar los indicadores mínimos deseados en el **Dashboard de Operadores/Técnicos** y en el de **Auditoría** | A concretar en la revisión del cliente |
| Q-3 | Pregunta | Confirmar si el rol `AUDITOR` accede solo al módulo de auditoría o también a vistas de incidencias en solo lectura | A concretar en la revisión del cliente |
| H-1 | Hipótesis | MongoDB actualizado por *cron* ofrece latencia suficiente para Datos Externos sin necesitar Redis | Validar con pruebas de carga `k6`; añadir Redis solo si se incumple |
| R-1 | Riesgo | Primera experiencia del equipo con microservicios y RabbitMQ | Mantener diseño sencillo con Spring Boot + Docker Compose |
| R-2 | Riesgo | Límites de peticiones (*rate limit*) de AEMET o cuota gratuita de Cloudinary | Mitigado con *cron*, persistencia local en MongoDB y degradación controlada |

## 12. Revisión y resultado

- **Estado actual:** Versión preliminar entregada para revisión y validación del cliente.
- **Resolución:** Pendiente de feedback de revisión.

## Checklist de aprobación

- [x] Problema y alcance delimitados a alto nivel.
- [x] Requisitos principales recogidos sin inventar umbrales.
- [x] Alternativas comparadas y justificadas (BDs, estrategia sin Redis inicial, broker, imágenes, mapa y unificación).
- [x] Visión general, resiliencia y observabilidad coherentes.
- [x] Cuestiones abiertas e hipótesis explícitas para la revisión.
- [ ] Revisión técnica y validación formal realizadas.
