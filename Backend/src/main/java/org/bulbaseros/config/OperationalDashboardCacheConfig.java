package org.bulbaseros.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import java.time.Duration;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuración de Spring Cache con Caffeine para los KPIs del Dashboard Operativo.
 *
 * <p>Pre-registra la caché {@value #OPERATIONAL_DASHBOARD_KPIS_CACHE} con estadísticas habilitadas
 * ({@code recordStats()}) para que {@code CacheMetricsRegistrar} de Spring Boot Actuator enlace
 * automáticamente las métricas {@code cache.gets}, {@code cache.evictions} y {@code cache.size}
 * una única vez sin doble registro (RF-21).</p>
 *
 * <p>Cuando la caché está deshabilitada mediante configuración ({@code enabled=false}), expone un
 * {@link NoOpCacheManager} para que el sistema siga operando directamente contra el origen de datos
 * (RF-19). Asimismo, provee un {@link CacheErrorHandler} tolerante a fallos que registra avisos sin
 * propagar excepciones al cliente (RF-18).</p>
 */
@Slf4j
@Configuration
@EnableCaching
@EnableConfigurationProperties(OperationalDashboardCacheProperties.class)
public class OperationalDashboardCacheConfig implements CachingConfigurer {

    /**
     * Nombre de la caché dedicada a los indicadores generales (KPIs) del Dashboard Operativo.
     */
    public static final String OPERATIONAL_DASHBOARD_KPIS_CACHE = "operationalDashboardKpis";

    /**
     * Proporciona el reloj utilizado por Caffeine para calcular la expiración de entradas.
     *
     * <p>Puede sobrescribirse mediante otro bean {@link Ticker} en pruebas automatizadas para
     * verificar la caducidad de forma determinista sin esperas reales.</p>
     *
     * @return reloj del sistema por defecto
     */
    @Bean
    @ConditionalOnMissingBean
    public Ticker operationalDashboardCacheTicker() {
        return Ticker.systemTicker();
    }

    /**
     * Construye el gestor de caché según las propiedades externalizadas de la aplicación.
     *
     * <p>Si la caché está habilitada, crea un {@link CaffeineCacheManager} con la caché
     * {@value #OPERATIONAL_DASHBOARD_KPIS_CACHE} pre-registrada, capacidad máxima acotada, TTL
     * tras escritura, estadísticas activas y el {@link Ticker} inyectado. En caso contrario,
     * devuelve un {@link NoOpCacheManager}.</p>
     *
     * @param properties propiedades de configuración de la caché del Dashboard Operativo
     * @param operationalDashboardCacheTicker reloj usado por Caffeine para la expiración
     * @return instancia de {@link CacheManager} configurada
     */
    @Bean
    public CacheManager cacheManager(
            OperationalDashboardCacheProperties properties,
            Ticker operationalDashboardCacheTicker
    ) {
        if (!properties.isEnabled()) {
            log.info("Cache de KPIs del Dashboard Operativo deshabilitada; se utiliza NoOpCacheManager");
            return new NoOpCacheManager();
        }

        long maxSize = properties.resolveMaxSize();
        long ttlSeconds = properties.resolveTtlSeconds();

        CaffeineCacheManager cacheManager = new CaffeineCacheManager();
        cacheManager.setCacheNames(List.of(OPERATIONAL_DASHBOARD_KPIS_CACHE));
        cacheManager.setCaffeine(
                Caffeine.newBuilder()
                        .maximumSize(maxSize)
                        .expireAfterWrite(Duration.ofSeconds(ttlSeconds))
                        .recordStats()
                        .ticker(operationalDashboardCacheTicker)
        );
        return cacheManager;
    }

    /**
     * Devuelve un manejador de errores de caché tolerante a fallos que registra avisos en el log
     * sin interrumpir el flujo normal de la aplicación (RF-18).
     *
     * @return implementación de {@link CacheErrorHandler} que no propaga excepciones
     */
    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            @Override
            public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
                log.warn(
                        "Error al leer en la cache '{}' para la clave '{}'; se omite la cache: {}",
                        cache != null ? cache.getName() : "desconocida",
                        key,
                        exception.getMessage()
                );
            }

            @Override
            public void handleCachePutError(RuntimeException exception, Cache cache, Object key, Object value) {
                log.warn(
                        "Error al escribir en la cache '{}' para la clave '{}'; se continua sin cachear: {}",
                        cache != null ? cache.getName() : "desconocida",
                        key,
                        exception.getMessage()
                );
            }

            @Override
            public void handleCacheEvictError(RuntimeException exception, Cache cache, Object key) {
                log.warn(
                        "Error al invalidar la clave '{}' en la cache '{}': {}",
                        key,
                        cache != null ? cache.getName() : "desconocida",
                        exception.getMessage()
                );
            }

            @Override
            public void handleCacheClearError(RuntimeException exception, Cache cache) {
                log.warn(
                        "Error al limpiar la cache '{}': {}",
                        cache != null ? cache.getName() : "desconocida",
                        exception.getMessage()
                );
            }
        };
    }
}
