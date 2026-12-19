# Tarea 03 — Controlador REST v2 `OperationalDashboardControllerV2` y seguridad RBAC (Backend)

**Feature:** `016-dashboard-operativo-operadores-tecnicos`  
**Requisitos:** `RF-2`–`RF-6`, `RF-20`, `RF-22`–`RF-23`, `RF-25`–`RF-28`, `RF-30`–`RF-31` | **RNF:** Seguridad

## Cambios realizados

1. **Controlador REST v2 (`Backend/src/main/java/org/bulbaseros/controller/v2/OperationalDashboardControllerV2.java`):**
   - Creado controlador `@RestController` con `@RequestMapping("/api/v2/dashboard/operational")` y `@PreAuthorize("hasAnyRole('OPERATOR', 'TECHNICIAN', 'ADMIN')")`, con Javadoc completo en clase y métodos.
   - `GET /kpis` -> `ResponseEntity<OperationalDashboardKpisResponseV2>`: acepta `text`, `category`, `start`, `end`, `status`, `district`, `priority`, `departmentId`, `unassignedDepartment` y `Authentication`.
   - `GET /map/clusters` -> `ResponseEntity<IncidentMapClustersResponseV2>`: acepta `minLat`, `maxLat`, `minLng`, `maxLng`, `zoom`, los mismos filtros multicriterio y `Authentication`.
   - `GET /incidents` -> `ResponseEntity<PageResponse<IncidentResponseV2>>`: acepta `page`, `size`, los mismos filtros multicriterio y `Authentication`.
   - `GET /incidents/{id}` -> `ResponseEntity<IncidentResponseV2>`: acepta `@PathVariable("id") UUID id` y `Authentication`.
   - Validación de `status` mediante `parseStatusParam(String)` convirtiendo al enumerado `EstadoIncidencia` y lanzando `ResponseStatusException(HttpStatus.BAD_REQUEST, ...)` ante valores inválidos.

2. **Reglas RBAC en `SecurityConfig` (`Backend/src/main/java/org/bulbaseros/config/SecurityConfig.java`):**
   - Añadida la regla `.requestMatchers("/api/v2/dashboard/operational/**").hasAnyRole("OPERATOR", "TECHNICIAN", "ADMIN")` en `securityFilterChain` antes de las reglas genéricas.
   - Mantenida intacta la regla `.requestMatchers("/api/analytics/**", "/api/v1/analytics/**", "/api/v2/analytics/**").hasAnyRole("ANALYST", "ADMIN", "OPERATOR")` (`RF-4`).
   - Actualizado el Javadoc de `securityFilterChain` documentando la nueva ruta protegida.

3. **Pruebas de seguridad y contratos REST (`Backend/src/test/java/org/bulbaseros/controller/v2/OperationalDashboardControllerV2SecurityTest.java`):**
   - Suite `@SpringBootTest` + `@AutoConfigureMockMvc` con `@MockitoBean` sobre `OperationalDashboardService` y `JwtService`.
   - Verifica HTTP 200 para `OPERATOR`, `TECHNICIAN` y `ADMIN` en `/kpis`, `/map/clusters`, `/incidents` e `/incidents/{id}` (incidencia autorizada).
   - Verifica HTTP 403 para `CITIZEN` y `ANALYST` en los cuatro endpoints, y HTTP 401 sin autenticación.
   - Verifica HTTP 403 para `TECHNICIAN` al consultar `/incidents/{foreignId}` (incidencia ajena) y no regresión explícita de HTTP 403 para `TECHNICIAN` en `GET /api/v2/analytics/summary` (`RF-4`).
   - Verifica HTTP 400 ante `status` inválido y rango de fechas invertido (`start > end`).

## Verificación ejecutada

Comando ejecutado en `Backend/`:

```bash
mvn test "-Dtest=OperationalDashboardControllerV2SecurityTest,IncidentControllerV2Test"
```

Resultado (`BUILD SUCCESS`):
- `IncidentControllerV2Test`: `Tests run: 31, Failures: 0, Errors: 0, Skipped: 0`
- `OperationalDashboardControllerV2SecurityTest`: `Tests run: 10, Failures: 0, Errors: 0, Skipped: 0`
- **Total:** `Tests run: 41, Failures: 0, Errors: 0, Skipped: 0`
