# ADR-27: Aplicación de 12-Factor, configuración por entorno y contenedorización de los servicios desplegables

* Estado: propuesto
* Fecha: 2026-12-31
* Decisiones relacionadas: [ADR-02](ADR-02-autenticacion-jwt-bcrypt-rbac.md), [ADR-17](ADR-17-microservicio-datos-externos-aemet-emt.md), [ADR-20](ADR-20-microservicio-auditoria-rabbitmq-mongodb.md), [ADR-21](ADR-21-almacenamiento-externo-cloudinary.md), [ADR-26](ADR-26-despliegue-aws-capa-gratuita.md)

## Contexto
El Backend mantiene parte de su configuración sensible y dependiente del entorno fijada en código y propiedades (conexión a PostgreSQL, puerto, orígenes CORS, timeouts y URLs de integraciones externas), `external-data-service` conserva configuración parcialmente externalizada y el frontend depende de variables de Vite incrustadas en el momento de la compilación, sin imagen de contenedor propia. Tampoco existen Dockerfiles para Backend, `external-data-service` ni frontend, y `docker-compose.yml` no arranca estos tres componentes. Esto bloquea un despliegue reproducible en cualquier entorno y, en particular, el despliegue en AWS de la Issue #128.

La Issue #125 exige aplicar los principios de la aplicación 12-Factor, crear Dockerfiles para los tres componentes, alinear `.env.example` y `docker-compose.yml` y documentar la construcción y ejecución con contenedores, manteniendo la configuración por defecto para desarrollo local y sin romper los tests existentes.

## Opciones consideradas
* **Opción 1 — Variables de entorno con defaults de desarrollo, imágenes multi-stage y configuración runtime del frontend:** toda la configuración se inyecta por variables de entorno; el Backend y `external-data-service` usan `${VARIABLE:default}` y un validador de perfil de producción; el frontend genera su configuración de API al arrancar el contenedor; Docker Compose arranca los tres servicios con healthchecks.
* **Opción 2 — Configuración de frontend incrustada en el build por entorno:** construir una imagen del frontend por cada entorno con las URLs de API fijadas en tiempo de compilación. Incumple el requisito de imagen reutilizable y obliga a reconstruir y publicar imágenes por entorno.
* **Opción 3 — Servidor de configuración o gestor de secretos externo (Spring Cloud Config, AWS Secrets Manager, Vault):** centraliza la configuración, pero añade infraestructura, dependencias y complejidad fuera del alcance de la issue y de la capa gratuita de AWS.

## Decisión tomada
Optamos por la **Opción 1**, porque permite cumplir 12-Factor y el despliegue reproducible con la menor complejidad operativa, reutilizando el stack existente (Spring Boot, Vite y Docker Compose) y sin introducir nuevos servicios de configuración.

### Razón / Por qué se tomó la decisión
* **Configuración separada del código:** todos los valores sensibles o dependientes del entorno se inyectan por variables de entorno, manteniendo valores por defecto exclusivamente para desarrollo local y tests.
* **Imagen del frontend reutilizable:** la configuración de URLs de API se genera al arrancar el contenedor, de modo que la misma imagen sirve para cualquier entorno sin reconstruirla.
* **Protección en producción:** el Backend rechaza el arranque con el perfil `prod` si el secreto JWT o la contraseña de base de datos faltan o coinciden con los valores de desarrollo, evitando desplegar credenciales conocidas.
* **Reproducibilidad y salud:** Dockerfiles multi-stage autocontenidos, healthchecks en los tres contenedores y dependencias `service_healthy` en Compose permiten un arranque ordenado y verificable.
* **Coherencia con el proyecto:** se sigue el patrón ya usado por `audit-service` (Dockerfile multi-stage Maven + JRE Alpine) y el enfoque de imágenes y variables de entorno ya descrito en `docs/deployment.md`.

## Consecuencias
* **Bueno, positivo o alivio:** un único `docker compose up -d --build` levanta el stack completo; las imágenes no contienen secretos; el mismo artefacto es válido para desarrollo, staging y producción cambiando variables; la documentación queda alineada con la configuración real.
* **Malo, negativo o riesgo:** aumenta el número de variables de entorno a documentar y mantener; el arranque de producción depende de definir correctamente los secretos; los defaults de desarrollo siguen existiendo en el repositorio y deben considerarse inseguros en producción (mitigado por el validador de perfil `prod`).
* **Neutral / Compromiso:** no se incluyen gestores de secretos externos ni se modifican `audit-service` y el stack de observabilidad; la inyección de configuración del frontend requiere un pequeño script de arranque en la imagen Nginx y cuidar que `config.js` no quede cacheado.
