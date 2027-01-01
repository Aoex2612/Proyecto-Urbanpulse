package org.bulbaseros.service.cache;

import lombok.extern.slf4j.Slf4j;
import org.bulbaseros.config.OperationalDashboardCacheConfig;
import org.bulbaseros.dto.v2.OperationalDashboardKpisResponseV2;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.support.NoOpCache;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * Componente encargado de gestionar la lectura, almacenamiento e invalidación de la caché
 * de KPIs del Dashboard Operativo sobre la abstracción {@link CacheManager} de Spring.
 * <p>
 * Utiliza la carga atómica nativa {@link Cache#get(Object, java.util.concurrent.Callable)}
 * para evitar cálculos duplicados ante múltiples {@code misses} concurrentes sobre la misma clave
 * (<em>thundering herd</em>, RF-22). Proporciona degradación transparente ante fallos internos
 * de caché (RF-18), propagación directa de excepciones del {@code loader} sin bloquear intentos
 * posteriores (RF-23) e invalidación diferida al {@code afterCommit} cuando existe sincronización
 * transaccional activa para evitar datos inconsistentes ante rollbacks (RF-17).
 * </p>
 * <p>
 * Si una invalidación total ({@link #evictNow()}) coincide durante el cálculo en vuelo de una
 * lectura previa, se asume consistencia eventual acotada al TTL configurable (60 s por defecto).
 * </p>
 */
@Slf4j
@Component
public class OperationalDashboardKpisCache {

    private final CacheManager cacheManager;

    /**
     * Crea una nueva instancia del gestor de caché de KPIs operativos.
     *
     * @param cacheManager Gestor de caché de Spring configurado para la aplicación.
     */
    public OperationalDashboardKpisCache(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    /**
     * Obtiene los KPIs asociados a la clave indicada desde la caché o, en caso de fallo de
     * búsqueda, los calcula una sola vez por clave concurrente mediante
     * {@link Cache#get(Object, java.util.concurrent.Callable)} (RF-22).
     * <p>
     * Si el propio {@code loader} lanza una excepción, esta se desenvuelve y propaga sin
     * almacenarse en caché ni reejecutarse como fallo de caché (RF-23). Si la caché no está
     * disponible o produce cualquier otra {@link RuntimeException}, registra un aviso en el log
     * y devuelve el resultado calculado directamente sin propagar el fallo de caché (RF-18).
     * </p>
     *
     * @param key    Clave canónica normalizada de la consulta.
     * @param loader Proveedor que calcula los KPIs sobre el origen de datos ante un fallo de caché.
     * @return Respuesta de KPIs recuperada de caché o recién calculada.
     */
    public OperationalDashboardKpisResponseV2 getOrCompute(
            OperationalDashboardKpisCacheKey key,
            Supplier<OperationalDashboardKpisResponseV2> loader
    ) {
        Cache cache = cacheManager.getCache(OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE);
        if (cache == null || cache instanceof NoOpCache) {
            return loader.get();
        }

        AtomicBoolean loaderExecuted = new AtomicBoolean(false);
        AtomicReference<OperationalDashboardKpisResponseV2> loadedValue = new AtomicReference<>();

        try {
            return cache.get(key, () -> {
                loaderExecuted.set(true);
                OperationalDashboardKpisResponseV2 computed = loader.get();
                loadedValue.set(computed);
                return computed;
            });
        } catch (Cache.ValueRetrievalException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof RuntimeException runtimeCause) {
                throw runtimeCause;
            }
            if (cause instanceof Error errorCause) {
                throw errorCause;
            }
            throw ex;
        } catch (RuntimeException ex) {
            log.warn(
                    "Error al acceder a la cache '{}' para la clave '{}'; se devuelve el calculo directo desde el origen de datos: {}",
                    OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE,
                    key,
                    ex.getMessage()
            );
            return loaderExecuted.get() ? loadedValue.get() : loader.get();
        }
    }

    /**
     * Programa la invalidación total de la caché de KPIs tras el commit de la transacción actual.
     * <p>
     * Si no hay sincronización transaccional activa, ejecuta la limpieza inmediatamente.
     * </p>
     */
    public void evictAfterCommit() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    evictNow();
                }
            });
        } else {
            evictNow();
        }
    }

    /**
     * Limpia inmediatamente todas las entradas de la caché de KPIs del Dashboard Operativo.
     * <p>
     * Captura cualquier {@link RuntimeException} y registra un aviso sin propagar el error (RF-18).
     * </p>
     */
    public void evictNow() {
        Cache cache = cacheManager.getCache(OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE);
        if (cache == null) {
            return;
        }
        try {
            cache.clear();
        } catch (RuntimeException ex) {
            log.warn(
                    "Error al limpiar la cache '{}': {}",
                    OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE,
                    ex.getMessage()
            );
        }
    }
}
