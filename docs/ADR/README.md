# Architectural Decision Records (ADR) de UrbanPulse

Índice único y cronológico de las decisiones de arquitectura del proyecto. Cada decisión tiene un identificador exclusivo, un único archivo fuente y enlaces relativos al resto de documentación.

- **Serie normalizada:** [ADR-01](ADR-01-persistencia-enums-jpa.md) a [ADR-27](ADR-27-12-factor-contenedores-y-configuracion-por-entorno.md), sin identificadores duplicados.
- **Plantilla:** [ADR-NN](ADR-NN.md).
- **Documento de arquitectura final:** [DD-013](../SWDD/DD-013-evolucion-arquitectonica-requisitos-finalizacion.md).
- **Índice de Design Docs:** [SWDD](../SWDD/README.md).

| ADR | Decisión | Estado |
|---|---|---|
| [ADR-01](ADR-01-persistencia-enums-jpa.md) | Persistencia de enums con VARCHAR y restricciones CHECK | Aceptado |
| [ADR-02](ADR-02-autenticacion-jwt-bcrypt-rbac.md) | Autenticación JWT stateless, BCrypt y RBAC | Aceptado |
| [ADR-03](ADR-03-desacoplamiento-dtos-mappers.md) | Desacoplamiento de DTOs y mappers | Aceptado |
| [ADR-04](ADR-04-cartografia-interactiva-leaflet-openstreetmap.md) | Cartografía interactiva con Leaflet y OpenStreetMap | Aceptado |
| [ADR-05](ADR-05-trazabilidad-inmutable-auditoria-estados.md) | Trazabilidad inmutable de cambios de estado | Aceptado |
| [ADR-06](ADR-06-integracion-datos-abiertos-malaga-degradacion-controlada.md) | Integración con Datos Abiertos de Málaga y degradación controlada | Aceptado |
| [ADR-07](ADR-07-geolocalizacion-nativa-navegador.md) | Geolocalización nativa W3C en el navegador | Aceptado |
| [ADR-08](ADR-08-gestion-ciclo-vida-asignacion-multidepartamental.md) | Ciclo de vida y asignación multidepartamental | Aceptado |
| [ADR-09](ADR-09-analitica-agregada-sla-y-recomendacion-asistida.md) | Analítica agregada, SLA y recomendación asistida | Aceptado |
| [ADR-10](ADR-10-notificaciones-in-app-deteccion-duplicados-filtrado-multicriterio.md) | Notificaciones in-app, duplicados y filtrado multicriterio | Aceptado |
| [ADR-11](ADR-11-activos-urbanos-contexto-externo-y-resiliencia.md) | Activos urbanos, contexto externo y Circuit Breaker | Aceptado |
| [ADR-12](ADR-12-identificadores-publicos-uuid-y-versionado-api-v2.md) | Identificadores públicos UUID v4 y versionado de API v2 | Aceptado |
| [ADR-13](ADR-13-agrupacion-de-marcadores-en-el-mapa.md) | Agrupación de marcadores del mapa en servidor | Aceptado |
| [ADR-14](ADR-14-contrato-de-lectura-de-listados-de-incidencias.md) | Contrato de lectura aditivo para listados | Aceptado |
| [ADR-15](ADR-15-representacion-compacta-del-mapa-y-carga-por-lote-de-ciudadanos.md) | Representación compacta del mapa y carga por lote | Aceptado |
| [ADR-16](ADR-16-filtrado-del-mapa-sobre-el-contrato-ligero.md) | Filtrado del mapa sobre el contrato ligero | Aceptado |
| [ADR-17](ADR-17-microservicio-datos-externos-aemet-emt.md) | Microservicio de datos externos (AEMET y EMT) | Aceptado |
| [ADR-18](ADR-18-unificacion-reportes-ciudadanos.md) | Separación entre reporte ciudadano e incidencia normalizada | Aceptado |
| [ADR-19](ADR-19-exclusion-mutua-unificacion-reportes.md) | Exclusión mutua en base de datos para unificación de reportes | Aceptado |
| [ADR-20](ADR-20-microservicio-auditoria-rabbitmq-mongodb.md) | Microservicio de auditoría (RabbitMQ, MongoDB, Outbox y rol AUDITOR) | Aceptado |
| [ADR-21](ADR-21-almacenamiento-externo-cloudinary.md) | Almacenamiento externo de imágenes en Cloudinary | Aceptado |
| [ADR-22](ADR-22-api-dedicada-dashboard-operativo-y-aislamiento-rbac.md) | API v2 dedicada del Dashboard Operativo con aislamiento RBAC | Aceptado |
| [ADR-23](ADR-23-cache-kpis-dashboard-operativo-caffeine.md) | Caché local con Spring Cache y Caffeine para KPIs operativos | Aceptado |
| [ADR-24](ADR-24-documentacion-openapi-swagger.md) | Documentación OpenAPI 3 y Swagger UI generadas desde el código | Propuesto |
| [ADR-25](ADR-25-observabilidad-integral-y-resiliencia-aislada.md) | Observabilidad integral y Circuit Breakers aislados por dependencia | Propuesto |
| [ADR-26](ADR-26-despliegue-aws-capa-gratuita.md) | Despliegue de la arquitectura completa en AWS capa gratuita | Propuesto |
| [ADR-27](ADR-27-12-factor-contenedores-y-configuracion-por-entorno.md) | 12-Factor, configuración por entorno y contenedorización de los servicios desplegables | Propuesto |
