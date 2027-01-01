package org.bulbaseros.config;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propiedades externalizadas (12-Factor) para configurar la caché de KPIs del Dashboard Operativo.
 *
 * <p>Permite habilitar o deshabilitar la caché y acotar tanto el tiempo de caducidad como la capacidad
 * máxima de entradas mediante propiedades o variables de entorno. Ante valores no válidos
 * ({@code <= 0}), los métodos de resolución aplican automáticamente los valores seguros por defecto
 * registrando un aviso en el log (RF-20).</p>
 */
@Data
@Slf4j
@ConfigurationProperties(prefix = "app.cache.operational-dashboard")
public class OperationalDashboardCacheProperties {

    /** Tiempo de caducidad seguro por defecto en segundos (60 s). */
    public static final long DEFAULT_TTL_SECONDS = 60L;

    /** Número máximo seguro de entradas simultáneas en caché por defecto (500). */
    public static final long DEFAULT_MAX_SIZE = 500L;

    /**
     * Indica si la caché de KPIs del Dashboard Operativo está activa.
     */
    private boolean enabled = true;

    /**
     * Tiempo de expiración desde escritura en segundos. Debe ser un entero positivo.
     */
    private long ttlSeconds = DEFAULT_TTL_SECONDS;

    /**
     * Número máximo de entradas simultáneas permitidas en la caché. Debe ser un entero positivo.
     */
    private long maxSize = DEFAULT_MAX_SIZE;

    /**
     * Devuelve el TTL efectivo en segundos garantizando un valor estrictamente positivo.
     * Si el valor configurado es {@code <= 0}, registra un aviso y devuelve {@value #DEFAULT_TTL_SECONDS}.
     *
     * @return tiempo de caducidad efectivo en segundos ({@code > 0})
     */
    public long resolveTtlSeconds() {
        if (ttlSeconds <= 0) {
            log.warn(
                    "Valor invalido para app.cache.operational-dashboard.ttl-seconds ({}); se aplica valor seguro por defecto: {} s",
                    ttlSeconds,
                    DEFAULT_TTL_SECONDS
            );
            return DEFAULT_TTL_SECONDS;
        }
        return ttlSeconds;
    }

    /**
     * Devuelve el tamaño máximo efectivo de la caché garantizando un valor estrictamente positivo.
     * Si el valor configurado es {@code <= 0}, registra un aviso y devuelve {@value #DEFAULT_MAX_SIZE}.
     *
     * @return número máximo efectivo de entradas en caché ({@code > 0})
     */
    public long resolveMaxSize() {
        if (maxSize <= 0) {
            log.warn(
                    "Valor invalido para app.cache.operational-dashboard.max-size ({}); se aplica valor seguro por defecto: {} entradas",
                    maxSize,
                    DEFAULT_MAX_SIZE
            );
            return DEFAULT_MAX_SIZE;
        }
        return maxSize;
    }
}
