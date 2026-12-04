import { describe, it, expect } from 'vitest';
import {
  decodeId,
  decodeStatus,
  decodePriority,
  decodeCategory,
  decodeCreatedAt,
  decodeMapIncident,
} from './mapIncidentCodec';

describe('mapIncidentCodec', () => {
  const compactId = 'AAAAAAAAQACAAAAAAAAAAQ';
  const canonicalId = '00000000-0000-4000-8000-000000000001';

  describe('decodeId', () => {
    it('decodifica un UUID Base64url sin relleno a su forma canonica', () => {
      expect(decodeId(compactId)).toBe(canonicalId);
    });

    it('conserva UUID canonicos y valores de otros endpoints sin codificar', () => {
      expect(decodeId(canonicalId)).toBe(canonicalId);
      expect(decodeId('inc-centro')).toBe('inc-centro');
      expect(decodeId(null)).toBeNull();
      expect(decodeId(undefined)).toBeUndefined();
    });

    it('conserva cadenas de 22 caracteres que no decodifican a 16 bytes', () => {
      const invalid = 'abcdefghijklmnopqrstuv';
      expect(decodeId(invalid)).toBe(invalid);
    });
  });

  describe('diccionarios de estado, prioridad y categoria', () => {
    it('decodifica los codigos compactos a los nombres del enum', () => {
      expect(decodeStatus('R')).toBe('REPORTED');
      expect(decodeStatus('I')).toBe('IN_PROGRESS');
      expect(decodeStatus('C')).toBe('CLOSED');
      expect(decodePriority('M')).toBe('MEDIUM');
      expect(decodePriority('C')).toBe('CRITICAL');
    });

    it('decodifica las categorias del conjunto de datos', () => {
      expect(decodeCategory('AL')).toBe('Alumbrado');
      expect(decodeCategory('LB')).toBe('Limpieza y Basuras');
      expect(decodeCategory('PV')).toBe('Pavimento y Aceras');
      expect(decodeCategory('PI')).toBe('Pintadas y Vandalismo');
    });

    it('conserva los valores completos procedentes de /incidents/search', () => {
      expect(decodeStatus('REPORTED')).toBe('REPORTED');
      expect(decodePriority('HIGH')).toBe('HIGH');
      expect(decodeCategory('Vias Publicas')).toBe('Vias Publicas');
      expect(decodeCategory('Alumbrado')).toBe('Alumbrado');
    });

    it('conserva codigos desconocidos y valores nulos', () => {
      expect(decodeStatus('X')).toBe('X');
      expect(decodePriority(undefined)).toBeUndefined();
      expect(decodeCategory(null)).toBeNull();
    });
  });

  describe('decodeCreatedAt', () => {
    it('amplia la fecha compacta a ISO UTC', () => {
      expect(decodeCreatedAt('2026-11-26')).toBe('2026-11-26T00:00:00.000Z');
    });

    it('conserva marcas temporales completas', () => {
      const iso = '2026-11-26T00:30:00+01:00';
      expect(decodeCreatedAt(iso)).toBe(iso);
    });
  });

  describe('decodeMapIncident', () => {
    it('normaliza un marcador compacto sin incorporar datos personales', () => {
      const result = decodeMapIncident({
        id: compactId,
        title: 'Farola apagada en la plaza',
        category: 'AL',
        latitude: 36.7213,
        longitude: -4.4214,
        status: 'R',
        priority: 'H',
        createdAt: '2026-11-26',
      });

      expect(result).toEqual({
        id: canonicalId,
        title: 'Farola apagada en la plaza',
        category: 'Alumbrado',
        latitude: 36.7213,
        longitude: -4.4214,
        status: 'REPORTED',
        priority: 'HIGH',
        createdAt: '2026-11-26T00:00:00.000Z',
      });
      expect(result).not.toHaveProperty('citizenEmail');
      expect(result).not.toHaveProperty('activeAssignments');
    });

    it('es idempotente sobre un marcador ya decodificado', () => {
      const once = decodeMapIncident({ id: compactId, status: 'A', category: 'MU' });
      expect(decodeMapIncident(once)).toEqual(once);
    });
  });
});
