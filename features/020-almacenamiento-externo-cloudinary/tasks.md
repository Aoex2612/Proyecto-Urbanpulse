# 020 — Almacenamiento externo de imágenes de incidencias con Cloudinary — Tareas

_Checklist accionable derivada del `plan.md`. Tareas principales y subtareas pequeñas y concretas; marca `[x]` al completarlas._

## [ ] T01 — Dependencia Cloudinary, variables de entorno y configuración base — RF-1, RF-5, RF-8 · RNF: Seguridad, Aislamiento
- [ ] Añadir la dependencia oficial del SDK de Cloudinary en `Backend/pom.xml`.
- [ ] Añadir `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET`, `CLOUDINARY_FOLDER` y `CLOUDINARY_TIMEOUT_MS` en `.env.example` y sus propiedades `cloudinary.*` en `Backend/src/main/resources/application.properties` con valores por defecto vacíos.
- [ ] Crear `Backend/src/main/java/org/bulbaseros/config/CloudinaryConfig.java` registrando el cliente `Cloudinary` (deshabilitado si faltan credenciales, sin impedir el arranque) y el bean independiente `@Qualifier("cloudinaryCircuitBreaker") CircuitBreaker`.
- [ ] Validar contra los criterios de aceptación de `spec.md` (arranque normal sin credenciales).

## [ ] T02 — Persistencia `cloudinary_public_id` y migración SQL — depende de T01 — RF-1, RF-13 · RNF: Compatibilidad
- [ ] Añadir el campo opcional `cloudinaryPublicId` (`cloudinary_public_id`) en `Backend/src/main/java/org/bulbaseros/entity/ArchivoAdjunto.java` sin alterar `public_id`.
- [ ] Crear `database/migrations/V020__cloudinary_attachments.sql` y actualizar `database/init/diagramUrbanPulse.sql`.
- [ ] Verificar que `AttachmentResponse`, `AttachmentResponseV2`, `AttachmentMapper` y `AttachmentMapperV2` sigan mapeando correctamente los metadatos y `fileUrl`.
- [ ] Validar contra los criterios de aceptación de `spec.md`.

## [ ] T03 — Implementar `CloudinaryStorageService` con resiliencia dedicada — depende de T01 — RF-1, RF-5, RF-6, RF-8, RF-9, RF-12 · RNF: Seguridad, Observabilidad, Aislamiento
- [ ] Crear `Backend/src/main/java/org/bulbaseros/service/CloudinaryStorageService.java` con `isConfigured()`, `uploadImage(...)` y `deleteImage(...)`.
- [ ] Integrar timeout dedicado y comprobación de `cloudinaryCircuitBreaker.allowExecution()`, registrando éxito/fallo y devolviendo HTTP `503 Service Unavailable` controlado cuando no esté configurado o el circuito esté abierto.
- [ ] Verificar que las URLs devueltas utilicen `HTTPS` y registrar logs estructurados sin exponer credenciales.
- [ ] Crear pruebas unitarias en `CloudinaryStorageServiceTest`.

## [ ] T04 — Integrar Cloudinary y borrado autorizado en `AttachmentService` y controladores — depende de T02, T03 — RF-1, RF-2, RF-3, RF-4, RF-6, RF-9, RF-10, RF-11, RF-12 · RNF: Seguridad, Observabilidad
- [ ] Actualizar `AttachmentService` para subir nuevas imágenes mediante `CloudinaryStorageService` (manteniendo validaciones JPEG/PNG, ≤ 5 MB, nombre seguro y propiedad) y persistir `secure_url` + `cloudinaryPublicId`.
- [ ] Añadir `deleteAttachment(Long attachmentId, String userEmail)` (v1) y `deleteAttachmentByPublicId(UUID attachmentPublicId, String userEmail)` (v2) verificando existencia (`404`), permisos (autor, `OPERATOR` o `ADMIN`; `403` si no) y ejecutando borrado remoto antes del borrado en BD.
- [ ] Exponer `DELETE /api/v1/incidents/{incidentId}/attachments/{attachmentId}` en `IncidentController` y `DELETE /api/v2/incidents/{id}/attachments/{attachmentId}` en `IncidentControllerV2`.
- [ ] Actualizar `AttachmentServiceTest` y `IncidentAttachmentControllerTest` cubriendo subida, errores `503`, borrado autorizado, `403`, `404` y fallo remoto al borrar.

## [ ] T05 — Proceso de migración idempotente de adjuntos históricos — depende de T02, T03 — RF-13, RF-14, RF-15 · RNF: Observabilidad
- [ ] Crear el DTO `AttachmentMigrationSummary` (`total`, `migrated`, `skipped`, `failed`, `errors`).
- [ ] Crear `Backend/src/main/java/org/bulbaseros/service/AttachmentMigrationService.java` para migrar registros `/uploads/**` desde disco local a Cloudinary, omitiendo adjuntos ya migrados y continuando ante errores individuales.
- [ ] Exponer `POST /api/v2/admin/attachments/migrate` protegido para rol `ADMIN`.
- [ ] Crear `AttachmentMigrationServiceTest` validando migración, idempotencia y tolerancia a fallos.

## [ ] T06 — Frontend: aviso con reintento en alta y borrado de adjuntos — depende de T04 — RF-4, RF-7, RF-9, RF-10
- [ ] Añadir `deleteIncidentAttachment(incidentId, attachmentId)` en `frontend/src/services/incidentService.js`.
- [ ] Actualizar `frontend/src/components/Map/CreateIncidentModal.jsx` para conservar la incidencia creada (`pendingIncident`) si falla la subida de imagen, mostrar aviso controlado y ofrecer botones **Reintentar subida** y **Cerrar** sin duplicar la incidencia.
- [ ] Actualizar `IncidentDetailModal.jsx` e `IncidentReportsSection.jsx` para permitir eliminar adjuntos autorizados y actualizar el listado tras confirmar el borrado.
- [ ] Actualizar `CreateIncidentModal.test.jsx`, `IncidentDetailModal.test.jsx` e `IncidentReportsSection.test.jsx`.

## [ ] T07 — Verificación integral y cierre de la feature — depende de T04, T05, T06 — Todos los RF y RNF
- [ ] Ejecutar `cd Backend && mvn test` y confirmar que todos los tests pasan en verde.
- [ ] Ejecutar `cd frontend && npm test && npm run lint` y confirmar tests y lint en verde.
- [ ] Revisar los criterios de aceptación en `features/020-almacenamiento-externo-cloudinary/spec.md` y actualizarlos a `[x]` cuando corresponda.
