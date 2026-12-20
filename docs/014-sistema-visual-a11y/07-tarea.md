# Tarea 07: Migracion de modales de triaje y operador a `<dialog>` nativo

**Feature:** `014-sistema-visual-a11y`  
**Requisitos:** RF-15, RF-16, RF-17, NFR-1

## Resumen de cambios

Siguiendo el patron de `<dialog>` nativo implementado en `IncidentDetailModal.jsx` y `CreateIncidentModal.jsx`, se migraron los siguientes modales manteniendo intacta su API de props y sin modificar ficheros `.css`:

1. `frontend/src/components/Triage/AssignmentModal.jsx`
2. `frontend/src/components/Triage/ReasonModal.jsx`
3. `frontend/src/components/Triage/ResolveIncidentModal.jsx`
4. `frontend/src/components/Triage/PriorityAssistantModal.jsx`
5. Modal embebido de muro de comentarios en `frontend/src/pages/OperatorPanelPage.jsx`

En todos ellos:
- Se reemplazo el contenedor `<div className="modal-backdrop">` + `<div role="dialog" aria-modal="true">` por `<dialog ref={dialogRef} aria-labelledby="..." onCancel={handleCancel} onClick={handleBackdropClick}>` sin `role="dialog"` ni `aria-modal` duplicados.
- Se gestiona el ciclo de vida con `showModal()` / `close()` en `useEffect`.
- Se escucha el evento nativo `cancel` (tecla `Escape`) con `e.preventDefault()`, bloqueando el cierre cuando existe una operacion en curso (`saving`, `deactivatingId` o `loading`).
- Se bloquea el scroll de fondo con `document.body.style.overflow = 'hidden'` restaurando el valor previo al cerrar.
- Se restaura el foco al elemento previo (`previousFocusRef`) con `{ preventScroll: true }`, usando como fallback `document.querySelector('main') || document.body`.

## Pruebas unitarias adaptadas

Se anadio el stub de `HTMLDialogElement.prototype.showModal` y `HTMLDialogElement.prototype.close` en `beforeEach` para jsdom en:
- `frontend/src/components/Triage/AssignmentModal.test.jsx`
- `frontend/src/components/Triage/ReasonModal.test.jsx`
- `frontend/src/components/Triage/ResolveIncidentModal.test.jsx`
- `frontend/src/components/Triage/PriorityAssistantModal.test.jsx`
- `frontend/src/pages/OperatorPanelPage.test.jsx`
