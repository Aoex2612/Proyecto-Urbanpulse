# QA Note — Feature 017: Unificación de reportes ciudadanos en incidencias normalizadas con trazabilidad

**Fecha:** 2026-12-13  
**Última revisión:** 2026-12-14  
**Spec:** [spec.md](../../features/017-unificacion-reportes-ciudadanos/spec.md)  
**Veredicto:** **APROBADA**

> **Revisión 2026-12-14:** la validación detectó cuatro huecos que ya están corregidos y revalidados:
> migración versionada para bases existentes, exclusión mutua en base de datos (advisory lock) en
> lugar de `synchronized`, bloqueo pesimista en la desvinculación y control de propiedad del reporte
> al adjuntar evidencias (RF-1b). Detalle en `01-tarea.md`, `03-tarea.md`, `04-tarea.md`,
> `06-tarea.md` y `07-tarea.md`, y decisión de concurrencia en
> [ADR-021](../ADR/ADR-021-exclusion-mutua-unificacion-reportes.md).

---

## 1. Resumen de la Validación

Se ha validado la implementación completa de la Feature 017 tanto en Backend como en Frontend:
- **Backend (`mvn clean test`):** **822** tests ejecutados, **0** fallos, **0** errores, **1** omitido (`@EnabledIfPostgresAvailable`, sin penalización).
- **Frontend (`npm run test:coverage` + `npm run lint`):** **40/40** archivos de test, **354/354** tests pasados, **0** errores de lint.
- **Requisitos Funcionales (RF-1 a RF-10):** 100% cubiertos por tests unitarios, de integración, de seguridad RBAC y de componentes.
- **Requisitos No Funcionales:** Privacidad (`MyIncidentDTO` sin datos de terceros), Trazabilidad (eventos de auditoría en unificación, confirmación y desvinculación) y Rendimiento (paginación en listado de reportes vinculados) verificados.

---

## 2. Tabla de Trazabilidad de Requisitos Funcionales (EARS) y Cobertura de Tests

| Requisito | Descripción resumida | Tests que lo cubren | Estado |
| :--- | :--- | :--- | :--- |
| **RF-1** | Registro de reporte ciudadano con autor, descripción, coordenadas, fecha y fotografías | `CitizenReportServiceTest`, `IncidentServiceTest` | Verde |
| **RF-2** | Unificación automática en incidencia activa coincidente e incremento de `reportCount` | `CitizenReportServiceTest` (`findActiveMatch_withCandidates_returnsNearest`, `attachReport_concurrent_keepsCounterConsistent`) | Verde |
| **RF-3** | Creación de nueva incidencia normalizada si no existe coincidencia activa | `CitizenReportServiceTest` (`findActiveMatch_withoutCandidates_returnsEmpty`) | Verde |
| **RF-4** | Emisión de evento de auditoría cuando se produce una unificación automática | `CitizenReportServiceTest`, `IncidentServiceTest` | Verde |
| **RF-5** | Vista de operador con contador total y listado paginado de reportes vinculados | `OperatorPanelPage.test.jsx`, `IncidentControllerSecurityTest` | Verde |
| **RF-6** | Confirmación de unificación automática por parte del operador | `CitizenReportServiceTest` (`confirmReport_setsConfirmedAndAudits`) | Verde |
| **RF-7** | Desvinculación de reporte erróneo hacia nueva/otra incidencia activa + auditoría | `CitizenReportServiceTest` (`unlinkReport_whenLastReport_throwsConflict`, `unlinkReport_toValidDestination_updatesCountersAndAudits`, `unlinkReport_toInactiveDestination_throwsBadRequest`) | Verde |
| **RF-8** | Vista *"Mis incidencias"* mostrando incidencias normalizadas consolidadas | `CitizenReportServiceTest` (`getMyIncidents_returnsOnlyOwnReport`), `MyIncidentsPage.test.jsx` | Verde |
| **RF-9** | Privacidad: impedir acceso a datos o evidencias de otros reportantes | `CitizenReportServiceTest` (`getMyIncidents_returnsOnlyOwnReport`), `MyIncidentsPage.test.jsx` | Verde |
| **RF-10** | Notificación de cambio de estado/resolución a todos los reportantes sin duplicados | `IncidentServiceNotificationTest`, `NotificationServiceTest` | Verde |

---

## 3. Métricas de Cobertura Técnica de Código

### Backend (JaCoCo — 101 clases analizadas)

| Métrica | Cubiertas / Total | Porcentaje |
| :--- | :--- | :--- |
| **Instrucciones** | `16.372` / `20.525` (`4.153` no cubiertas) | **79%** |
| **Ramas** | `1.418` / `2.279` (`861` no cubiertas) | **62%** |
| **Líneas** | `3.527` / `4.313` (`786` no cubiertas) | **81.78%** |

### Frontend (Vitest — `All files`)

| Métrica | Porcentaje |
| :--- | :--- |
| **Sentencias (Statements)** | **82.65%** |
| **Ramas (Branches)** | **73.04%** |
| **Funciones (Functions)** | **77.38%** |
| **Líneas (Lines)** | **83.56%** |

*Archivo principal de la feature (`MyIncidentsPage.jsx`):* `95.16%` Sentencias | `86.56%` Ramas | `84.21%` Funciones | `96.66%` Líneas.

---

## 4. Guía de Pruebas Manuales

### Arranque del entorno
1. Levantar la base de datos: `docker compose up -d`
2. Arrancar el backend: `cd Backend && mvn spring-boot:run`
3. Arrancar el frontend: `cd frontend && npm run dev`

### Flujo de verificación paso a paso
1. **Unificación automática (Ciudadano A y Ciudadano B):**
   - Inicia sesión como **Ciudadano A** y crea una incidencia (por ejemplo, categoría *Alumbrado* en unas coordenadas concretas).
   - Inicia sesión como **Ciudadano B** y envía un nuevo reporte con la **misma categoría**, en la **misma zona** y dentro de la ventana temporal activa.
   - Verifica que no se duplica la incidencia en el mapa, sino que se vincula a la existente.
2. **Privacidad y seguimiento (*Mis incidencias*):**
   - Como **Ciudadano B**, entra en *"Mis incidencias"*.
   - Comprueba que aparece la incidencia normalizada con su estado actual y **solo** tu propio reporte (sin descripciones, fotos ni datos de **Ciudadano A**).
3. **Revisión por Operador (Confirmar / Desvincular):**
   - Inicia sesión como **Operador** y abre el detalle de esa incidencia en el panel operativo.
   - Verifica que el contador de reportes (`reportCount`) muestra `2` y que puedes navegar por el listado paginado viendo ambos reportes con sus autores y evidencias.
   - Prueba a **Confirmar** uno de los reportes y a **Desvincular** el otro (hacia una nueva incidencia o hacia otra activa), comprobando que los contadores se actualizan correctamente.
4. **Notificaciones sin duplicados:**
   - Cambia el estado de la incidencia consolidada (por ejemplo, a *Resuelta*) y verifica que todos los ciudadanos con reportes vinculados reciben la notificación correspondiente.
