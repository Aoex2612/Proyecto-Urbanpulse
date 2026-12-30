# QA Note — Feature 021: Aislamiento de Circuit Breakers y métricas Micrometer

## 1. Resumen de la validación y veredicto

- **Fecha:** 2026-12-30
- **Rama:** `feature/aislar-circuit-breakers-micrometer`
- **Issue relacionada:** #136 (subissue de #106)
- **Veredicto:** **APROBADO** (14/14 RF cumplidos, 30/30 tests de la feature en verde; 908/909 tests totales en verde).
- **Observación de entorno:** `IncidentPostgresIntegrationTest.shouldCreateIncidentAndAuditStatusChangeInPostgres` falló porque la instancia local de PostgreSQL carece de la tabla `audit_outbox` (`ERROR: relation "audit_outbox" does not exist`). No guarda relación con esta feature.

## 2. Tabla de trazabilidad de Requisitos Funcionales (EARS)

| RF | Descripción resumida | Tests / Evidencia | Estado |
|---|---|---|---|
| **RF-1** | Circuito independiente por cada dependencia externa | `ResilienceConfig`, `CloudinaryConfig`, `ExternalContextServiceTest`, `ExternalDataClientTest` | ✅ |
| **RF-2** | Valores por defecto (ventana 10, umbral 50%, cooldown 30s) | `CircuitBreakerTest`, `application.properties` | ✅ |
| **RF-3** | Propiedades independientes por dependencia (incluyendo timeouts) | `ResilienceConfig`, `CloudinaryConfig`, `application.properties` | ✅ |
| **RF-4** | Fallos/timeouts solo se registran en el circuito de esa dependencia | `CircuitBreakerTest`, `ExternalDataClientTest` | ✅ |
| **RF-5** | En `OPEN` se rechazan llamadas sin petición remota | `CircuitBreakerTest`, `ExternalDataClientTest`, `ExternalContextServiceTest`, `CloudinaryStorageServiceTest` | ✅ |
| **RF-6** | Abrir un circuito mantiene el resto en `CLOSED` | `ExternalContextServiceTest`, `ExternalDataClientTest` | ✅ |
| **RF-7** | Tras el cooldown pasa a `HALF_OPEN` para prueba | `CircuitBreakerTest` | ✅ |
| **RF-8** | Éxito en `HALF_OPEN` restablece a `CLOSED` y limpia historial | `CircuitBreakerTest` | ✅ |
| **RF-9** | Fallo en `HALF_OPEN` vuelve a `OPEN` reiniciando cooldown | `CircuitBreakerTest` | ✅ |
| **RF-10** | Degradación controlada existente en estado `OPEN` | `ExternalDataClientTest`, `ExternalContextServiceTest`, `CloudinaryStorageServiceTest` | ✅ |
| **RF-11** | Métrica `urbanpulse_circuit_breaker_state` por `dependency` | `CircuitBreakerTest` (`SimpleMeterRegistry`) | ✅ |
| **RF-12** | Métrica `urbanpulse_circuit_breaker_calls_total` (`success`/`failure`/`rejected`) | `CircuitBreakerTest`, `ExternalDataClientTest`, `CloudinaryStorageServiceTest` | ✅ |
| **RF-13** | Métrica `urbanpulse_circuit_breaker_failure_rate` por `dependency` | `CircuitBreakerTest` (`SimpleMeterRegistry`) | ✅ |
| **RF-14** | Documentación de dependencias, umbrales, timeouts y fallbacks | `docs/observabilidad/resiliencia-circuit-breakers.md` | ✅ |

## 3. Métricas de cobertura técnica de código

### Backend (JaCoCo)

| Alcance | Líneas | Ramas | Instrucciones |
|---|---|---|---|
| **Global Backend** | 83.37% (4346/5213) | 63.25% (1824/2884) | 81.61% (20309/24884) |
| `CircuitBreaker` | **98.36%** (120/122) | **86.54%** (45/52) | **98.58%** (485/492) |
| `ResilienceConfig` | **100.00%** (5/5) | N/A | **100.00%** (39/39) |
| `ExternalDataClient` | **89.36%** (42/47) | **75.00%** (6/8) | **91.88%** (147/160) |
| `ExternalContextService` | **81.15%** (99/122) | **63.16%** (24/38) | **83.29%** (359/431) |
| `CloudinaryConfig` | **72.73%** (8/11) | **33.33%** (4/12) | **55.70%** (44/79) |

### Frontend (Vitest)
- **No aplica** — cambios de interfaz fuera de alcance según `spec.md`.

## 4. Pruebas manuales (guía rápida)

1. Arranca el Backend (`cd Backend && mvn spring-boot:run`) y accede a `http://localhost:8080/actuator/prometheus`.
2. Busca `urbanpulse_circuit_breaker_` y comprueba que aparecen las tres métricas (`state`, `calls_total`, `failure_rate`) con el tag `dependency` para `cloudinary`, `external-data-service`, `malaga-open-data`, `nominatim` y `open-meteo`.
3. Simula una caída de una dependencia (por ejemplo, apaga `external-data-service` o apunta su URL a un puerto inexistente) y repite varias peticiones hasta superar 10 llamadas con ≥50% de fallos.
4. Verifica en `/actuator/prometheus` que `external-data-service` pasa a `state=1.0` (`OPEN`) y suma `calls_total{outcome="rejected"}`, mientras el resto de dependencias permanecen en `state=0.0` (`CLOSED`).
