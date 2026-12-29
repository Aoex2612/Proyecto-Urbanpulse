# 014 — Sistema visual, navegación responsive y accesibilidad — Reparación (`repare.md`)

**Veredicto de validación (`sdd-validate`):** **RESUELTA**

## Fallos detectados

### 1. Test fallido en `frontend/src/pages/MyIncidentsPage.test.jsx`
- **Test:** `abre y cierra el modal IncidentDetailModal al pulsar "Ver detalle" visualizando comentarios públicos` (línea 345)
- **Causa:** `IncidentDetailModal` fue migrado a `<dialog>` nativo (`showModal()`/`close()`), pero `MyIncidentsPage.test.jsx` no añade stub de `HTMLDialogElement.prototype.showModal` / `close` en `jsdom`. Al no marcarse el atributo `open`, `@testing-library/dom` no expone el botón `Cerrar modal de detalle` como accesible.
- **Acción requerida:** Añadir stub de `HTMLDialogElement.prototype.showModal` y `HTMLDialogElement.prototype.close` en `frontend/src/pages/MyIncidentsPage.test.jsx` (o globalmente en `frontend/src/setupTests.js`) y volver a ejecutar `npm run test:coverage`.
- **Resolución:** Añadido polyfill global en `frontend/src/setupTests.js`. Estado actual: **49/49 ficheros y 474/474 tests aprobados**.

## Observaciones de revisión del PR #118 resueltas

- Estilos globales de `dialog` y `::backdrop` completados en `frontend/src/index.css`.
- Eliminados los envoltorios `div` de los 7 modales `<dialog>` y añadido `min-height: 0` al cuerpo del modal de comentarios.
- Paleta violeta y fallbacks de color restantes migrados a tokens semánticos; acento claro `#0369a1` / hover `#075985`.
- Resets de impresión completos y `div` incluido en `content-visibility: visible !important`.
- Efectos de modales dependientes de `[isOpen]` / `[isCommentsModalOpen]`, con guarda de `dialogRef.current`.
- Restauración de foco unificada con `restoreFocusOrFallback` y nuevas pruebas de backdrop, foco y estructura de comentarios.
- Integración de `origin/develop` resuelta sin conflictos pendientes.

## Estado de verificaciones

- **`npm run lint`:** 0 errores, 0 advertencias.
- **`npm test`:** 49/49 ficheros de test en verde (474/474 tests aprobados).
- **`npm run build`:** Build completado correctamente (`dist/assets/index-B6i6YTha.css`: `19.58 kB`, gzip `7.56 kB`).
- **Pendiente de verificación manual en navegador real:** `RF-15` a `RF-17` (`top-layer`, foco atrapado y `cancel` nativo de `<dialog>`), `RF-21` (`prefers-reduced-motion`), contrastes 4,5:1 / 3:1 en modo claro/oscuro, desbordamiento horizontal a 320 px y auditoría Lighthouse Accessibility ≥ 95 (`NFR-4`).
