# 014 — Sistema visual, navegación responsive y accesibilidad — Reparación (`repare.md`)

**Veredicto de validación (`sdd-validate`):** **FALLIDA (1 fallo menor en suite de tests de integración de página)**

## Fallos detectados

### 1. Test fallido en `frontend/src/pages/MyIncidentsPage.test.jsx`
- **Test:** `abre y cierra el modal IncidentDetailModal al pulsar "Ver detalle" visualizando comentarios públicos` (línea 345)
- **Causa:** `IncidentDetailModal` fue migrado a `<dialog>` nativo (`showModal()`/`close()`), pero `MyIncidentsPage.test.jsx` no añade stub de `HTMLDialogElement.prototype.showModal` / `close` en `jsdom`. Al no marcarse el atributo `open`, `@testing-library/dom` no expone el botón `Cerrar modal de detalle` como accesible.
- **Acción requerida:** Añadir stub de `HTMLDialogElement.prototype.showModal` y `HTMLDialogElement.prototype.close` en `frontend/src/pages/MyIncidentsPage.test.jsx` (o globalmente en `frontend/src/setupTests.js`) y volver a ejecutar `npm run test:coverage`.

## Estado de verificaciones restantes

- **`npm run lint`:** 0 errores, 0 advertencias.
- **`npm test` / `npm run test:coverage`:** 42/43 ficheros de test en verde (401/402 tests aprobados).
- **`npm run build`:** Build completado correctamente (`dist/assets/index-DJ6harpj.css`: `18.39 kB`, gzip `7.41 kB`).
- **Pendiente de verificación manual en navegador real:** `RF-15` a `RF-17` (`top-layer`, foco atrapado y `cancel` nativo de `<dialog>`), `RF-21` (`prefers-reduced-motion`), contrastes 4,5:1 / 3:1 en modo claro/oscuro, desbordamiento horizontal a 320 px y auditoría Lighthouse Accessibility ≥ 95 (`NFR-4`).
