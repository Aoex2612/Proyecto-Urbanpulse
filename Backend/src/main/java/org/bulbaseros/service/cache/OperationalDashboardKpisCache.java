package org.bulbaseros.service.cache;

import lombok.extern.slf4j.Slf4j;
import org.bulbaseros.config.OperationalDashboardCacheConfig;
import org.bulbaseros.dto.v2.OperationalDashboardKpisResponseV2;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.function.Supplier;

/**
 * Componente encargado de gestionar la lectura, almacenamiento e invalidación de la caché
 * de KPIs del Dashboard Operativo sobre la abstracción {@link CacheManager} de Spring.
 * <p>
 * Proporciona degradación transparente ante fallos internos en las operaciones de lectura,
 * escritura o limpieza (RF-18) e invalidación diferida al {@code afterCommit} cuando existe
 * sincronización transaccional activa para evitar datos inconsistentes ante rollbacks (RF-17).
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
     * búsqueda o error interno de caché, los calcula mediante el {@code loader} proporcionado.
     * <p>
     * Si la caché no está disponible o produce cualquier {@link RuntimeException} al leer o
     * escribir, registra un aviso en el log y continúa con el resultado calculado sin propagar
     * la excepción (RF-18).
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
        if (cache == null) {
            return loader.get();
        }

        try {
            OperationalDashboardKpisResponseV2 cached =
                    cache.get(key, OperationalDashboardKpisResponseV2.class);
            if (cached != null) {
                return cached;
            }
        } catch (RuntimeException ex) {
            log.warn(
                    "Error al leer la cache '{}' para la clave '{}'; se calcula directamente desde el origen de datos: {}",
                    OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE,
                    key,
                    ex.getMessage()
            );
            return loader.get();
        }

        OperationalDashboardKpisResponseV2 computed = loader.get();
        if (computed != null) {
            try {
                cache.put(key, computed);
            } catch (RuntimeException ex) {
                log.warn(
                        "Error al almacenar en la cache '{}' para la clave '{}'; se devuelve el resultado calculado: {}",
                        OperationalDashboardCacheConfig.OPERATIONAL_DASHBOARD_KPIS_CACHE,
                        key,
                        ex.getMessage()
                );
            }
        }
        return computed;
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
