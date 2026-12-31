/**
 * @fileoverview Configuración de runtime del frontend de UrbanPulse.
 * Resuelve las URLs de los servicios permitiendo inyectar valores en tiempo de
 * arranque del contenedor sin reconstruir la imagen.
 */

/** URL local por defecto del Backend. @type {string} */
const DEFAULT_API_URL = 'http://localhost:8080';

/** URL local por defecto del servicio de auditoría. @type {string} */
const DEFAULT_AUDIT_API_URL = 'http://localhost:8082';

/**
 * Resuelve una URL aplicando la precedencia: configuración de runtime,
 * variable de entorno de build y valor por defecto.
 *
 * @param {string|undefined} runtimeValue - Valor inyectado en `window.__URBANPULSE_CONFIG__`.
 * @param {string|undefined} buildValue - Valor de `import.meta.env` en tiempo de build.
 * @param {string} defaultValue - URL local por defecto.
 * @returns {string} URL efectiva para las peticiones.
 */
function resolveUrl(runtimeValue, buildValue, defaultValue) {
  return runtimeValue || buildValue || defaultValue;
}

/**
 * Obtiene la configuración de runtime inyectada por el contenedor.
 *
 * @returns {Record<string, string>} Objeto de configuración o vacío si no existe.
 */
function getRuntimeConfig() {
  if (typeof window === 'undefined') {
    return {};
  }
  const config = window.__URBANPULSE_CONFIG__;
  return config && typeof config === 'object' ? config : {};
}

/**
 * Devuelve la URL base del Backend.
 *
 * @returns {string} URL base de la API principal.
 */
export function getApiUrl() {
  const runtime = getRuntimeConfig();
  return resolveUrl(
    runtime.VITE_API_URL,
    import.meta.env.VITE_API_URL,
    DEFAULT_API_URL
  );
}

/**
 * Devuelve la URL base del servicio de auditoría.
 *
 * @returns {string} URL base de la API de auditoría.
 */
export function getAuditApiUrl() {
  const runtime = getRuntimeConfig();
  return resolveUrl(
    runtime.VITE_AUDIT_API_URL,
    import.meta.env.VITE_AUDIT_API_URL,
    DEFAULT_AUDIT_API_URL
  );
}
