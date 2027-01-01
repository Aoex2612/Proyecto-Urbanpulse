import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { getApiUrl, getAuditApiUrl } from './runtimeConfig';

describe('runtimeConfig', () => {
  beforeEach(() => {
    delete window.__URBANPULSE_CONFIG__;
    vi.unstubAllEnvs();
  });

  afterEach(() => {
    delete window.__URBANPULSE_CONFIG__;
    vi.unstubAllEnvs();
  });

  it('getApiUrl: usa el valor por defecto local si no hay configuración runtime ni build', () => {
    vi.stubEnv('VITE_API_URL', '');

    expect(getApiUrl()).toBe('http://localhost:8080');
  });

  it('getApiUrl: usa VITE_API_URL de build si no hay configuración runtime', () => {
    vi.stubEnv('VITE_API_URL', 'https://api.build.example');

    expect(getApiUrl()).toBe('https://api.build.example');
  });

  it('getApiUrl: la configuración runtime tiene prioridad sobre build y default', () => {
    vi.stubEnv('VITE_API_URL', 'https://api.build.example');
    window.__URBANPULSE_CONFIG__ = { VITE_API_URL: 'https://api.runtime.example' };

    expect(getApiUrl()).toBe('https://api.runtime.example');
  });

  it('getApiUrl: cae a build si la clave runtime está vacía o ausente', () => {
    vi.stubEnv('VITE_API_URL', 'https://api.build.example');
    window.__URBANPULSE_CONFIG__ = { VITE_API_URL: '' };

    expect(getApiUrl()).toBe('https://api.build.example');
  });

  it('getApiUrl: cae al default si la configuración runtime no es un objeto', () => {
    vi.stubEnv('VITE_API_URL', '');
    window.__URBANPULSE_CONFIG__ = null;

    expect(getApiUrl()).toBe('http://localhost:8080');
  });

  it('getAuditApiUrl: usa el valor por defecto local si no hay configuración runtime ni build', () => {
    vi.stubEnv('VITE_AUDIT_API_URL', '');

    expect(getAuditApiUrl()).toBe('http://localhost:8082');
  });

  it('getAuditApiUrl: usa VITE_AUDIT_API_URL de build si no hay configuración runtime', () => {
    vi.stubEnv('VITE_AUDIT_API_URL', 'https://audit.build.example');

    expect(getAuditApiUrl()).toBe('https://audit.build.example');
  });

  it('getAuditApiUrl: la configuración runtime tiene prioridad sobre build y default', () => {
    vi.stubEnv('VITE_AUDIT_API_URL', 'https://audit.build.example');
    window.__URBANPULSE_CONFIG__ = { VITE_AUDIT_API_URL: 'https://audit.runtime.example' };

    expect(getAuditApiUrl()).toBe('https://audit.runtime.example');
  });
});
