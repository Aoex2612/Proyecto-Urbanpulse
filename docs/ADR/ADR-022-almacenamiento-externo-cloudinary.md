# ADR-022: Externalizar el almacenamiento de imágenes en Cloudinary con resiliencia dedicada

* Estado: aceptado
* Fecha: 2026-12-18

## Contexto
UrbanPulse almacenaba las imágenes adjuntas a las incidencias en el sistema de archivos local del servidor backend (`uploads/`). Esta estrategia impide escalar horizontalmente el backend, dificulta despliegues en contenedores sin volúmenes compartidos y no cumple el requisito de externalización multimedia definido en `DD-013` (`RF-2`, `O2`, `RQ-1`).

Además, es necesario conservar la autenticación JWT y las validaciones de formato/tamaño centralizadas en el backend, soportar el borrado remoto de adjuntos y garantizar que una caída o indisponibilidad del proveedor externo no bloquee el alta de incidencias ni el arranque del servidor en entornos sin credenciales.

## Opciones consideradas
* **Cloudinary (SDK oficial `cloudinary-http44` / `cloudinary-core` vía backend):** servicio gestionado con CDN, URLs `HTTPS`, API sencilla de subida/borrado y 3 variables de entorno (`CLOUD_NAME`, `API_KEY`, `API_SECRET`).
* **AWS S3 / MinIO:** estándar de almacenamiento de objetos, pero con mayor sobrecarga de configuración inicial (buckets, políticas IAM, CORS y despliegue de MinIO en local).
* **Subida directa desde el frontend (unsigned upload preset):** reduce carga en el backend, pero dispersa la validación de seguridad, expone la gestión de presets y complica el control RBAC y de propiedad.
* **Mantener disco local o guardar BLOBs en PostgreSQL:** incumple el requisito de externalización y degrada la escalabilidad del sistema.

## Decisión tomada
Optamos por **integrar Cloudinary mediante su SDK oficial en el backend Core**, encapsulado detrás de un puerto/servicio dedicado (`CloudinaryStorageService`) protegido por un **timeout explícito y una instancia independiente de `CircuitBreaker`**.

### Razón / Por qué se tomó la decisión
* Mantiene centralizadas la autenticación JWT, las validaciones (JPEG/PNG, máx. 5 MB) y el control de propiedad en el backend.
* Permite arrancar con normalidad en entornos de test/CI/dev cuando faltan credenciales, degradando con HTTP `503 Service Unavailable` controlado al intentar subir o borrar.
* Reutiliza la implementación existente de `org.bulbaseros.service.resilience.CircuitBreaker` con una instancia independiente (`cloudinaryCircuitBreaker`) para aislar fallos sin afectar al resto de integraciones externas.
* Permite persistir en `attachments` el identificador remoto en una columna separada (`cloudinary_public_id`), sin colisionar con el `public_id` UUID público de UrbanPulse (`ADR-12`).

## Consecuencias
* **Positivo:** Escalabilidad horizontal del backend sin volúmenes compartidos, URLs seguras `HTTPS` servidas por CDN, borrado remoto fiable y resiliencia ante caídas de Cloudinary.
* **Negativo / riesgo:** Dependencia de un servicio externo y su cuota gratuita; latencia de red adicional en cada subida/borrado.
* **Neutral / compromiso:** Se mantiene temporalmente `/uploads/**` en modo solo lectura para adjuntos históricos mientras se ejecuta el proceso de migración idempotente hacia Cloudinary.

## Estrategia de compensación y borrado idempotente (issue #122)
* **Subida compensada:** Si Cloudinary acepta la subida pero falla posteriormente la persistencia de `ArchivoAdjunto` en base de datos, `AttachmentService` invoca `cloudinaryStorageService.deleteImage(publicId)` como acción compensatoria. Si ese borrado secundario también falla, se registra en log (`ERROR`) con el `publicId` para limpieza posterior, sin ocultar la excepción original de persistencia.
* **Borrado remoto:** Cuando el adjunto posee `cloudinaryPublicId`, se solicita primero el borrado en Cloudinary y solo después se elimina el registro de base de datos, evitando perder la referencia remota ante un fallo transitorio.
* **Borrado local histórico:** Cuando el adjunto carece de `cloudinaryPublicId` y su `fileUrl` comienza por `/uploads/`, se resuelve la ruta dentro de `uploadDir` validando contra path traversal y se invoca `Files.deleteIfExists(...)`, garantizando un comportamiento idempotente si el archivo ya no existe en disco.
