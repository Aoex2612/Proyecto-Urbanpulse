# QA Note — Feature 017: Unificación de reportes ciudadanos en incidencias normalizadas

**Fecha de validación:** 2026-12-14  
**Rama:** `feature/017-unificacion-reportes-ciudadanos`  
**Veredicto:** **APROBADA (Validación superada con éxito)**

---

## 1. Resumen de la validación

Se ha validado la implementación de la Feature 017 tras resolver los 4 puntos señalados en la revisión de la PR #112:

1. **Backfill en bases existentes:** Cubierto mediante la migración versionada `database/migrations/V017__unificacion_reportes_ciudadanos.sql` (creación de `citizen_reports`, población de `report_count` y reasociación de `attachments.citizen_report_id`).
2. **Desvinculación concurrente:** Protegida en `CitizenReportService.unlinkReport` mediante bloqueo pesimista (`findByPublicIdForUpdate`) sobre la incidencia origen.
3. **Unificación segura entre instancias:** Sustituido `synchronized` en JVM por exclusión mutua a nivel de base de datos (`lockUnificationZone` con advisory lock transaccional por categoría) en `IncidentService`.
4. **Propiedad de adjuntos:** Validación de autoría del `CitizenReport` en `AttachmentService.uploadAttachment` recibiendo `userEmail` desde el controlador (salvo roles `OPERATOR` o `ADMIN`).

---

## 2. Tabla de Trazabilidad de Requisitos Funcionales (EARS)

| RF | Descripción resumida | Cobertura de Tests | Estado |
| --- | --- | --- | --- |
| **RF-1** | Registro de reporte ciudadano con autor, descripción, coordenadas, fecha y fotos | Tests unitarios e integración de creación de incidencias/reportes | Verde |
| **RF-1b** | Validación de propiedad del `reportId` al asociar adjuntos (salvo `OPERATOR`/`ADMIN`) | Tests de seguridad y servicio en `AttachmentService` / controlador v2 | Verde |
| **RF-2** | Unificación automática con incidencia activa coincidente en zona, ventana y categoría | Tests de unificación automática en `IncidentService` / `CitizenReportService` | Verde |
| **RF-3** | Creación de nueva incidencia normalizada si no hay coincidencia activa | Tests de creación de nueva incidencia y exclusión de `RESOLVED`/`CLOSED`/`REJECTED` | Verde |
| **RF-4** | Emisión de evento de auditoría en unificación automática | Tests unitarios de auditoría en `CitizenReportService` | Verde |
| **RF-5** | Consulta paginada de reportes vinculados y contador total para operador | Tests de servicio, controlador RBAC y componente `IncidentReportsSection.test.jsx` | Verde |
| **RF-6** | Confirmación de unificación por operador | Tests unitarios de `confirmReport` y vista de operador | Verde |
| **RF-7** | Desvinculación de reporte por operador (con protección ante concurrencia y último reporte) | Tests de `unlinkReport`, bloqueo pesimista y auditoría | Verde |
| **RF-8** | Seguimiento en *"Mis incidencias"* para todos los reportantes | Tests de `MyIncidentDTO` y `MyIncidentsPage.test.jsx` | Verde |
| **RF-9** | Privacidad: ocultar datos y evidencias de otros ciudadanos | Tests de privacidad en `MyIncidentDTO` y `MyIncidentsPage.test.jsx` | Verde |
| **RF-10** | Notificaciones de cambio de estado a todos los reportantes sin duplicados | Tests unitarios de notificación sin duplicados por usuario | Verde |

**Cobertura funcional:** **100% (11/11 RF)**

---

## 3. Métricas de Cobertura Técnica de Código

### Backend (Surefire + JaCoCo)
- **Tests ejecutados:** 822 | **Fallos:** 0 | **Errores:** 0 | **Omitidos:** 1 (`@EnabledIfPostgresAvailable`, no penaliza)

| Métrica JaCoCo (Global) | Cobertura |
| --- | --- |
| Instrucciones | **80%** |
| Ramas | **62%** |

### Frontend (Vitest Coverage v8)
- **Archivos de test:** 40 | **Tests:** 354 en verde

| Métrica Vitest (`All files`) | Cobertura |
| --- | --- |
| Sentencias (Statements) | **82.69%** |
| Ramas (Branches) | **73.04%** |
| Funciones (Functions) | **77.55%** |
| Líneas (Lines) | **83.60%** |

---

## 4. Guía de pruebas manuales

1. **Arrancar entorno:**
   - Base de datos: `docker compose up -d`
   - Backend: `cd Backend && mvn spring-boot:run`
   - Frontend: `cd frontend && npm run dev`
2. **Unificación automática (Ciudadano A y B):**
   - Inicia sesión como Ciudadano A y crea una incidencia con foto.
   - Inicia sesión como Ciudadano B y crea otro reporte en la misma categoría y ubicación cercana (< 60 m, < 48 h).
   - Comprueba en *"Mis incidencias"* que ambos ven la incidencia consolidada, pero ninguno ve la descripción ni la foto del otro.
3. **Revisión por operador:**
   - Inicia sesión como `OPERATOR`, abre el detalle de la incidencia y verifica que el contador de reportes es `2` y aparecen ambos reportes paginados.
   - Prueba **Confirmar** en un reporte y **Desvincular** en otro; verifica que se crea/actualiza la incidencia y se actualizan los contadores.
4. **Seguridad de adjuntos:**
   - Verifica que un ciudadano no puede subir un adjunto indicando el `reportId` de otro usuario (debe devolver `403 Forbidden`), mientras que un `OPERATOR` sí puede hacerlo.
