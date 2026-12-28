# 02 — Tarea 02: Configurar Spring Cache con Caffeine, resiliencia y métricas Micrometer

**Feature:** 022 — Caché de KPIs del dashboard operativo  
**Rama:** `feature/022-cache-kpis-dashboard-operativo`  
**Referencia arquitectónica:** [ADR-023](../ADR/ADR-023-cache-kpis-dashboard-operativo-caffeine.md)

## Resumen global

Se ha implementado `OperationalDashboardCacheConfig` habilitando Spring Cache con Caffeine para los KPIs del Dashboard Operativo, con caché pre-registrada y estadísticas activas para integración automática con Spring Boot Actuator / Micrometer, soporte para desactivación mediante `NoOpCacheManager`, reloj `Ticker` inyectable para pruebas deterministas y manejo de errores tolerante a fallos sin propagar excepciones. Se ha añadido además la suite unitaria `OperationalDashboardCacheConfigTest`.

La subtarea de validación contra los criterios de aceptación de `spec.md` queda pendiente para la fase `sdd-validate`.

## Detalle por subtarea

1. **Clase de configuración y `Ticker` inyectable (`OperationalDashboardCacheConfig`):**
   - Creada `Backend/src/main/java/org/bulbaseros/config/OperationalDashboardCacheConfig.java` con Javadoc completo en español, `@Configuration`, `@EnableCaching`, `@EnableConfigurationProperties(OperationalDashboardCacheProperties.class)` e implementación de `CachingConfigurer`.
   - Definida la constante pública `OPERATIONAL_DASHBOARD_KPIS_CACHE = "operationalDashboardKpis"`.
   - Expuesto el bean `@Bean @ConditionalOnMissingBean Ticker operationalDashboardCacheTicker()` devolviendo `Ticker.systemTicker()`.

2. **Configuración de `CacheManager` con Caffeine y modo deshabilitado:**
   - Cuando `properties.isEnabled()` es `true`, instancia un `CaffeineCacheManager` con la caché `operationalDashboardKpis` pre-registrada (`setCacheNames(List.of(OPERATIONAL_DASHBOARD_KPIS_CACHE))`), configurando `maximumSize(properties.resolveMaxSize())`, `expireAfterWrite(Duration.ofSeconds(properties.resolveTtlSeconds()))`, `recordStats()` y `ticker(operationalDashboardCacheTicker)` para que `CacheMetricsRegistrar` enlace automáticamente `cache.gets`, `cache.evictions` y `cache.size` una sola vez.
   - Cuando `properties.isEnabled()` es `false`, registra un mensaje informativo (`log.info`) y devuelve `new NoOpCacheManager()`.

3. **Manejador de errores tolerante a fallos y pruebas unitarias:**
   - Sobrescrito `CachingConfigurer#errorHandler()` devolviendo un `CacheErrorHandler` que captura errores en `get`, `put`, `evict` y `clear`, registrándolos con `log.warn` sin propagar excepciones.
   - Creado `Backend/src/test/java/org/bulbaseros/config/OperationalDashboardCacheConfigTest.java` verificando: caché `CaffeineCacheManager` pre-registrada con `recordStats()`, `NoOpCacheManager` cuando `enabled=false`, tolerancia a fallos en `errorHandler()`, expiración determinista de 60 segundos mediante `Ticker` simulado y retorno de `Ticker.systemTicker()`.
