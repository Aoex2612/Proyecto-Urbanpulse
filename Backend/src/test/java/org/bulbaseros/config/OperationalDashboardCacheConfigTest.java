package org.bulbaseros.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.github.benmanes.caffeine.cache.Ticker;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.support.NoOpCacheManager;

/**
 * Pruebas unitarias para {@link OperationalDashboardCacheConfig}.
 */
class OperationalDashboardCacheConfigTest {

    private final OperationalDashboardCacheConfig config = new OperationalDashboardCacheConfig();

    @Test
    void cacheManagerEnabledCreaCaffeineCacheManagerPreRegistradoConStats() {
        OperationalDashboardCacheProperties properties = new OperationalDashboardCacheProperties();
        properties.setEnabled(true);

        CacheManager cacheManager = config.cacheManager(properties, Ticker.systemTicker());

        assertThat(cacheManager).isInstanceOf(CaffeineCacheManager.class);
        assertThat(cacheManager.getCacheNames())
                .containsExactly(OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE);

        Cache cache = cacheManager.getCache(OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE);
        assertThat(cache).isInstanceOf(CaffeineCache.class);

        CaffeineCache caffeineCache = (CaffeineCache) cache;
        assertThat(caffeineCache.get("k1")).isNull();
        caffeineCache.put("k1", "v1");
        assertThat(caffeineCache.get("k1", String.class)).isEqualTo("v1");

        CacheStats stats = caffeineCache.getNativeCache().stats();
        assertThat(stats.missCount()).isEqualTo(1L);
        assertThat(stats.hitCount()).isEqualTo(1L);
    }

    @Test
    void cacheManagerDisabledDevuelveNoOpCacheManager() {
        OperationalDashboardCacheProperties properties = new OperationalDashboardCacheProperties();
        properties.setEnabled(false);

        CacheManager cacheManager = config.cacheManager(properties, Ticker.systemTicker());

        assertThat(cacheManager).isInstanceOf(NoOpCacheManager.class);
    }

    @Test
    void errorHandlerNoPropagaExcepcionesEnGetPutEvictClear() {
        OperationalDashboardCacheProperties properties = new OperationalDashboardCacheProperties();
        CacheManager cacheManager = config.cacheManager(properties, Ticker.systemTicker());
        Cache cache = cacheManager.getCache(OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE);
        CacheErrorHandler errorHandler = config.errorHandler();
        RuntimeException failure = new RuntimeException("fallo simulado de cache");

        assertThatCode(() -> errorHandler.handleCacheGetError(failure, cache, "clave"))
                .doesNotThrowAnyException();
        assertThatCode(() -> errorHandler.handleCachePutError(failure, cache, "clave", "valor"))
                .doesNotThrowAnyException();
        assertThatCode(() -> errorHandler.handleCacheEvictError(failure, cache, "clave"))
                .doesNotThrowAnyException();
        assertThatCode(() -> errorHandler.handleCacheClearError(failure, cache))
                .doesNotThrowAnyException();
    }

    @Test
    void tickerInyectadoControlaExpiracionDeterministaDe60Segundos() {
        AtomicLong nanos = new AtomicLong(0L);
        Ticker fakeTicker = nanos::get;

        OperationalDashboardCacheProperties properties = new OperationalDashboardCacheProperties();
        properties.setEnabled(true);
        properties.setTtlSeconds(60L);

        CacheManager cacheManager = config.cacheManager(properties, fakeTicker);
        Cache cache = cacheManager.getCache(OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE);
        assertThat(cache).isNotNull();

        cache.put("kpi-key", "kpi-value");
        nanos.addAndGet(Duration.ofSeconds(59).toNanos());
        assertThat(cache.get("kpi-key", String.class)).isEqualTo("kpi-value");

        nanos.addAndGet(Duration.ofSeconds(1).toNanos());
        assertThat(cache.get("kpi-key")).isNull();
    }

    @Test
    void operationalDashboardCacheTickerDevuelveSystemTicker() {
        assertThat(config.operationalDashboardCacheTicker()).isSameAs(Ticker.systemTicker());
    }
}
