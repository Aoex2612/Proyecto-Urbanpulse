# Tarea 06: Migración de `IncidentDetailModal` y `CreateIncidentModal` a `<dialog>` nativo

## Resumen de cambios

Se han migrado los dos modales principales del mapa de UrbanPulse al elemento nativo `<dialog>` de HTML5 (RF-15, RF-16, RF-17, NFR-1), manteniendo intacta la API de props en ambos componentes:

1. **`frontend/src/components/Map/IncidentDetailModal.jsx`**:
   - Sustituido el contenedor `<div className="modal-backdrop"><div role="dialog" aria-modal="true">` por `<dialog ref={dialogRef} ...>` eliminando `role="dialog"` y `aria-modal="true"` duplicados.
   - Invocación a `dialogRef.current?.showModal()` al abrir y `dialogRef.current?.close()` al cerrar/desmontar.
   - Escucha del evento nativo `cancel` con `e.preventDefault()` para delegar el cierre en `handleDismiss`, eliminando el listener manual de `window.addEventListener('keydown')` para `Escape`.
   - Guardado del elemento con foco previo (`document.activeElement`) al abrir y restauración de foco con `{ preventScroll: true }` al cerrar/desmontar (con fallback a `document.querySelector('main') || document.body` si ya no está conectado al DOM).
   - Bloqueo de scroll del `body` (`document.body.style.overflow = 'hidden'`) mientras el modal está abierto, restaurándolo al cerrar/desmontar.

2. **`frontend/src/components/Map/CreateIncidentModal.jsx`**:
   - Aplicado el mismo patrón nativo de `<dialog>` con `showModal()`/`close()`, gestión de foco previo con fallback, bloqueo y restauración de scroll del `body`, y eliminación del listener manual de `Escape` en `window`.
   - En `handleCancel`, se invoca `e.preventDefault()` y se evita cerrar el modal mientras `isSubmitting` sea `true`.

3. **Pruebas unitarias**:
   - Adaptados `IncidentDetailModal.test.jsx` y `CreateIncidentModal.test.jsx` simulando `HTMLDialogElement.prototype.showModal` y `HTMLDialogElement.prototype.close` en jsdom.
   - Actualizado el test de cierre con `Escape` en `IncidentDetailModal.test.jsx` para despachar el evento nativo `cancel` sobre el elemento `<dialog>`.

## Verificación

- `cd frontend && npm test -- IncidentDetailModal CreateIncidentModal`: 2 archivos pasados (25/25 tests).
- `cd frontend && npm run lint`: sin errores.
