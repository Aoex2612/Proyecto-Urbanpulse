# Spec 021 — Externalización 12-Factor y contenedorización de Backend, external-data-service y frontend
**Estado:** implementada

## Contexto y objetivo
El proyecto aún no ofrece un despliegue reproducible de sus tres componentes desplegables: el Backend mantiene valores sensibles y dependientes del entorno (conexión a base de datos, puerto, CORS, integraciones externas) fijados en el código, `external-data-service` conserva configuración de entorno parcialmente fijada y el frontend depende de URLs incrustadas en la compilación sin una imagen de contenedor propia. Esta funcionalidad aplica los principios de la aplicación 12-Factor para externalizar toda la configuración sensible o dependiente del entorno y contenedorizar Backend, external-data-service y frontend, de modo que el mismo artefacto pueda ejecutarse en desarrollo local y en cualquier entorno posterior (incluido AWS) cambiando únicamente variables de entorno.

## Usuarios / actores
- **Desarrollador:** quiere levantar el stack completo en local con Docker Compose y seguir trabajando con los comandos y tests actuales sin configuración adicional.
- **Operador de despliegue:** quiere construir y ejecutar los tres servicios con variables de entorno, sin reconstruir imágenes por entorno y con arranque ordenado y saludable.
- **Responsable de seguridad:** quiere garantizar que no queden secretos ni configuración de entorno hardcodeada en el código y que un despliegue de producción mal configurado no arranque con credenciales de desarrollo.

## Historias de usuario
- **H1:** Como **desarrollador**, quiero levantar Backend, external-data-service y frontend con un único `docker compose up` por defecto para reproducir el sistema completo en local sin instalar sus runtimes.
- **H2:** Como **operador de despliegue**, quiero configurar cada servicio únicamente mediante variables de entorno (incluida la imagen del frontend) para reutilizar las mismas imágenes en cualquier entorno sin recompilar.
- **H3:** Como **responsable de seguridad**, quiero que no existan secretos ni configuración de entorno hardcodeada y que el Backend rechace arrancar en producción con secretos ausentes o de desarrollo.
- **H4:** Como **operador de despliegue**, quiero que los contenedores incluyan comprobaciones de salud y que el arranque respete las dependencias para evitar inicios prematuros.
- **H5:** Como **desarrollador**, quiero documentación actualizada con el catálogo de variables de entorno y los comandos de construcción y ejecución con contenedores.

## Requisitos funcionales (criterios de aceptación en EARS)

### Externalización de configuración sensible (H2, H3)
- **RF-1:** EL BACKEND obtendrá exclusivamente de variables de entorno, con valores por defecto de desarrollo, el puerto HTTP, la conexión a la base de datos, el secreto y la expiración de JWT y los orígenes CORS permitidos.
- **RF-2:** EL BACKEND obtendrá exclusivamente de variables de entorno, con valores por defecto de desarrollo, el directorio de archivos locales, las URLs, claves y tiempos de espera de los servicios externos (datos abiertos, geocodificación, contexto externo y microservicio de datos externos), la configuración del broker y las credenciales de almacenamiento externo de imágenes.
- **RF-3:** EL SERVICIO DE DATOS EXTERNOS obtendrá exclusivamente de variables de entorno, con valores por defecto de desarrollo, su puerto, la conexión a MongoDB, la clave interna de API, el código de municipio y las URLs, claves, tiempos de espera, intervalos de refresco y parámetros de contexto de AEMET y EMT.
- **RF-4:** EL FRONTEND obtendrá las URLs del Backend y del servicio de auditoría en el momento de arrancar el contenedor, sin necesidad de reconstruir la imagen.
- **RF-5:** CUANDO se define una variable de entorno para un servicio, EL SISTEMA utilizará el valor suministrado en lugar del valor por defecto de desarrollo.
- **RF-6:** EL SISTEMA permitirá ejecutar el desarrollo local y las suites de pruebas existentes sin definir variables de entorno adicionales.
- **RF-7:** SI el Backend arranca con el perfil de producción activo y el secreto JWT no está definido o coincide con el valor por defecto de desarrollo, ENTONCES EL BACKEND rechazará el arranque y registrará un error que identifique la variable sin mostrar su valor.
- **RF-8:** SI el Backend arranca con el perfil de producción activo y la contraseña de la base de datos no está definida o coincide con el valor por defecto de desarrollo, ENTONCES EL BACKEND rechazará el arranque y registrará un error que identifique la variable sin mostrar su valor.
- **RF-9:** DONDE el perfil activo del Backend no sea el de producción, EL BACKEND arrancará con los valores de desarrollo aunque los secretos no se hayan definido.
- **RF-10:** SI al arrancar el contenedor del frontend no se han definido las URLs de API, ENTONCES EL FRONTEND utilizará las URLs locales por defecto.
- **RF-11:** EL SERVICIO DE DATOS EXTERNOS arrancará aunque no se hayan definido credenciales opcionales de proveedores externos, manteniendo su comportamiento degradado actual.

### Contenedorización y orquestación (H1, H2, H4)
- **RF-12:** Cada uno de los tres componentes dispondrá de una imagen de contenedor construible de forma independiente a partir de su código fuente.
- **RF-13:** CUANDO se ejecuta el arranque por defecto de Docker Compose, EL SISTEMA construirá y arrancará Backend, external-data-service y frontend junto con sus dependencias de infraestructura, sin requerir perfiles adicionales.
- **RF-14:** EL BACKEND estará accesible en un puerto configurable con valor por defecto `8080`.
- **RF-15:** EL SERVICIO DE DATOS EXTERNOS estará accesible en un puerto configurable con valor por defecto `8081`.
- **RF-16:** EL FRONTEND estará accesible en un puerto configurable con valor por defecto `5173`.
- **RF-17:** Los contenedores de Backend, external-data-service y frontend dispondrán de comprobación de salud.
- **RF-18:** CUANDO arranca el Backend en Docker Compose, EL SISTEMA esperará a que PostgreSQL y RabbitMQ estén saludables.
- **RF-19:** CUANDO arranca external-data-service en Docker Compose, EL SISTEMA esperará a que el MongoDB externo esté saludable.
- **RF-20:** CUANDO arranca el frontend en Docker Compose, EL SISTEMA esperará a que el Backend esté saludable.
- **RF-21:** EL FRONTEND contenedorizado servirá la aplicación para cualquier ruta de la aplicación, incluidas recargas directas de rutas internas, sin devolver un error de recurso no encontrado.
- **RF-22:** Las imágenes de contenedor no incluirán archivos `.env` ni secretos reales.

### Alineación de configuración de entorno (H2, H5)
- **RF-23:** `.env.example` incluirá todas las variables de entorno consumidas por los tres servicios y por Docker Compose, con valores por defecto de desarrollo o vacías cuando sean credenciales opcionales, sin secretos reales.
- **RF-24:** `docker-compose.yml` estará alineado con las variables definidas en `.env.example` y las inyectará en los servicios correspondientes.
- **RF-25:** CUANDO se copia `.env.example` a `.env` sin modificar sus valores, EL SISTEMA arrancará el stack completo en local y los tres servicios quedarán saludables.

### Documentación (H5)
- **RF-26:** `docs/development.md` documentará la creación del `.env`, el catálogo de variables de entorno y el arranque del stack con Docker Compose, sin romper el flujo de desarrollo local existente.
- **RF-27:** `docs/deployment.md` documentará la construcción individual de las tres imágenes, su ejecución, el catálogo de variables (nombre, propósito, valor por defecto y obligatoriedad en producción) y los requisitos del perfil de producción.
- **RF-28:** La documentación reflejará los nombres reales de variables y los puertos por defecto del sistema, eliminando referencias obsoletas o incoherentes.

## Requisitos no funcionales
- **Seguridad:** Ningún secreto real ni configuración sensible de entorno quedará en el código del Backend, en las imágenes o en el repositorio; los errores de configuración nunca imprimirán el valor de un secreto.
- **Reusabilidad:** La misma imagen de frontend servirá para cualquier entorno cambiando únicamente variables de entorno al arrancar; las imágenes de Backend y external-data-service tampoco se reconstruyen por entorno.
- **Compatibilidad:** Los comandos actuales de desarrollo (`mvn spring-boot:run`, `npm run dev`, `mvn test`, `npm test`, `npm run lint`) y los tests existentes seguirán funcionando sin configuración adicional.
- **Reproducibilidad:** La construcción de las imágenes será autocontenida y no requerirá tener instalados los runtimes de cada componente en la máquina anfitriona.
- **Observabilidad:** Los tres servicios expondrán su estado de salud a través de sus mecanismos de comprobación para Docker Compose.

## Casos límite
- Arranque en desarrollo o en tests sin ninguna variable de entorno definida: se usan los valores por defecto.
- Arranque del Backend con perfil de producción sin `JWT_SECRET` o con el valor por defecto de desarrollo: falla con error claro.
- Arranque del Backend con perfil de producción sin contraseña de base de datos o con la de desarrollo: falla con error claro.
- Arranque del frontend sin URLs de API definidas: usa las URLs locales por defecto.
- Arranque de external-data-service sin clave de AEMET o sin clave interna: arranca en modo degradado.
- Recarga directa de una ruta interna del frontend servido en contenedor.
- Cambio de puertos expuestos mediante variables de entorno sin modificar archivos ni reconstruir imágenes.
- Variables de entorno con valores especiales (por ejemplo contraseñas con caracteres no alfanuméricos) que deben llegar íntegras a los servicios.
- Dependencias de infraestructura aún no saludables en el momento de arrancar los servicios.

## Fuera de alcance
- Modificar `audit-service` o el stack de observabilidad (Prometheus, Grafana, node-exporter).
- Despliegue real en AWS, provisión de infraestructura o publicación de imágenes en registros (corresponde a la issue #128).
- Cambios en la lógica de negocio, contratos de API, modelo de datos o interfaz de usuario.
- Incorporación de gestores de secretos externos (por ejemplo AWS Secrets Manager); la configuración se inyecta mediante variables de entorno.
- Orquestadores distintos de Docker Compose (Kubernetes, ECS/Fargate).
- Terminación TLS/HTTPS, dominios personalizados o proxy inverso entre servicios.

## Criterios de aceptación

_Condiciones verificables que deben cumplirse para dar la feature por terminada. Redacta cada una de forma que se pueda comprobar con un sí/no. Marca `[x]` al cumplirse._

- [x] No queda ningún secreto ni configuración de entorno hardcodeada en el código y la configuración del Backend; todo se obtiene de variables de entorno con defaults de desarrollo.
- [x] `external-data-service` obtiene toda su configuración de entorno de variables de entorno y el frontend obtiene sus URLs de API al arrancar el contenedor sin reconstruir la imagen.
- [x] En desarrollo y tests, sin variables de entorno adicionales, los servicios arrancan con los defaults y todas las suites existentes pasan.
- [x] Con el perfil de producción activo, el Backend rechaza arrancar si el secreto JWT o la contraseña de base de datos faltan o son los valores de desarrollo, registrando un error sin exponer el valor.
- [x] Existen imágenes construibles para Backend, external-data-service y frontend, y `docker compose up -d --build` levanta los tres servicios junto con su infraestructura en el arranque por defecto.
- [x] Los tres contenedores tienen healthcheck y el arranque respeta las dependencias saludables.
- [x] La recarga directa de rutas internas del frontend contenedorizado devuelve la aplicación.
- [x] `.env.example` y `docker-compose.yml` están alineados y `cp .env.example .env && docker compose up -d --build` deja los tres servicios saludables.
- [x] `docs/development.md` y `docs/deployment.md` documentan variables, construcción, ejecución y requisitos de producción con los nombres reales.
- [x] Todos los RF cuentan con verificación automatizada o manual documentada en verde.

## Dudas abiertas
- Ninguna por el momento.
