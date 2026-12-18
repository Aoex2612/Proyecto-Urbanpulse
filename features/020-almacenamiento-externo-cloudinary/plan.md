# 020 — Almacenamiento externo de imágenes de incidencias con Cloudinary — Plan

_Cómo se implementa lo descrito en `spec.md`. Debe respetar la `constitution/`._

## Enfoque

Se sustituye la escritura de archivos en disco local (`uploads/`) por un servicio dedicado **`CloudinaryStorageService`** en el backend Core (`Backend/src/main/java/org/bulbaseros/service/CloudinaryStorageService.java`) que encapsula el SDK oficial de Cloudinary, configurado únicamente mediante variables de entorno (`CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET`) con timeouts dedicados y una instancia independiente de la clase existente `CircuitBreaker`.

`AttachmentService` conserva la validación centralizada (JPEG/PNG, máx. 5 MB, nombre seguro, JWT y control de propiedad), invoca a `CloudinaryStorageService` para subir y eliminar, y persiste únicamente la `secure_url` (`HTTPS`) y el `cloudinary_public_id` en la tabla `attachments` (manteniendo intacto el `public_id` UUID de UrbanPulse). En frontend, `CreateIncidentModal` dejará de silenciar los fallos de subida y mostrará un aviso controlado con botón de **Reintentar** o **Cerrar**, mientras que los visores ya preparados (`IncidentDetailModal` e `IncidentReportsSection`) incorporarán la acción de eliminación autorizada. Se incluye además un endpoint/servicio de migración idempotente para adjuntos históricos locales.

## Implementación

1. **Dependencia y configuración (RF-1, RF-5, RF-8):**
   - Añadir `com.cloudinary:cloudinary-http44` (o `cloudinary-http5` compatible con Java 21) en `Backend/pom.xml`.
   - Añadir variables `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET`, `CLOUDINARY_FOLDER`, `CLOUDINARY_TIMEOUT_MS` en `.env.example` y propiedades `cloudinary.*` en `Backend/src/main/resources/application.properties` (con valores por defecto vacíos para arranque seguro sin credenciales).
   - Crear `Backend/src/main/java/org/bulbaseros/config/CloudinaryConfig.java` que registre:
     - Bean `Cloudinary` (o configuración nula/deshabilitada si faltan credenciales, sin impedir el arranque).
     - Bean `@Qualifier("cloudinaryCircuitBreaker") CircuitBreaker` independiente del de contexto externo.

2. **Modelo de persistencia y migración SQL (RF-1, RF-13):**
   - Actualizar `Backend/src/main/java/org/bulbaseros/entity/ArchivoAdjunto.java` añadiendo el campo opcional `cloudinaryPublicId` mapeado a la columna `cloudinary_public_id VARCHAR(255)`.
   - Actualizar `database/init/diagramUrbanPulse.sql` y crear `database/migrations/V020__cloudinary_attachments.sql` con `ALTER TABLE "attachments" ADD COLUMN IF NOT EXISTS "cloudinary_public_id" VARCHAR(255);`.
   - Actualizar `AttachmentResponse` / `AttachmentResponseV2` y sus mappers (`AttachmentMapper`, `AttachmentMapperV2`) si se expone `cloudinaryPublicId` o `storageType` (opcional, sin romper contratos existentes).

3. **Servicio de almacenamiento externo resiliente (RF-1, RF-5, RF-6, RF-8, RF-9, RF-12):**
   - Crear `Backend/src/main/java/org/bulbaseros/service/CloudinaryStorageService.java`:
     - `isConfigured()`: comprueba que `cloudName`, `apiKey` y `apiSecret` no estén vacíos.
     - `uploadImage(byte[] bytes, String fileName, String contentType)`: valida configuración (`503`), consulta `cloudinaryCircuitBreaker.allowExecution()` (`503` si está abierto), ejecuta la subida con timeout dedicado y `folder` configurable, verifica `secure_url` con `https://`, registra éxito/fallo en el `CircuitBreaker` y devuelve un resultado (`secureUrl`, `publicId`).
     - `deleteImage(String cloudinaryPublicId)`: misma guarda de configuración y `CircuitBreaker`; invoca `uploader().destroy(...)` y falla con error controlado (`503`/`502`) si el remoto no responde o no confirma el borrado.
   - Registrar logs estructurados con `publicId` de incidencia/adjunto sin exponer secretos.

4. **Integración en `AttachmentService` y controladores (RF-1..RF-4, RF-6, RF-9..RF-12):**
   - Modificar `Backend/src/main/java/org/bulbaseros/service/AttachmentService.java`:
     - Reemplazar la escritura en disco local por `cloudinaryStorageService.uploadImage(...)`.
     - Guardar `fileUrl = result.secureUrl()` y `cloudinaryPublicId = result.publicId()`.
     - Añadir `deleteAttachment(Long attachmentId, String userEmail)` (v1) y `deleteAttachmentByPublicId(UUID attachmentPublicId, String userEmail)` (v2) validando existencia (`404`), propiedad/rol (`CITIZEN` autor del reporte o incidencia, `OPERATOR` o `ADMIN`; `403` en caso contrario), borrado remoto en Cloudinary (si `cloudinaryPublicId != null`) y borrado en BD solo si el remoto no falla.
   - Añadir endpoints `DELETE`:
     - `DELETE /api/v1/incidents/{incidentId}/attachments/{attachmentId}` en `IncidentController`.
     - `DELETE /api/v2/incidents/{id}/attachments/{attachmentId}` en `IncidentControllerV2`.

5. **Proceso de migración idempotente de adjuntos históricos (RF-13, RF-14, RF-15):**
   - Crear `Backend/src/main/java/org/bulbaseros/service/AttachmentMigrationService.java` y DTO `AttachmentMigrationSummary` (`total`, `migrated`, `skipped`, `failed`, `errors`).
   - Recorre los registros de `attachments`:
     - Si `fileUrl` ya empieza por `https://` y tiene `cloudinaryPublicId`, los cuenta como omitidos (idempotente).
     - Si `fileUrl` empieza por `/uploads/`, lee el archivo desde `app.upload.dir`, lo sube mediante `CloudinaryStorageService`, actualiza `fileUrl` y `cloudinaryPublicId` en BD.
     - Si el archivo no existe en disco o falla la subida, registra el error y continúa con el siguiente adjunto.
   - Exponer endpoint protegido solo para `ADMIN`: `POST /api/v2/admin/attachments/migrate` (y opcionalmente ejecutable desde script/curl documentado).

6. **Frontend (RF-4, RF-7, RF-9, RF-10):**
   - Modificar `frontend/src/services/incidentService.js` añadiendo `deleteIncidentAttachment(incidentId, attachmentId)`.
   - Modificar `frontend/src/components/Map/CreateIncidentModal.jsx`:
     - Si falla `uploadIncidentAttachment` tras crearse la incidencia, **no** cerrar ni limpiar el formulario silenciosamente: guardar la incidencia creada en estado (`pendingIncident`), mostrar un aviso visible con el mensaje controlado del servidor y botones **Reintentar subida** (reusa `pendingIncident.id` sin duplicar la incidencia) y **Cerrar** (ejecuta `onCreated(pendingIncident)` y cierra el modal).
   - Modificar `frontend/src/components/Map/IncidentDetailModal.jsx` e `IncidentReportsSection.jsx`:
     - Mantener el renderizado de URLs `https://` desde Cloudinary.
     - Añadir botón de eliminación de adjunto visible para usuarios autorizados (autor, `OPERATOR`, `ADMIN`) con manejo de error y actualización local del listado.

## Decisiones

- **ADR-022 — Externalizar el almacenamiento de imágenes en Cloudinary con resiliencia dedicada** ([ADR-022-almacenamiento-externo-cloudinary.md](file:///home/alejandro/Documentos/ETSII/4%20curso/Desarrollo%20Software%20en%20Plataformas%20en%20la%20Nube/Proyecto-Urbanpulse/docs/ADR/ADR-022-almacenamiento-externo-cloudinary.md)): se elige el SDK oficial de Cloudinary en el backend frente a AWS S3/MinIO (mayor complejidad de setup) y subida directa desde navegador (pierde centralización de validaciones y JWT).
- **Columna separada `cloudinary_public_id` en `attachments`:** se evita colisionar con `public_id` (UUID público de UrbanPulse definido en `ADR-12`).
- **Instancia independiente de `CircuitBreaker`:** se reutiliza la clase `org.bulbaseros.service.resilience.CircuitBreaker` ya existente en el repo con su propio bean para aislar fallos de Cloudinary respecto a los servicios de contexto externo.
- **Arranque sin credenciales con degradación `503`:** evita romper CI, tests unitarios y entornos locales sin `.env` de Cloudinary.
- **Mantener `/uploads/**` solo lectura temporalmente:** permite visualizar adjuntos históricos hasta ejecutar el endpoint de migración idempotente.

## Riesgos

- **Credenciales ausentes o inválidas en producción/local:** mitigado con `isConfigured()` y respuesta `503 Service Unavailable` sin tumbar el arranque.
- **Inconsistencia entre BD y Cloudinary al borrar:** mitigado ejecutando primero el borrado remoto y abortando el borrado en BD si Cloudinary devuelve error.
- **Cuota gratuita o latencia de Cloudinary:** mitigado con timeout dedicado, `CircuitBreaker` independiente y validación previa de tamaño (≤ 5 MB) y formato antes de llamar al servicio externo.
- **Duplicación de incidencias al reintentar foto:** mitigado guardando `pendingIncident` en `CreateIncidentModal` para que el reintento solo vuelva a llamar a `uploadIncidentAttachment`.

## Estrategia de tests

- **Backend unitarios:**
  - `CloudinaryStorageServiceTest`: subida correcta (`https://`), error sin credenciales (`503`), circuito abierto (`503`), fallo/timeout registrando fallo en `CircuitBreaker`, borrado correcto y fallo remoto al borrar.
  - `AttachmentServiceTest`: validaciones JPEG/PNG y tamaño (0, 5 MB exactos, 5 MB + 1 byte), nombre inválido (`..`), persistencia de `secure_url` + `cloudinaryPublicId`, borrado autorizado (autor, `OPERATOR`, `ADMIN`), borrado denegado (`403`), borrado de inexistente (`404`) y fallo de Cloudinary al borrar sin borrar en BD.
  - `AttachmentMigrationServiceTest`: migración correcta de adjuntos `/uploads/**`, omisión idempotente de ya migrados y tolerancia a ficheros inexistentes o fallos de subida con resumen correcto.
  - `IncidentAttachmentControllerTest`: endpoints v1/v2 `POST`, `GET`, `DELETE` y autorización `ADMIN` en migración.
- **Frontend unitarios:**
  - `CreateIncidentModal.test.jsx`: fallo de subida muestra aviso controlado, no cierra el modal, permite reintentar sin duplicar incidencia y permite cerrar conservando la incidencia.
  - `IncidentDetailModal.test.jsx` / `IncidentReportsSection.test.jsx`: renderizado de URLs `https://` y eliminación de adjuntos con manejo de error.
- **Verificación manual / lint:**
  - `cd Backend && mvn test`
  - `cd frontend && npm test && npm run lint`
