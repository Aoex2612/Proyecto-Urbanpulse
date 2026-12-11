/**
 * @fileoverview Tarjeta de contexto externo enriquecido de una incidencia.
 * Muestra la meteorología de AEMET, la resolución territorial bajo demanda y las
 * paradas de EMT cercanas con sus próximos tiempos de llegada. Ante datos
 * ausentes aplica degradación controlada con estados vacíos explícitos.
 */

import { formatDateTime } from '../../utils/dateUtils';
import './ExternalContextCard.css';

/**
 * Propiedades del componente ExternalContextCard.
 *
 * @param {Object} props
 * @param {Object|null} [props.context=null] - Contexto externo de la incidencia.
 * @param {Object|null} [props.context.weather] - Meteorología de AEMET.
 * @param {Object|null} [props.context.emt] - Bloque de paradas de EMT.
 * @param {Array<Object>} [props.context.emt.stops] - Paradas cercanas.
 * @param {string|null} [props.context.district] - Distrito resuelto.
 * @param {string|null} [props.context.neighborhood] - Barrio resuelto.
 * @returns {import('react').JSX.Element} Tarjeta de contexto externo.
 */
export default function ExternalContextCard({ context = null }) {
  const weather = context?.weather;
  const stops = context?.emt?.stops ?? [];
  const district = context?.district;
  const neighborhood = context?.neighborhood;

  return (
    <section className="external-context-card" aria-labelledby="external-context-title">
      <div className="external-context-header">
        <h4 id="external-context-title" className="detail-section-heading">
          <span className="external-context-icon" aria-hidden="true">🚌</span>
          Entorno y Transporte Público
        </h4>
        {(district || neighborhood) && (
          <span className="external-context-territory">
            {[neighborhood, district].filter(Boolean).join(' · ')}
          </span>
        )}
      </div>

      <div className="external-context-weather">
        <span className="external-context-subheading">Meteorología AEMET</span>
        {weather ? (
          <div className="external-context-metrics">
            <div className="external-context-metric">
              <span className="external-context-metric-label">Temperatura</span>
              <strong className="external-context-metric-value">
                {weather.temperature != null ? `${weather.temperature.toFixed(1)} °C` : 'Sin datos'}
              </strong>
            </div>
            <div className="external-context-metric">
              <span className="external-context-metric-label">Precipitación</span>
              <strong className="external-context-metric-value">
                {weather.precipitation != null ? `${weather.precipitation.toFixed(1)} mm` : 'Sin datos'}
              </strong>
            </div>
            <div className="external-context-metric">
              <span className="external-context-metric-label">Viento</span>
              <strong className="external-context-metric-value">
                {weather.windSpeed != null ? `${weather.windSpeed.toFixed(1)} km/h` : 'Sin datos'}
              </strong>
            </div>
            {weather.skyState && (
              <div className="external-context-metric">
                <span className="external-context-metric-label">Cielo</span>
                <strong className="external-context-metric-value">{weather.skyState}</strong>
              </div>
            )}
          </div>
        ) : (
          <p className="external-context-empty">Sin datos meteorológicos disponibles.</p>
        )}
        {weather?.observedAt && (
          <span className="external-context-timestamp">
            Actualizado: {formatDateTime(weather.observedAt)}
          </span>
        )}
      </div>

      <div className="external-context-emt">
        <span className="external-context-subheading">Paradas de EMT cercanas</span>
        {stops.length === 0 ? (
          <p className="external-context-empty">Sin datos de EMT disponibles.</p>
        ) : (
          <ul className="external-context-stops">
            {stops.map((stop) => (
              <li key={stop.stopCode} className="external-context-stop">
                <div className="external-context-stop-header">
                  <strong className="external-context-stop-name">{stop.name}</strong>
                  <span className="external-context-stop-distance">
                    {Number(stop.distanceMeters).toFixed(0)} m
                  </span>
                </div>
                {Array.isArray(stop.lines) && stop.lines.length > 0 && (
                  <span className="external-context-stop-lines">
                    Líneas: {stop.lines.join(', ')}
                  </span>
                )}
                {Array.isArray(stop.arrivals) && stop.arrivals.length > 0 ? (
                  <ul className="external-context-arrivals">
                    {stop.arrivals.map((arrival, index) => (
                      <li key={`${stop.stopCode}-${arrival.line}-${index}`}>
                        <span className="external-context-arrival-line">{arrival.line}</span>
                        <span className="external-context-arrival-destination">
                          {arrival.destination || 'Destino no disponible'}
                        </span>
                        <span className="external-context-arrival-minutes">
                          {arrival.minutes != null ? `${arrival.minutes} min` : 'Sin hora'}
                        </span>
                      </li>
                    ))}
                  </ul>
                ) : (
                  <span className="external-context-empty">Sin llegadas próximas.</span>
                )}
              </li>
            ))}
          </ul>
        )}
      </div>
    </section>
  );
}
