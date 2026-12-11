import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import ExternalContextCard from './ExternalContextCard';

describe('ExternalContextCard', () => {
  const fullContext = {
    weather: {
      temperature: 21.4,
      precipitation: 0.5,
      windSpeed: 15.2,
      skyState: 'Despejado',
      observedAt: '2026-12-05T10:00:00Z',
    },
    emt: {
      stops: [
        {
          stopCode: '1052',
          name: 'Alameda Principal',
          lines: ['1', '2'],
          distanceMeters: 120.4,
          arrivals: [
            { line: '1', destination: 'Centro', minutes: 5 },
            { line: '2', destination: 'La Malagueta', minutes: 12 },
          ],
        },
      ],
    },
    district: 'Centro',
    neighborhood: 'La Alameda',
  };

  it('renderiza meteorología, territorio y paradas de EMT con sus llegadas', () => {
    render(<ExternalContextCard context={fullContext} />);

    expect(screen.getByText(/Entorno y Transporte Público/i)).toBeInTheDocument();
    expect(screen.getByText('21.4 °C')).toBeInTheDocument();
    expect(screen.getByText('0.5 mm')).toBeInTheDocument();
    expect(screen.getByText('15.2 km/h')).toBeInTheDocument();
    expect(screen.getByText('Despejado')).toBeInTheDocument();
    expect(screen.getByText(/La Alameda · Centro/i)).toBeInTheDocument();
    expect(screen.getByText('Alameda Principal')).toBeInTheDocument();
    expect(screen.getByText(/Líneas: 1, 2/i)).toBeInTheDocument();
    expect(screen.getByText('120 m')).toBeInTheDocument();
    expect(screen.getByText('5 min')).toBeInTheDocument();
    expect(screen.getByText('Centro')).toBeInTheDocument();
  });

  it('muestra el estado vacío de EMT cuando no hay paradas', () => {
    render(
      <ExternalContextCard
        context={{ weather: fullContext.weather, emt: { stops: [] } }}
      />
    );

    expect(screen.getByText(/Sin datos de EMT disponibles/i)).toBeInTheDocument();
  });

  it('muestra estados vacíos cuando no hay contexto externo', () => {
    render(<ExternalContextCard context={null} />);

    expect(screen.getByText(/Sin datos meteorológicos disponibles/i)).toBeInTheDocument();
    expect(screen.getByText(/Sin datos de EMT disponibles/i)).toBeInTheDocument();
  });
});
