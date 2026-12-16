# Tarea 08 — Interfaz de usuario (Frontend) y verificación

## Objetivo

Cubrir con tests la interfaz de usuario de la feature 017 ya implementada:

- Listado paginado de reportes ciudadanos vinculados en el detalle de incidencia de operador, con badges de revisión (Pendiente/Confirmado), adjuntos y acciones de Confirmar/Desvincular.
- Contador `reportCount` en el detalle de incidencia.
- Vista privada "Mi Reporte" para ciudadano, sin consultar adjuntos de la incidencia ni mostrar la sección de reportes de otros reportantes.
- Columna "Reportes" y paso del reporte propio (`myReport`) al modal en "Mis incidencias".

No se ha añadido funcionalidad nueva ni se ha modificado el backend.

## Archivos tocados

- `frontend/src/components/Map/IncidentReportsSection.test.jsx` — añadido test de paginación (página 1 → 2, parámetros `{ page, size }` y contenido recargado).
- `frontend/src/components/Map/IncidentDetailModal.test.jsx` — añadidos mocks de `getIncidentReports`/`confirmIncidentReport`/`unlinkIncidentReport` y tests de: contador `reportCount`, vista "Mi Reporte" (sin `getIncidentAttachments` y sin `IncidentReportsSection`) y sección de reportes vinculados para `OPERATOR`.
- `frontend/src/pages/MyIncidentsPage.test.jsx` — añadidos tests de contador de reportes en la tabla y de apertura del detalle con `myReport` sin datos de otros reportantes.
- `features/017-unificacion-reportes-ciudadanos/tasks.md` — subtareas de la Tarea 08 marcadas como completadas.
- `docs/017-unificacion-reportes-ciudadanos/08-tarea.md` — este documento.

## Decisiones

- No se modificó ningún componente de producción: los tests existentes y los nuevos pasan con el código ya implementado, por lo que no se detectaron bugs que corregir.
- En el test de `OPERATOR` se añadieron al mock del servicio los métodos de reportes, ya que `IncidentReportsSection` los invoca al montarse para operadores y administradores.
- La vista ciudadana se valida comprobando tres cosas: aparece "Mi Reporte", `getIncidentAttachments` no se invoca y no se renderiza la sección de reportes vinculados (privacidad de otros reportantes).

## Comandos y resultado

```
cd frontend && npm test -- --run
Test Files  40 passed (40)
     Tests  354 passed (354)
  Duration  12.07s
```

```
cd frontend && npm run lint
eslint . (sin salida, sin errores ni avisos)
```

Fallos: 0.

## Siguiente paso

Validación de criterios de aceptación de `spec.md` mediante `sdd-validate`; por eso la Tarea 08 permanece como `[ ]` en `tasks.md`.
