# 021 — Aislamiento de Circuit Breakers por dependencia y métricas observables — Tareas

_Checklist accionable derivada del [plan.md](plan.md). Cada tarea principal está pensada para resolverse en un commit independiente siguiendo Conventional Commits en español._

## [ ] T1 — Extender `CircuitBreaker` con identificador y métricas Micrometer — RF: RF-2, RF-4, RF-5, RF-7, RF-8, RF-9, RF-11, RF-12, RF-13 — RNF: concurrencia, trazabilidad
- [ ] Añadir campo `name` (tag `dependency`) y soporte opcional de `MeterRegistry` en `CircuitBreaker.java`.
- [ ] Registrar `urbanpulse_circuit_breaker_state` (Gauge), `urbanpulse_circuit_breaker_calls_total` (Counter con `outcome`: `success`, `failure`, `rejected`) y `urbanpulse_circuit_breaker_failure_rate` (Gauge).
- [ ] Mantener constructores previos en modo no-op para retrocompatibilidad y quitar `@Component` global.
- [ ] *Commit sugerido:* `feat: anadir metricas micrometer e identificador a CircuitBreaker`

## [ ] T2 — Crear configuración aislada de Circuit Breakers y timeouts por dependencia — Depende de T1 — RF: RF-1, RF-2, RF-3
- [ ] Añadir propiedades `resilience.circuit-breaker.<dependencia>.*` y `resilience.timeouts.*` en `Backend/src/main/resources/application.properties`.
- [ ] Crear `ResilienceConfig.java` con beans `@Qualifier` independientes (`externalDataCircuitBreaker`, `malagaOpenDataCircuitBreaker`, `nominatimCircuitBreaker`, `weatherCircuitBreaker`) y `RestTemplate` con timeouts configurados.
- [ ] Actualizar `CloudinaryConfig.java` para inyectar `MeterRegistry` y propiedades en `cloudinaryCircuitBreaker`.
- [ ] *Commit sugerido:* `feat: configurar circuit breakers aislados y timeouts por dependencia`

## [ ] T3 — Inyectar circuitos aislados en clientes y servicios manteniendo fallbacks — Depende de T2 — RF: RF-1, RF-4, RF-5, RF-6, RF-10
- [ ] Actualizar `ExternalDataClient.java` para inyectar `@Qualifier("externalDataCircuitBreaker")`.
- [ ] Actualizar `ExternalContextService.java` para inyectar los circuitos independientes de Málaga Open Data, Nominatim y Open-Meteo en sus respectivas llamadas.
- [ ] Verificar que `CloudinaryStorageService.java` mantiene su degradación controlada HTTP 503 y registra llamadas rechazadas.
- [ ] *Commit sugerido:* `refactor: aislar circuit breakers en clientes y servicios externos`

## [ ] T4 — Añadir y actualizar pruebas unitarias de métricas y aislamiento — Depende de T3 — RF: RF-1, RF-4, RF-5, RF-6, RF-7, RF-8, RF-9, RF-10, RF-11, RF-12, RF-13
- [ ] Ampliar `CircuitBreakerTest.java` con `SimpleMeterRegistry` (estados, contadores `success`/`failure`/`rejected`, `failure_rate`, ventana incompleta y parámetros inválidos).
- [ ] Actualizar `ExternalDataClientTest.java`, `ExternalContextServiceTest.java` y `CloudinaryStorageServiceTest.java` verificando fallbacks y aislamiento entre circuitos.
- [ ] Ejecutar `cd Backend && mvn clean test` y comprobar que todos los tests pasan.
- [ ] *Commit sugerido:* `test: anadir pruebas de metricas micrometer y aislamiento de circuitos`

## [ ] T5 — Documentar umbrales, timeouts y comportamiento ante fallos — Depende de T3 — RF: RF-14
- [ ] Crear `docs/observabilidad/resiliencia-circuit-breakers.md` detallando cada dependencia, tag `dependency`, métricas expuestas, umbrales, timeouts y fallback.
- [ ] Actualizar la referencia en `docs/ADR/ADR-25-observabilidad-integral-y-resiliencia-aislada.md` si procede.
- [ ] *Commit sugerido:* `docs: documentar circuit breakers aislados y metricas de resiliencia`

## [ ] T6 — Validación final contra criterios de aceptación de `spec.md` — Depende de T4, T5 — RF: RF-1..RF-14
- [ ] Revisar que cada criterio de aceptación en `spec.md` está cumplido y marcado `[x]`.
- [ ] Verificar `git status`, `git log` con commits en español y suite de tests en verde.
