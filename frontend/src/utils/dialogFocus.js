/**
 * @fileoverview Utilidades de gestión de foco para diálogos nativos accesibles.
 */

/**
 * Restaura el foco en el elemento que lo tenía antes de abrir el diálogo o, si ya no
 * está disponible, enfoca el contenedor principal (`main`) o `body`. Cuando el elemento
 * de respaldo no es enfocable de forma nativa se le asigna `tabindex="-1"` antes de enfocarlo.
 *
 * @param {Element|null|undefined} previousElement - Elemento que tenía el foco antes de abrir el diálogo.
 * @returns {Element|null} Elemento enfocado finalmente o `null` si no se pudo enfocar ninguno.
 */
export function restoreFocusOrFallback(previousElement) {
  if (
    previousElement &&
    previousElement.isConnected &&
    typeof previousElement.focus === 'function'
  ) {
    previousElement.focus({ preventScroll: true });
    return previousElement;
  }

  const fallback = document.querySelector('main') || document.body;
  if (!fallback || typeof fallback.focus !== 'function') {
    return null;
  }

  if (!fallback.hasAttribute('tabindex')) {
    fallback.setAttribute('tabindex', '-1');
  }

  fallback.focus({ preventScroll: true });
  return fallback;
}
