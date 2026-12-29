# Spec 014 — Sistema visual, navegación responsive y accesibilidad

**Estado:** Aprobada

**Origen:** Issue #60 ([Perf]: Mejora visual y de optimización del Frontend) y auditoría `docs/issue-refactor-frontend.md` (hallazgos C7, C8 y área 4).

## Contexto y objetivo

La interfaz conserva restos de la plantilla inicial (idioma inglés, título genérico, estilos no utilizados y un color de acento ajeno a la paleta real), carece de un sistema de color común y de modo oscuro completo, elimina el indicador de foco en varios controles, no adapta el menú a pantallas pequeñas y reimplementa los modales con `div` y foco atrapado a mano. Esto produce fallos de accesibilidad WCAG 2.1 A/AA y una experiencia degradada en móvil, modo oscuro y navegación por teclado. El objetivo es unificar el sistema visual, hacer la navegación usable en móvil y llevar las vistas principales a un nivel de accesibilidad verificable, sin rediseñar la identidad de la aplicación.

## Usuarios / actores

- **Ciudadano:** usa la aplicación desde móvil y puede navegar con teclado o lector de pantalla.
- **Operador y técnico:** trabajan muchas horas en el panel y necesitan foco visible y contraste correcto.
- **Analista:** consulta vistas densas en escritorio y en modo oscuro.
- **Usuarios con preferencias del sistema:** modo oscuro, movimiento reducido y alto contraste.
- **Equipo de desarrollo:** necesita un sistema de color mantenible y no duplicado.

## Historias de usuario

- **H1:** Como usuario de lector de pantalla, quiero que la página declare su idioma real y que los controles tengan semántica correcta, para entender lo que se anuncia.
- **H2:** Como usuario de teclado, quiero ver siempre dónde está el foco y poder cerrar los modales con Escape, para navegar sin ratón.
- **H3:** Como usuario móvil, quiero un menú que no desborde y que me permita acceder a todas las secciones, para usar la aplicación desde el teléfono.
- **H4:** Como usuario con el sistema en modo oscuro, quiero que todos los textos y controles sean legibles, para no forzar la vista ni cambiar de tema.
- **H5:** Como usuario con movimiento reducido configurado, quiero que la interfaz no anime elementos innecesariamente, para evitar molestias.

## Requisitos funcionales (criterios de aceptación en EARS)

### Idioma, metadatos y limpieza de la plantilla (H1)

- RF-1: EL SISTEMA declarará el español como idioma del documento.
- RF-2: EL SISTEMA mostrará el título `UrbanPulse — Gestión de incidencias urbanas` y una etiqueta `<meta name="description">` de entre 50 y 160 caracteres que describa el propósito de la plataforma.
- RF-3: EL SISTEMA no aplicará estilos de plantilla no utilizados ni restricciones globales de ancho, alineación o borde que obliguen a cada vista a corregirlos.
- RF-4: EL SISTEMA no mostrará controles ni secciones de la plantilla original que no formen parte de la aplicación.

### Color y contraste (H4)

- RF-5: EL SISTEMA usará tokens semánticos (`var(--token)`) definidos en `frontend/src/index.css` para el mismo significado de color en todos los ficheros CSS migrados de `frontend/src/`, sin duplicar la paleta con valores hexadecimales literales fuera de `:root` y `@media (prefers-color-scheme: dark)` (salvo colores de estado de librerías externas o SVG inline no tematizables).
- RF-6: MIENTRAS el sistema operativo esté configurado en modo oscuro, EL SISTEMA adaptará fondos, textos, bordes y controles en todas las vistas y componentes sin soporte previo (`Navbar`, `MyIncidentsPage`, `OperatorPanelPage`, `IncidentFilterBar`, `NotificationBell`, `IncidentCommentsSection`, `Auth` y todos los modales), y unificará los tokens en las vistas que ya cuentan con modo oscuro (`HomePage`, `MapPage`, `Map` y `AnalyticsPage`).
- RF-7: EL SISTEMA garantizará un contraste mínimo de 4,5:1 para texto normal y de 3:1 para texto grande y componentes de interfaz, tanto en modo claro como oscuro.
- RF-8: EL SISTEMA conservará el contraste en los estados normal, hover, foco, activo y deshabilitado.

### Foco y teclado (H2)

- RF-9: CUANDO un usuario navegue con teclado, EL SISTEMA mostrará un indicador de foco visible de al menos 2 píxeles y con contraste mínimo de 3:1.
- RF-10: EL SISTEMA no eliminará el indicador de foco de ningún control interactivo sin ofrecer un sustituto visible.

### Navegación (H3)

- RF-11: CUANDO el ancho de la ventana esté entre 320 y 767 píxeles, EL SISTEMA ofrecerá un menú de navegación colapsable que no produzca desbordamiento horizontal.
- RF-12: CUANDO el menú colapsable se abra o se cierre, EL SISTEMA expondrá su estado expandido o contraído a las tecnologías de asistencia.
- RF-13: EL SISTEMA marcará el enlace de la sección activa como página actual para las tecnologías de asistencia.
- RF-14: EL SISTEMA distinguirá la sección activa por al menos dos medios visuales, no únicamente por color.

### Modales (H2)

- RF-15: CUANDO un modal esté abierto, EL SISTEMA mantendrá el foco dentro de él e impedirá la interacción con el contenido de fondo.
- RF-16: CUANDO el usuario pulse Escape, EL SISTEMA cerrará el modal y devolverá el foco al elemento que lo abrió.
- RF-17: CUANDO un modal se cierre, EL SISTEMA restaurará el foco sin desplazar la página.

### Semántica de filtros (H1)

- RF-18: EL SISTEMA agrupará los filtros de incidencias en una región con nombre accesible y significado semántico.
- RF-19: EL SISTEMA no anunciará dos veces la misma etiqueta en un control de filtro.
- RF-20: CUANDO una búsqueda no devuelva resultados, EL SISTEMA anunciará el estado vacío a las tecnologías de asistencia.

### Movimiento y renderizado (H5)

- RF-21: MIENTRAS la preferencia de movimiento reducido esté activa, EL SISTEMA desactivará las animaciones y transiciones decorativas (rotación de spinners, desplazamientos y transiciones > 0.01s), conservando únicamente cambios de estado instantáneos de color, borde o visibilidad necesarios para la comprensión.
- RF-22: EL SISTEMA aplazará el renderizado mediante `content-visibility: auto` de las secciones secundarias bajo el pliegue en Inicio (bloques posteriores al hero) y Analítica (secciones y gráficos posteriores a las tarjetas KPI superiores), sin cambiar su apariencia final.

## Requisitos no funcionales

- NFR-1: Las vistas principales cumplirán WCAG 2.1 nivel AA en idioma, foco visible, contraste, nombre, rol y valor.
- NFR-2: A 320 píxeles de ancho, ninguna vista principal presentará desplazamiento horizontal de página.
- NFR-3: Con zoom de navegador al 200 %, las vistas principales seguirán siendo operables sin pérdida de contenido.
- NFR-4: La auditoría automática de accesibilidad (Lighthouse Accessibility ≥ 95 o revisión equivalente con axe sin incidencias críticas ni graves) sobre las cinco rutas principales (`/`, `/map`, `/my-incidents`, `/operator-panel`, `/analytics`) no reportará fallos bloqueantes.
- NFR-5: No habrá regresiones visuales en modo claro ni oscuro a 1440, 768 y 390 píxeles de ancho, verificadas mediante inspección visual antes/después en las capturas guardadas durante la ejecución de la tarea de cierre.
- NFR-6: Los cambios de color conservarán la gama principal azul/pizarra actual de la aplicación, unificando únicamente los tonos equivalentes en tokens y completando el modo oscuro.

## Casos límite

- SI el usuario tiene activado el modo oscuro y el modo de alto contraste, ENTONCES EL SISTEMA mantendrá textos y controles legibles.
- SI el usuario navega solo con teclado y abre un modal, ENTONCES EL SISTEMA no permitirá que el foco escape al fondo.
- SI se abre un modal desde otro modal, ENTONCES EL SISTEMA cerrará o apilará el anterior sin dejar el foco perdido.
- SI el usuario reduce el ancho hasta 320 píxeles con el menú abierto, ENTONCES EL SISTEMA mantendrá el menú usable y sin desbordamiento.
- SI el usuario tiene movimiento reducido y se muestra un indicador de carga, ENTONCES EL SISTEMA conservará el estado de carga sin animación.
- SI un control nativo se muestra en modo oscuro, ENTONCES EL SISTEMA evitará combinaciones de fondo y texto ilegibles.
- SI una sección bajo el pliegue se aplaza, ENTONCES EL SISTEMA la mostrará igualmente al hacer scroll o al imprimir (`@media print` forzará `content-visibility: visible`).
- SI el usuario redimensiona la ventana de móvil (< 768 px) a escritorio (≥ 768 px) con el menú móvil abierto, ENTONCES EL SISTEMA cerrará automáticamente el menú colapsable y actualizará `aria-expanded="false"`.
- SI el usuario pulsa `Escape` o selecciona un enlace dentro del menú móvil abierto, ENTONCES EL SISTEMA cerrará el menú y, en el caso de `Escape`, devolverá el foco al botón que lo abrió.
- SI el usuario pulsa `Escape` en un modal con una operación de guardado en curso, ENTONCES EL SISTEMA respetará el estado de carga y bloqueará el cierre hasta que finalice.
- SI al cerrar un modal el elemento que lo abrió ya no existe en el DOM, ENTONCES EL SISTEMA no lanzará errores y dejará el foco en el contenedor principal (`<main>` o `document.body`).
- SI se imprime la página con modo oscuro o `prefers-reduced-motion` activo, ENTONCES EL SISTEMA aplicará fondos claros y texto legible en `@media print` sin animaciones.
- SI un control nativo (select, date input, scrollbar) se muestra en modo oscuro en navegadores distintos a Chromium, ENTONCES EL SISTEMA declarará `color-scheme: light dark` en `:root` para mantener el contraste del sistema operativo.

## Fuera de alcance

- Rediseño de marca, logotipo o tipografía corporativa (el menú móvil colapsable sí forma parte del alcance).
- Sustitución completa de los emojis por un set de iconos propio; solo se exige que los decorativos queden ocultos a tecnologías de asistencia (`aria-hidden="true"`).
- Internacionalización a idiomas distintos del español.
- Cambios en backend, contratos de API o base de datos.
- Rendimiento del DOM, agrupación de marcadores y carga inicial del mapa (Spec 012).
- Paginación y contrato de listados (Spec 013).
- Cambios de diseño en vistas que ya tienen modo oscuro (solo se unifican sus tokens).
- Aplicación móvil nativa.

## Criterios de aceptación

_Condiciones verificables que deben cumplirse para dar la funcionalidad por terminada._

- [ ] RF-1 y RF-2 verificados en el documento servido: idioma español, título y descripción descriptivos.
- [ ] RF-3 y RF-4 verificados con la eliminación de estilos y elementos de plantilla no utilizados.
- [ ] RF-5 a RF-8 verificados con una revisión de contraste en modo claro y oscuro de las cinco rutas principales.
- [ ] RF-9 y RF-10 verificados recorriendo con teclado todos los controles interactivos.
- [ ] RF-11 a RF-14 verificados a 320, 390 y 768 píxeles, con menú colapsable y enlace activo anunciado.
- [ ] RF-15 a RF-17 verificados en todos los modales: Escape, foco atrapado, fondo inerte y retorno de foco.
- [ ] RF-18 a RF-20 verificados con lector de pantalla o inspección del árbol de accesibilidad.
- [ ] RF-21 y RF-22 verificados con `prefers-reduced-motion` activo y con el aplazamiento de secciones.
- [ ] NFR-1 a NFR-6 verificados y registrados; sin regresiones visuales en las capturas de referencia.
- [ ] `npm run lint` y `npm test` en verde, incluidas pruebas de accesibilidad de los componentes modificados.

## Decisiones aclaradas

- **Puerta automática de accesibilidad:** Lighthouse Accessibility ≥ 95 (o axe sin incidencias críticas ni graves) en las cinco rutas principales, complementado con revisión manual de teclado y árbol de accesibilidad.
- **Breakpoint responsive:** Único breakpoint compartido en `768 px` para `Navbar` y ajustes de layout móvil.
- **Iconos y emojis:** Se pospone la sustitución por iconos propios; solo se garantiza `aria-hidden="true"` en emojis decorativos.
- **Color `--accent` violeta:** Se sustituye por el token de acento principal azul de la aplicación, incluyendo el marcador temporal de ubicación seleccionada en el mapa.
- **`content-visibility: auto`:** Se aplica exclusivamente a secciones secundarias bajo el pliegue en `HomePage` y `AnalyticsPage` (no en tablas del panel de operador).
