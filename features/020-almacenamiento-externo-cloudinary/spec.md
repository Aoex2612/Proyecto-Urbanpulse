# Spec 020 — Almacenamiento externo de imágenes de incidencias con Cloudinary
**Estado:** propuesta

## Contexto y objetivo
Actualmente las imágenes adjuntas a las incidencias se almacenan en el sistema de archivos local del servidor, lo que impide escalar horizontalmente, dificulta los despliegues en contenedores sin volúmenes compartidos y no cumple el requisito de externalizar los archivos multimedia (`DD-013`, `RF-2`, `O2`, `RQ-1`). Esta funcionalidad externaliza el almacenamiento de imágenes en **Cloudinary**, manteniendo la validación centralizada y la autenticación en el backend, protegiendo el alta de incidencias ante fallos del servicio externo, incorporando el borrado controlado de adjuntos y ofreciendo un proceso de migración para las imágenes históricas locales.

## Usuarios / actores
- **Ciudadano (`CITIZEN`):** adjunta imágenes al crear una incidencia o al aportar un reporte propio, visualiza sus evidencias, puede reintentar la carga si falla el servicio externo y puede eliminar sus propios adjuntos.
- **Operador (`OPERATOR`):** visualiza las evidencias de las incidencias y puede eliminar adjuntos de cualquier incidencia o reporte.
- **Administrador (`ADMIN`):** visualiza y puede eliminar adjuntos, y ejecuta el proceso de migración de adjuntos históricos locales.
- **Técnico / Auditor (`TECHNICIAN`, `AUDITOR`):** visualizan las imágenes adjuntas de las incidencias según sus permisos de lectura.

## Historias de usuario
- **H1:** Como **ciudadano**, quiero que las imágenes que adjunto a una incidencia se almacenen en un servicio externo seguro para que estén disponibles de forma fiable independientemente del servidor que atienda la petición.
- **H2:** Como **ciudadano**, quiero que si el servicio externo de imágenes no está disponible mi incidencia se registre igualmente con un aviso claro y opción de reintentar la subida para no perder mi reporte.
- **H3:** Como **autor de un adjunto, operador o administrador**, quiero eliminar una imagen adjunta para retirar evidencias erróneas o innecesarias tanto del registro como del almacenamiento externo.
- **H4:** Como **administrador**, quiero migrar los adjuntos históricos locales al almacenamiento externo para eliminar la dependencia del disco local también en datos antiguos.
- **H5:** Como **usuario autorizado**, quiero visualizar las imágenes adjuntas servidas desde el almacenamiento externo con enlaces seguros.

## Requisitos funcionales (criterios de aceptación en EARS)

### Subida y validación de imágenes (H1, H5)
- **RF-1:** CUANDO un usuario autenticado sube una imagen válida (formato JPEG o PNG, tamaño igual o inferior a 5 MB) asociada a una incidencia o reporte permitido, EL SISTEMA la almacenará en el servicio externo de imágenes y persistirá únicamente su URL segura (`HTTPS`) y sus metadatos (nombre original, tipo MIME, tamaño en bytes e identificador público del recurso en el servicio externo).
- **RF-2:** SI el archivo adjunto está vacío, supera los 5 MB o no tiene formato JPEG/PNG, ENTONCES EL SISTEMA rechazará la solicitud con un error de validación sin enviar el archivo al servicio externo.
- **RF-3:** EL SISTEMA mantendrá la autenticación y la verificación de propiedad (autor del reporte/incidencia, `OPERATOR` o `ADMIN`) en el backend antes de subir cualquier archivo al servicio externo.
- **RF-4:** CUANDO se consulten los adjuntos de una incidencia o reporte, EL SISTEMA devolverá la URL segura del almacenamiento externo para que los clientes muestren la imagen sin depender del almacenamiento local para nuevos adjuntos.

### Resiliencia y fallo controlado (H2)
- **RF-5:** EL SISTEMA aplicará un límite de tiempo dedicado y un mecanismo independiente de aislamiento de fallos para las comunicaciones con el servicio externo de imágenes.
- **RF-6:** SI el servicio externo de imágenes no responde, agota el tiempo de espera o se encuentra en estado de fallo aislado durante la subida tras crear una incidencia, ENTONCES EL SISTEMA mantendrá registrada la incidencia creada y devolverá un aviso controlado de indisponibilidad temporal para que el usuario pueda reintentar la carga de la imagen.
- **RF-7:** CUANDO falle la subida de la imagen al crear una incidencia, EL SISTEMA mantendrá abierto el formulario con un aviso visible y ofrecerá al usuario las opciones de reintentar la subida o cerrar conservando la incidencia creada.
- **RF-8:** SI faltan o son inválidas las credenciales del servicio externo en el entorno, ENTONCES EL SISTEMA arrancará con normalidad y responderá con un error controlado de servicio no disponible al intentar subir o eliminar imágenes.

### Eliminación de adjuntos (H3)
- **RF-9:** CUANDO el autor del reporte/incidencia, un `OPERATOR` o un `ADMIN` solicita eliminar un adjunto existente, EL SISTEMA eliminará la imagen del almacenamiento externo y borrará su registro persistido.
- **RF-10:** SI un usuario sin permisos (ni autor, ni `OPERATOR`, ni `ADMIN`) solicita eliminar un adjunto, ENTONCES EL SISTEMA rechazará la operación con un error de autorización sin modificar el almacenamiento externo ni los registros.
- **RF-11:** SI el adjunto solicitado para eliminar no existe, ENTONCES EL SISTEMA responderá con un error de recurso no encontrado.
- **RF-12:** SI el servicio externo falla al intentar eliminar una imagen, ENTONCES EL SISTEMA informará del error controlado sin dejar constancia falsa de que el borrado remoto se completó.

### Migración de adjuntos históricos (H4)
- **RF-13:** EL SISTEMA dispondrá de un proceso de migración bajo demanda que procese los adjuntos históricos referenciados localmente, los suba al servicio externo y actualice sus registros con la URL segura y el identificador público remoto.
- **RF-14:** CUANDO un adjunto ya haya sido migrado previamente al servicio externo, EL SISTEMA lo omitirá para que el proceso sea idempotente.
- **RF-15:** SI durante la migración algún archivo local no existe o falla su subida externa, ENTONCES EL SISTEMA registrará el fallo y continuará procesando el resto de adjuntos, generando un resumen final de migrados, omitidos y fallidos.

## Requisitos no funcionales
- **Seguridad:** Las credenciales del servicio externo de imágenes se suministrarán exclusivamente mediante variables de entorno y nunca se almacenarán en el código fuente ni en el control de versiones.
- **Compatibilidad:** Las URLs externas persistidas utilizarán siempre `HTTPS`.
- **Observabilidad:** Los fallos de subida, borrado o migración, así como las aperturas del aislamiento de fallos, quedarán registrados con contexto suficiente sin exponer secretos.
- **Aislamiento:** La indisponibilidad del servicio externo de imágenes no bloqueará el alta ni la consulta de incidencias.

## Casos límite
- Archivo adjunto nulo, de tamaño 0 bytes o exactamente 5 MB (5 MB permitido; 5 MB + 1 byte rechazado).
- Nombre original de archivo con secuencias de ruta inválidas (`..`) o sin extensión.
- Solicitudes concurrentes de subida o borrado sobre el mismo adjunto.
- Reintento de subida tras un fallo temporal una vez recuperado el servicio externo (sin duplicar la incidencia).
- Ejecución repetida del proceso de migración sobre registros ya migrados.
- Adjunto histórico cuya ruta local ya no existe en disco al ejecutar la migración.
- Arranque del backend en entornos de prueba o CI sin credenciales externas configuradas.

## Fuera de alcance
- Subida directa desde el navegador al servicio externo (saltándose el backend).
- Optimización avanzada de imágenes, miniaturas dinámicas o recorte personalizado bajo demanda.
- Soporte para nuevos formatos distintos a JPEG/PNG (por ejemplo, vídeo, PDF o WebP).
- Almacenamiento de copias locales de respaldo cuando el servicio externo falle.
- Eliminación automática masiva de archivos locales antiguos tras la migración (la limpieza manual del disco queda fuera de esta iteración).

## Criterios de aceptación
- [ ] Las nuevas imágenes válidas (JPEG/PNG ≤ 5 MB) se suben al servicio externo y se persiste su URL `HTTPS` junto con su identificador público remoto y metadatos.
- [ ] Los archivos vacíos, mayores de 5 MB o con formato no permitido se rechazan sin invocar al servicio externo.
- [ ] Ante indisponibilidad, timeout o fallo aislado del servicio externo, la incidencia se crea igualmente y el usuario ve un aviso controlado con opciones de reintentar la subida o cerrar.
- [ ] El sistema arranca con normalidad sin credenciales externas y responde con error controlado de servicio no disponible al subir o borrar.
- [ ] El autor, `OPERATOR` y `ADMIN` pueden eliminar adjuntos (en almacenamiento externo y persistencia); otros usuarios reciben error de autorización.
- [ ] El proceso de migración de adjuntos históricos es idempotente y reporta migrados, omitidos y fallidos.
- [ ] Las credenciales no aparecen en el código fuente y las imágenes se visualizan correctamente en el detalle de incidencias y reportes desde la URL segura.
- [ ] Todos los RF cuentan con pruebas automatizadas en verde y verificación manual del flujo principal.

## Dudas abiertas
- Ninguna por el momento.
