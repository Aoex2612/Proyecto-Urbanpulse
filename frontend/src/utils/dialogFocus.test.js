/**
 * @fileoverview Pruebas unitarias de las utilidades de foco para diálogos nativos.
 */

import { describe, it, expect, afterEach } from 'vitest';
import { restoreFocusOrFallback } from './dialogFocus';

describe('restoreFocusOrFallback', () => {
  afterEach(() => {
    document.body.innerHTML = '';
    document.body.removeAttribute('tabindex');
  });

  it('restaura el foco en el elemento previo cuando sigue conectado', () => {
    const trigger = document.createElement('button');
    trigger.textContent = 'Abrir';
    document.body.appendChild(trigger);

    const enfocado = restoreFocusOrFallback(trigger);

    expect(enfocado).toBe(trigger);
    expect(document.activeElement).toBe(trigger);
  });

  it('usa main como respaldo y le asigna tabindex -1 si no es enfocable', () => {
    const main = document.createElement('main');
    document.body.appendChild(main);

    const enfocado = restoreFocusOrFallback(null);

    expect(enfocado).toBe(main);
    expect(main).toHaveAttribute('tabindex', '-1');
    expect(document.activeElement).toBe(main);
  });

  it('respeta un tabindex existente en el elemento de respaldo', () => {
    const main = document.createElement('main');
    main.setAttribute('tabindex', '-1');
    document.body.appendChild(main);

    const enfocado = restoreFocusOrFallback(null);

    expect(enfocado).toBe(main);
    expect(main).toHaveAttribute('tabindex', '-1');
    expect(document.activeElement).toBe(main);
  });

  it('recurre a body cuando el elemento previo esta desconectado y no existe main', () => {
    const desconectado = document.createElement('button');

    const enfocado = restoreFocusOrFallback(desconectado);

    expect(enfocado).toBe(document.body);
    expect(document.body).toHaveAttribute('tabindex', '-1');
    expect(document.activeElement).toBe(document.body);
  });
});
