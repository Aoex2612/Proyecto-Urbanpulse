package org.bulbaseros.service.cache;

import com.github.benmanes.caffeine.cache.Ticker;
import org.bulbaseros.config.OperationalDashboardCacheConfig;
import org.bulbaseros.config.OperationalDashboardCacheProperties;
import org.bulbaseros.dto.v2.OperationalDashboardKpisResponseV2;
import org.bulbaseros.service.OperationalDashboardService;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias para {@link OperationalDashboardKpisCache}.
 */
class OperationalDashboardKpisCacheTest {

    private static OperationalDashboardKpisResponseV2 sampleResponse(long active) {
        return OperationalDashboardKpisResponseV2.builder()
                .activeIncidents(active)
                .generatedAt(OffsetDateTime.of(2026, 5, 1, 10, 0, 0, 0, ZoneOffset.UTC))
                .build();
    }

    private static OperationalDashboardKpisCacheKey sampleKey() {
        return OperationalDashboardKpisCacheKey.from(
                new OperationalDashboardService.CallerScope(false, null),
                null, null, null, null, null, null, null, false
        );
    }

    @Test
    void getOrComputeCachesResultOnMissAndReturnsHitOnSecondCall() {
        CacheManager cacheManager = new ConcurrentMapCacheManager(
                OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE);
        OperationalDashboardKpisCache kpisCache = new OperationalDashboardKpisCache(cacheManager);
        OperationalDashboardKpisCacheKey key = sampleKey();
        AtomicInteger calls = new AtomicInteger();

        OperationalDashboardKpisResponseV2 first = kpisCache.getOrCompute(key, () -> sampleResponse(calls.incrementAndGet()));
        OperationalDashboardKpisResponseV2 second = kpisCache.getOrCompute(key, () -> sampleResponse(calls.incrementAndGet()));

        assertEquals(1, calls.get());
        assertSame(first, second);
        assertEquals(1L, second.getActiveIncidents());
    }

    @Test
    void evictNowClearsCachedEntries() {
        CacheManager cacheManager = new ConcurrentMapCacheManager(
                OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE);
        OperationalDashboardKpisCache kpisCache = new OperationalDashboardKpisCache(cacheManager);
        OperationalDashboardKpisCacheKey key = sampleKey();
        AtomicInteger calls = new AtomicInteger();

        kpisCache.getOrCompute(key, () -> sampleResponse(calls.incrementAndGet()));
        kpisCache.evictNow();
        OperationalDashboardKpisResponseV2 afterEvict = kpisCache.getOrCompute(key, () -> sampleResponse(calls.incrementAndGet()));

        assertEquals(2, calls.get());
        assertEquals(2L, afterEvict.getActiveIncidents());
    }

    @Test
    void evictAfterCommitExecutesImmediatelyWhenNoTransactionSynchronizationIsActive() {
        CacheManager cacheManager = mock(CacheManager.class);
        Cache cache = mock(Cache.class);
        when(cacheManager.getCache(OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE))
                .thenReturn(cache);

        OperationalDashboardKpisCache kpisCache = new OperationalDashboardKpisCache(cacheManager);
        kpisCache.evictAfterCommit();

        verify(cache).clear();
    }

    @Test
    void evictAfterCommitDefersClearUntilAfterCommitWhenSynchronizationIsActive() {
        CacheManager cacheManager = mock(CacheManager.class);
        Cache cache = mock(Cache.class);
        when(cacheManager.getCache(OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE))
                .thenReturn(cache);
        OperationalDashboardKpisCache kpisCache = new OperationalDashboardKpisCache(cacheManager);

        TransactionSynchronizationManager.initSynchronization();
        try {
            kpisCache.evictAfterCommit();
            verify(cache, never()).clear();

            for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCommit();
            }
            verify(cache).clear();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void getOrComputeFallsBackToLoaderWhenCacheIsMissing() {
        CacheManager cacheManager = mock(CacheManager.class);
        when(cacheManager.getCache(OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE))
                .thenReturn(null);
        OperationalDashboardKpisCache kpisCache = new OperationalDashboardKpisCache(cacheManager);
        OperationalDashboardKpisResponseV2 expected = sampleResponse(5L);

        OperationalDashboardKpisResponseV2 result = kpisCache.getOrCompute(sampleKey(), () -> expected);

        assertSame(expected, result);
    }

    @Test
    void getOrComputeFallsBackTransparentlyWhenCacheGetThrows() {
        CacheManager cacheManager = mock(CacheManager.class);
        Cache cache = mock(Cache.class);
        when(cacheManager.getCache(OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE))
                .thenReturn(cache);
        when(cache.get(any(), any(Callable.class)))
                .thenThrow(new IllegalStateException("fallo de lectura"));

        OperationalDashboardKpisCache kpisCache = new OperationalDashboardKpisCache(cacheManager);
        OperationalDashboardKpisResponseV2 expected = sampleResponse(7L);

        OperationalDashboardKpisResponseV2 result = kpisCache.getOrCompute(sampleKey(), () -> expected);

        assertSame(expected, result);
    }

    @Test
    void getOrComputeReturnsAlreadyLoadedValueWhenCacheFailsAfterLoaderRuns() {
        CacheManager cacheManager = mock(CacheManager.class);
        Cache cache = mock(Cache.class);
        when(cacheManager.getCache(OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE))
                .thenReturn(cache);
        when(cache.get(any(), any(Callable.class))).thenAnswer(invocation -> {
            Callable<?> loaderCallable = invocation.getArgument(1);
            loaderCallable.call();
            throw new IllegalStateException("fallo de almacenamiento interno");
        });

        OperationalDashboardKpisCache kpisCache = new OperationalDashboardKpisCache(cacheManager);
        AtomicInteger calls = new AtomicInteger();
        OperationalDashboardKpisResponseV2 expected = sampleResponse(9L);

        OperationalDashboardKpisResponseV2 result = kpisCache.getOrCompute(sampleKey(), () -> {
            calls.incrementAndGet();
            return expected;
        });

        assertSame(expected, result);
        assertEquals(1, calls.get());
    }

    @Test
    void getOrComputePropagatesLoaderExceptionWithoutBlockingSubsequentCalls() {
        OperationalDashboardCacheProperties properties = new OperationalDashboardCacheProperties();
        properties.setEnabled(true);
        properties.setTtlSeconds(60L);
        properties.setMaxSize(500L);

        OperationalDashboardCacheConfig config = new OperationalDashboardCacheConfig();
        CacheManager cacheManager = config.cacheManager(properties, Ticker.systemTicker());
        OperationalDashboardKpisCache kpisCache = new OperationalDashboardKpisCache(cacheManager);
        OperationalDashboardKpisCacheKey key = sampleKey();
        AtomicInteger calls = new AtomicInteger();

        IllegalStateException thrown = assertThrows(IllegalStateException.class, () ->
                kpisCache.getOrCompute(key, () -> {
                    calls.incrementAndGet();
                    throw new IllegalStateException("fallo simulado en BD");
                })
        );

        assertEquals("fallo simulado en BD", thrown.getMessage());
        assertEquals(1, calls.get());

        // El fallo no deja bloqueada ni contaminada la entrada: la siguiente llamada recalcula bien
        OperationalDashboardKpisResponseV2 recovered = kpisCache.getOrCompute(key, () -> {
            calls.incrementAndGet();
            return sampleResponse(42L);
        });

        assertEquals(2, calls.get());
        assertEquals(42L, recovered.getActiveIncidents());
    }

    @Test
    void getOrComputeExecutesLoaderOnlyOnceOnConcurrentMisses() throws Exception {
        OperationalDashboardCacheProperties properties = new OperationalDashboardCacheProperties();
        properties.setEnabled(true);
        properties.setTtlSeconds(60L);
        properties.setMaxSize(500L);

        OperationalDashboardCacheConfig config = new OperationalDashboardCacheConfig();
        CacheManager cacheManager = config.cacheManager(properties, Ticker.systemTicker());
        OperationalDashboardKpisCache kpisCache = new OperationalDashboardKpisCache(cacheManager);
        OperationalDashboardKpisCacheKey key = sampleKey();

        int threadCount = 4;
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch loaderEntered = new CountDownLatch(1);
        CountDownLatch releaseLoader = new CountDownLatch(1);
        AtomicInteger loaderCalls = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);

        try {
            List<Future<OperationalDashboardKpisResponseV2>> futures = new ArrayList<>();
            for (int i = 0; i < threadCount; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return kpisCache.getOrCompute(key, () -> {
                        int callNum = loaderCalls.incrementAndGet();
                        loaderEntered.countDown();
                        try {
                            releaseLoader.await(5, TimeUnit.SECONDS);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            throw new RuntimeException(e);
                        }
                        return sampleResponse(callNum);
                    });
                }));
            }

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertTrue(loaderEntered.await(5, TimeUnit.SECONDS));
            releaseLoader.countDown();

            OperationalDashboardKpisResponseV2 firstResult = futures.get(0).get(5, TimeUnit.SECONDS);
            for (Future<OperationalDashboardKpisResponseV2> future : futures) {
                assertSame(firstResult, future.get(5, TimeUnit.SECONDS));
            }

            assertEquals(1, loaderCalls.get());
            assertEquals(1L, firstResult.getActiveIncidents());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void evictNowDoesNotPropagateWhenCacheClearThrows() {
        CacheManager cacheManager = mock(CacheManager.class);
        Cache cache = mock(Cache.class);
        when(cacheManager.getCache(OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE))
                .thenReturn(cache);
        doThrow(new IllegalStateException("fallo de limpieza")).when(cache).clear();

        OperationalDashboardKpisCache kpisCache = new OperationalDashboardKpisCache(cacheManager);
        kpisCache.evictNow();

        verify(cache).clear();
    }

    @Test
    void caffeineCacheManagerHandlesHitsMissesAndExpiresAfter60SecondsWithFakeTicker() {
        AtomicLong nanos = new AtomicLong(0L);
        Ticker fakeTicker = nanos::get;

        OperationalDashboardCacheProperties properties = new OperationalDashboardCacheProperties();
        properties.setEnabled(true);
        properties.setTtlSeconds(60L);
        properties.setMaxSize(500L);

        OperationalDashboardCacheConfig config = new OperationalDashboardCacheConfig();
        CacheManager cacheManager = config.cacheManager(properties, fakeTicker);
        OperationalDashboardKpisCache kpisCache = new OperationalDashboardKpisCache(cacheManager);

        OperationalDashboardKpisCacheKey key = sampleKey();
        AtomicInteger calls = new AtomicInteger();

        OperationalDashboardKpisResponseV2 first = kpisCache.getOrCompute(key, () -> sampleResponse(calls.incrementAndGet()));
        assertEquals(1, calls.get());

        // Antes de 60 segundos -> hit
        nanos.addAndGet(Duration.ofSeconds(59).toNanos());
        OperationalDashboardKpisResponseV2 hit = kpisCache.getOrCompute(key, () -> sampleResponse(calls.incrementAndGet()));
        assertEquals(1, calls.get());
        assertSame(first, hit);

        // Al alcanzar exactamente 60 segundos -> miss y recálculo
        nanos.addAndGet(Duration.ofSeconds(1).toNanos());
        OperationalDashboardKpisResponseV2 afterExpiry = kpisCache.getOrCompute(key, () -> sampleResponse(calls.incrementAndGet()));
        assertEquals(2, calls.get());
        assertEquals(2L, afterExpiry.getActiveIncidents());
    }

    @Test
    void caffeineCacheEvictsEntriesWhenExceedingMaxSize() {
        OperationalDashboardCacheProperties properties = new OperationalDashboardCacheProperties();
        properties.setEnabled(true);
        properties.setTtlSeconds(60L);
        properties.setMaxSize(2L);

        OperationalDashboardCacheConfig config = new OperationalDashboardCacheConfig();
        CacheManager cacheManager = config.cacheManager(properties, Ticker.systemTicker());
        OperationalDashboardKpisCache kpisCache = new OperationalDashboardKpisCache(cacheManager);

        OperationalDashboardService.CallerScope global = new OperationalDashboardService.CallerScope(false, null);
        OperationalDashboardKpisCacheKey key1 = OperationalDashboardKpisCacheKey.from(
                global, "cat1", null, null, null, null, null, null, false);
        OperationalDashboardKpisCacheKey key2 = OperationalDashboardKpisCacheKey.from(
                global, "cat2", null, null, null, null, null, null, false);
        OperationalDashboardKpisCacheKey key3 = OperationalDashboardKpisCacheKey.from(
                global, "cat3", null, null, null, null, null, null, false);

        kpisCache.getOrCompute(key1, () -> sampleResponse(1L));
        kpisCache.getOrCompute(key2, () -> sampleResponse(2L));
        kpisCache.getOrCompute(key3, () -> sampleResponse(3L));

        CaffeineCache caffeineCache = assertInstanceOf(
                CaffeineCache.class,
                cacheManager.getCache(OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE));
        caffeineCache.getNativeCache().cleanUp();

        assertTrue(caffeineCache.getNativeCache().estimatedSize() <= 2L);
        assertTrue(caffeineCache.getNativeCache().stats().evictionCount() >= 1L);
    }

    @Test
    void disabledCacheUsesNoOpCacheManagerAndRecomputesEveryTime() {
        OperationalDashboardCacheProperties properties = new OperationalDashboardCacheProperties();
        properties.setEnabled(false);

        OperationalDashboardCacheConfig config = new OperationalDashboardCacheConfig();
        CacheManager cacheManager = config.cacheManager(properties, Ticker.systemTicker());
        assertInstanceOf(NoOpCacheManager.class, cacheManager);

        OperationalDashboardKpisCache kpisCache = new OperationalDashboardKpisCache(cacheManager);
        AtomicInteger calls = new AtomicInteger();

        OperationalDashboardKpisResponseV2 first = kpisCache.getOrCompute(sampleKey(), () -> sampleResponse(calls.incrementAndGet()));
        OperationalDashboardKpisResponseV2 second = kpisCache.getOrCompute(sampleKey(), () -> sampleResponse(calls.incrementAndGet()));

        assertEquals(2, calls.get());
        assertEquals(1L, first.getActiveIncidents());
        assertEquals(2L, second.getActiveIncidents());
    }

    @Test
    void propertiesFallbackToSafeDefaultsWhenValuesAreNonPositive() {
        OperationalDashboardCacheProperties properties = new OperationalDashboardCacheProperties();

        properties.setTtlSeconds(0L);
        properties.setMaxSize(0L);
        assertEquals(OperationalDashboardCacheProperties.DEFAULT_TTL_SECONDS, properties.resolveTtlSeconds());
        assertEquals(OperationalDashboardCacheProperties.DEFAULT_MAX_SIZE, properties.resolveMaxSize());

        properties.setTtlSeconds(-15L);
        properties.setMaxSize(-100L);
        assertEquals(60L, properties.resolveTtlSeconds());
        assertEquals(500L, properties.resolveMaxSize());
    }
}
