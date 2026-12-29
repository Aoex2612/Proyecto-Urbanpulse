# QA Note — Feature 018: Servicio de auditoría, broker RabbitMQ, rol AUDITOR y dashboard

**Spec:** [spec.md](../../features/018-microservicio-auditoria-rabbitmq/spec.md)  
**Tareas:** [tasks.md](../../features/018-microservicio-auditoria-rabbitmq/tasks.md)  
**Fecha de validación:** 2026-12-19  
**Veredicto:** **APROBADA**

---

## 1. Resumen de la validación

Se ejecutaron las suites de pruebas automatizadas y análisis estático de los tres módulos implicados:

| Módulo | Comando ejecutado | Resultado |
| :--- | :--- | :--- |
| **Backend (Core)** | `mvn test` | OK (exit code 0) |
| **audit-service** | `mvn test` | OK (exit code 0) |
| **Frontend** | `npm run test:coverage` | OK — 44/44 archivos, 399/399 tests |
| **Frontend Lint** | `npm run lint` | OK — 0 errores, 0 advertencias |

**Requisitos Funcionales cubiertos:** 18/18 (100%).  
**Requisitos No Funcionales:** Cumplidos (seguridad JWT/RBAC *stateless*, credenciales por variables de entorno, logs estructurados JSON con `incidentPublicId` y `eventId`, UUID público consistente, interfaz en español).

### Observaciones y mejoras sugeridas
- Configurar el plugin de JaCoCo en `audit-service/pom.xml` para disponer de métricas automáticas de cobertura en el microservicio.
- Añadir tests unitarios directos para `frontend/src/services/auditService.js` (actualmente mockeado en `AuditDashboardPage.test.jsx`).
- Completar y marcar la verificación manual con Docker Compose en `tasks.md` (Tarea 10).

---

## 2. Trazabilidad de Requisitos Funcionales (EARS) y Cobertura de Tests

| RF | Descripción resumida | Tests que lo cubren | Estado |
| :--- | :--- | :--- | :--- |
| **RF-1** | Evento de auditoría al crear una incidencia (UUID, timestamp, tipo, actor básico). | `Backend/.../AuditOutboxAndPublisherTest.java` | OK |
| **RF-2** | Evento de auditoría al cambiar el estado (valor anterior y nuevo). | `Backend/.../AuditOutboxAndPublisherTest.java` | OK |
| **RF-3** | Evento de auditoría al cambiar la prioridad (valor anterior y nuevo). | `Backend/.../AuditOutboxAndPublisherTest.java` | OK |
| **RF-4** | Evento de auditoría al asignar o reasignar un técnico. | `Backend/.../AuditOutboxAndPublisherTest.java` | OK |
| **RF-5** | Evento de auditoría al unificar reportes ciudadanos sin exponer datos personales. | `Backend/.../AuditOutboxAndPublisherTest.java` | OK |
| **RF-6** | Registros de auditoría de solo lectura (sin edición ni borrado en API ni UI). | `audit-service/.../AuditControllerTest.java`, `frontend/.../AuditDashboardPage.test.jsx` | OK |
| **RF-7** | Idempotencia ante eventos duplicados por `eventId`. | `audit-service/.../AuditEventListenerTest.java` | OK |
| **RF-8** | Acceso al dashboard y endpoints de auditoría solo para `AUDITOR` y `ADMIN`. | `audit-service/.../AuditControllerTest.java`, tests de rutas en `frontend/` | OK |
| **RF-9** | Respuesta HTTP `403` para roles distintos de `AUDITOR` y `ADMIN`. | `audit-service/.../AuditControllerTest.java` | OK |
| **RF-10** | Respuesta HTTP `401` para usuarios no autenticados. | `audit-service/.../AuditControllerTest.java` | OK |
| **RF-11** | Rol `AUDITOR` puede consultar listado, mapa y detalle de incidencias en solo lectura. | `Backend/.../SecurityConfigTest.java`, tests de navegación en `frontend/` | OK |
| **RF-12** | Rol `AUDITOR` recibe HTTP `403` al intentar operaciones de escritura sobre incidencias. | `Backend/.../SecurityConfigTest.java` | OK |
| **RF-13** | Dashboard muestra el mismo contenido para `AUDITOR` y `ADMIN` (total y desglose por tipo). | `audit-service/.../AuditControllerTest.java`, `frontend/.../AuditDashboardPage.test.jsx` | OK |
| **RF-14** | Listado paginado por defecto y filtrable por UUID, actor, tipo de evento y rango de fechas. | `audit-service/.../AuditControllerTest.java`, `frontend/.../AuditDashboardPage.test.jsx` | OK |
| **RF-15** | Timeline cronológico ordenado al seleccionar una incidencia. | `audit-service/.../AuditControllerTest.java`, `frontend/.../AuditDashboardPage.test.jsx` | OK |
| **RF-16** | Si `audit-service` cae, el Core sigue operando y los eventos se procesan al recuperarse. | `Backend/.../AuditOutboxAndPublisherTest.java` | OK |
| **RF-17** | Eventos inválidos se aíslan en DLQ (`urbanpulse.audit.dlq`) sin bloquear la cola. | `audit-service/.../AuditEventListenerTest.java` | OK |
| **RF-18** | Si RabbitMQ cae, el Core no bloquea las operaciones y conserva eventos `PENDING` en outbox. | `Backend/.../AuditOutboxAndPublisherTest.java` | OK |

---

## 3. Métricas de Cobertura Técnica de Código

### Backend (Core — JaCoCo)

| Métrica | Porcentaje | Detalle |
| :--- | :---: | :---: |
| **Clases analizadas** | — | 108 |
| **Líneas** | **83.22%** | 3824 / 4595 |
| **Instrucciones** | **81.26%** | 17801 / 21905 |
| **Ramas** | **63.41%** | 1556 / 2454 |

### audit-service

No dispone actualmente de informe JaCoCo configurado en `audit-service/pom.xml`. Las pruebas `AuditControllerTest` y `AuditEventListenerTest` pasaron correctamente.

### Frontend (Vitest v8)

| Ámbito | Sentencias | Ramas | Funciones | Líneas |
| :--- | :---: | :---: | :---: | :---: |
| **Total (`All files`)** | **85.33%** | **75.84%** | **80.46%** | **86.52%** |
| `AuditDashboardPage.jsx` | 68.11% | 53.57% | 55.00% | 75.80% |
| `auditService.js` | 4.34% | 11.11% | 0.00% | 4.34% |

---

## 4. Guía simple de pruebas manuales

1. **Levantar el entorno:**
   - Copia `.env.example` a `.env` (si no existe) y ejecuta:
     ```bash
     docker compose up -d
     ```
   - Verifica que `rabbitmq`, `mongo-audit`, `audit-service`, backend y frontend estén activos.

2. **Comprobar seguridad y rol `AUDITOR`:**
   - Inicia sesión como `CIUDADANO`, `OPERADOR` o `TECNICO` e intenta abrir el dashboard de auditoría (debe denegar el acceso / devolver `403`).
   - Sin sesión iniciada, llama a `GET /api/v2/audit/events` (debe devolver `401`).
   - Inicia sesión como `AUDITOR`: comprueba que puedes ver el listado, mapa y detalle de incidencias, pero no crear, editar, asignar ni borrar ninguna.

3. **Generar y verificar los eventos de auditoría:**
   - Con un usuario con permisos (`OPERADOR`/`ADMIN`), realiza las acciones sobre una incidencia: **crear**, **cambiar estado**, **cambiar prioridad**, **asignar/reasignar técnico** y **unificar reportes** (si aplica).
   - Entra al **Dashboard de Auditoría** como `AUDITOR` y como `ADMIN`:
     - Verifica que ambos ven el mismo **total de eventos** y **desglose por tipo**.
     - Filtra por **UUID de incidencia**, **actor**, **tipo de evento** y **rango de fechas**.
     - Selecciona la incidencia y confirma que aparece su **timeline** cronológico.
     - Comprueba que no existen botones de editar ni borrar registros.

4. **Probar resiliencia ante caída de `audit-service`:**
   - Detén el servicio:
     ```bash
     docker compose stop audit-service
     ```
   - Crea o actualiza una incidencia desde la aplicación; debe completarse con normalidad.
   - Vuelve a arrancarlo:
     ```bash
     docker compose start audit-service
     ```
   - Espera unos segundos y recarga el **Dashboard de Auditoría**: el nuevo evento debe aparecer registrado.
