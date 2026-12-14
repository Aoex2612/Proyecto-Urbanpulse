# ADR-021: Exclusión mutua en base de datos para unificación y desvinculación de reportes ciudadanos

**Estado:** Aceptado  
**Fecha:** 2026-12-14  
**Contexto:** Feature `017-unificacion-reportes-ciudadanos` (RF-2, RF-3, RF-7; RNF de concurrencia)

## Contexto
La unificación automática de reportes y la desvinculación por operador modifican la relación `N:1` entre `CitizenReport` e `Incidencia`, además del contador `reportCount`. Con varias réplicas del backend, un cerrojo en memoria (`synchronized`) no impide que dos peticiones simultáneas creen dos incidencias normalizadas del mismo suceso, ni que dos desvinculaciones concurrentes dejen una incidencia activa sin reportes.

## Decisión
1. **Unificación automática:** se adquiere un *advisory lock* transaccional de PostgreSQL (`pg_advisory_xact_lock`) sobre una clave derivada de la categoría de la incidencia antes de buscar la candidata y crear/vincular el reporte. El bloqueo se libera automáticamente al confirmar o revertir la transacción y es compartido por todas las réplicas conectadas a la misma base de datos.
2. **Desvinculación por operador:** la incidencia de origen se recupera con bloqueo pesimista de escritura (`SELECT ... FOR UPDATE` mediante `@Lock(PESSIMISTIC_WRITE)`) antes de comprobar que quedarían reportes vinculados y de mover el reporte.

## Alternativas consideradas
- **Cerrojo en JVM (`synchronized`):** descartado; solo protege una instancia y no soporta despliegues con varias réplicas.
- **Clave atómica de normalización (índice único por celda geográfica y categoría):** descartada porque el criterio de coincidencia es un radio Haversine de 60 m con ventana temporal de 48 h, que no se puede imponer con una clave exacta sin redefinir el motor de duplicados (fuera de alcance de la feature).
- **Bloqueo optimista con `@Version` sobre `Incidencia`:** no evita la creación duplicada cuando no existe ninguna incidencia candidata que bloquear.

## Consecuencias
- **Positivas:** exclusión mutua real entre réplicas, `reportCount` consistente y ausencia de incidencias normalizadas duplicadas por reportes simultáneos; sin cambios en el modelo de datos.
- **Negativas / Costes:** el *advisory lock* es específico de PostgreSQL, por lo que en H2 (perfil `dev` y tests) no se aplica; además, la granularidad por categoría serializa brevemente las altas de reportes de una misma categoría.
