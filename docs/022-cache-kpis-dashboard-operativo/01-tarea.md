# 01 — Tarea 01: Dependencias Maven y configuración externalizada 12-Factor

**Feature:** 022 — Caché de KPIs del dashboard operativo  
**Rama:** `feature/022-cache-kpis-dashboard-operativo`  
**Referencia arquitectónica:** [ADR-023](../ADR/ADR-023-cache-kpis-dashboard-operativo-caffeine.md)

## Resumen global

Se han incorporado las dependencias de Spring Cache y Caffeine gestionadas por el parent de Spring Boot 3.4.3, se han externalizado las propiedades de configuración de la caché siguiendo principios 12-Factor y se ha creado la clase `OperationalDashboardCacheProperties` con resolución segura ante valores inválidos (`<= 0`), junto con sus pruebas unitarias.

La subtarea de validación contra los criterios de aceptación de `spec.md` queda pendiente para la fase `sdd-validate`.

## Detalle por subtarea

1. **Dependencias Maven (`Backend/pom.xml`):**
   - Añadidas `org.springframework.boot:spring-boot-starter-cache` y `com.github.ben-manes.caffeine:caffeine` sin versión explícita para heredar las versiones gestionadas por `spring-boot-starter-parent:3.4.3`.

2. **Propiedades 12-Factor y documentación de variables de entorno:**
   - Añadidas en `Backend/src/main/resources/application.properties`:
     - `app.cache.operational-dashboard.enabled=${OPERATIONAL_DASHBOARD_CACHE_ENABLED:true}`
     - `app.cache.operational-dashboard.ttl-seconds=${OPERATIONAL_DASHBOARD_CACHE_TTL_SECONDS:60}`
     - `app.cache.operational-dashboard.max-size=${OPERATIONAL_DASHBOARD_CACHE_MAX_SIZE:500}`
   - Documentadas las tres variables de entorno con comentarios descriptivos en `.env.example`.

3. **Clase de propiedades (`OperationalDashboardCacheProperties`) y pruebas:**
   - Creada `Backend/src/main/java/org/bulbaseros/config/OperationalDashboardCacheProperties.java` con `@ConfigurationProperties(prefix = "app.cache.operational-dashboard")`, `@Data`, `@Slf4j` y Javadoc completo en español.
   - Define constantes y valores por defecto `enabled = true`, `ttlSeconds = 60L` y `maxSize = 500L`.
   - Implementa `resolveTtlSeconds()` y `resolveMaxSize()` para registrar `WARN` y aplicar automáticamente los valores seguros por defecto cuando el valor configurado sea `<= 0` (RF-20).
   - Creado `Backend/src/test/java/org/bulbaseros/config/OperationalDashboardCachePropertiesTest.java` cubriendo valores por defecto, valores personalizados válidos y fallback seguro para `0` y valores negativos.
