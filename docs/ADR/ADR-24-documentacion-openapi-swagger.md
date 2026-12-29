# ADR-24: Documentación OpenAPI 3 y Swagger UI generados desde el código

* Estado: propuesto (pendiente de ejecución en la Issue #129)
* Fecha: 2026-12-29
* Decisiones relacionadas: [DD-013](../SWDD/DD-013-evolucion-arquitectonica-requisitos-finalizacion.md), [ADR-02](ADR-02-autenticacion-jwt-bcrypt-rbac.md), [ADR-03](ADR-03-desacoplamiento-dtos-mappers.md), [ADR-12](ADR-12-identificadores-publicos-uuid-y-versionado-api-v2.md)

## Contexto
La documentación de la API (`docs/api.md`) sigue describiendo el contrato del Sprint 1 y no refleja la API v2 actual, los endpoints de microservicios ni los esquemas de seguridad JWT/RBAC. Además, no existe `springdoc-openapi` en ningún `pom.xml`, por lo que no hay especificación OpenAPI ni Swagger UI consumible por el equipo o por evaluadores externos.

La entrega final necesita una especificación única, verificable y sincronizada con los controladores reales que cubra los endpoints v2 de incidencias, triaje, analítica, notificaciones, departamentos, dashboard operativo y los microservicios `external-data-service` y `audit-service`, además de los DTOs de respuesta y los códigos de error principales.

## Opciones consideradas
* **Opción 1 — `springdoc-openapi` en los servicios Spring Boot:** generar OpenAPI 3 y Swagger UI a partir de los controladores y DTOs, con anotaciones puntuales y configuración del esquema Bearer JWT.
* **Opción 2 — Especificación OpenAPI escrita a mano:** mantener un YAML independiente que puede divergir del código.
* **Opción 3 — Mantener únicamente `docs/api.md`:** sin especificación legible por máquina ni Swagger UI.

## Decisión tomada
Optamos por **`springdoc-openapi` con OpenAPI 3 y Swagger UI en los servicios que exponen API**, porque mantiene la especificación pegada al código, evita duplicar contratos y permite documentar la seguridad JWT/RBAC de forma homogénea.

### Razón / Por qué se tomó la decisión
* **Fuente de verdad única:** la especificación se regenera desde los controladores, DTOs y anotaciones, reduciendo la deriva frente a la implementación.
* **Integración nativa con Spring Boot 3.4 y Spring Security:** permite declarar el esquema `bearerAuth` y documentar los roles exigidos sin un servidor de documentación aparte.
* **Swagger UI útil en local:** se habilitan `/v3/api-docs` y `/swagger-ui/index.html` para probar los endpoints v2 y los microservicios durante el desarrollo.
* **Compatibilidad con la entrega:** `docs/api.md` se actualiza como índice guiado de la API v2 y enlaza a la especificación OpenAPI generada, sin sustituirla.

### Alcance acordado
* Añadir `springdoc-openapi-starter-webmvc-ui` en `Backend`, `external-data-service` y `audit-service`.
* Documentar con anotaciones los controladores y DTOs públicos principales, incluyendo parámetros de paginación, filtros, respuestas de error y ejemplos cuando aporten claridad.
* Configurar el esquema de seguridad Bearer JWT y la descripción de los roles RBAC en la especificación.
* Exponer Swagger UI y el JSON OpenAPI en local; la exposición en producción se restringe junto con el resto de endpoints de documentación si el perfil lo requiere.
* Actualizar `docs/api.md` para que refleje la API v2 vigente y enlace a Swagger/OpenAPI.

## Consecuencias
* **Bueno, positivo o alivio:** documentación viva y navegable, menor coste de mantenimiento y mejor experiencia para el consumo y la evaluación de la API.
* **Malo, negativo o riesgo:** requiere anotar controladores y DTOs y mantener actualizada la descripción de seguridad cuando cambien los roles o endpoints; las anotaciones mal mantenidas pueden quedar obsoletas.
* **Neutral / Compromiso:** OpenAPI/Swagger complementa a `docs/api.md`; no se plantea generar código cliente a partir de la especificación en esta fase.
