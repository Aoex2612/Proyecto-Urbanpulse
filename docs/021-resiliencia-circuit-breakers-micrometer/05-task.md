# T5 — Documentar umbrales, timeouts y comportamiento ante fallos

## Cambios realizados
- [`resiliencia-circuit-breakers.md`](../observabilidad/resiliencia-circuit-breakers.md): nueva documentación operativa con:
  - Tabla de las 5 dependencias aisladas (`cloudinary`, `external-data-service`, `malaga-open-data`, `nominatim`, `open-meteo`), su bean `@Qualifier`, ventana, umbral de fallo, cooldown, timeouts (`connect-ms`, `read-ms`) y comportamiento de degradación controlada ante `OPEN`.
  - Métricas Micrometer expuestas en `/actuator/prometheus`: `urbanpulse_circuit_breaker_state`, `urbanpulse_circuit_breaker_calls_total` (`outcome`: `success`/`failure`/`rejected`) y `urbanpulse_circuit_breaker_failure_rate`, todas con el tag `dependency`.
  - Propiedades de configuración en `application.properties` (`resilience.circuit-breaker.*` y `resilience.timeouts.*`) y su semántica.
- No se modificó `features/021-resiliencia-circuit-breakers-micrometer/tasks.md` ni `ADR-25-observabilidad-integral-y-resiliencia-aislada.md`.

## Verificación
- Contrastados los valores de configuración, nombres de beans `@Qualifier` y nombres de métricas directamente contra `application.properties`, `ResilienceConfig.java`, `CloudinaryConfig.java`, `CircuitBreaker.java` y los clientes/servicios consumidores.
