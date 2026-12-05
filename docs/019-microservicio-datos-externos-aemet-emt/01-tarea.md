# 019 — Tarea 1: Esqueleto del microservicio, configuración e infraestructura local

_Registro de lo implementado para la Tarea 1 (subtareas 1.1 a 1.4). La subtarea 1.5 (validación) queda reservada para `sdd-validate`._

## Estado

- **Rama:** `feature019/MicroservicioDatosExternos_AEMET-EMT`
- **Subtareas:** 1.1 a 1.4 completadas; 1.5 pendiente.
- **Tests:** `cd external-data-service && mvn -B test` → **BUILD SUCCESS** (1 test, 0 fallos, 0 errores).

## Cambios realizados

### 1.1 Proyecto Maven

- `external-data-service/pom.xml` con `spring-boot-starter-parent` 3.4.3, Java 21 y las dependencias:
  `spring-boot-starter-web`, `spring-boot-starter-data-mongodb`, `spring-boot-starter-validation`,
  `spring-boot-starter-actuator`, `micrometer-registry-prometheus`, Lombok y `spring-boot-starter-test`.
- Plugin `spring-boot-maven-plugin` excluyendo Lombok del artefacto final.

### 1.2 Aplicación y test de contexto

- `org.bulbaseros.externaldata.ExternalDataServiceApplication` con `@SpringBootApplication` y `@EnableScheduling`.
- `ExternalDataServiceApplicationTests#contextLoads`: test de carga de contexto que excluye
  `MongoAutoConfiguration` y `MongoDataAutoConfiguration`, de modo que no requiere un MongoDB real.
  No se añadieron Testcontainers en esta tarea.

### 1.3 Configuración

- `application.yml`: `server.port` (8081 por defecto), URI de MongoDB, `auto-index-creation`, exposición de
  `health`, `info` y `prometheus`, y bloque `external-data` con `internal-api-key`, intervalos de AEMET/EMT,
  `max-age-ms`, `max-concurrency` y URLs de EMT. Todos los valores son sobrescribibles por variable de entorno.
- `application-dev.yml`: perfil local apuntando al MongoDB de `external-mongo` y logging DEBUG del paquete.

### 1.4 Infraestructura local

- `docker-compose.yml`: servicio `external-mongo` (`mongo:7`, puerto `${EXTERNAL_MONGO_PORT:-27017}`, volumen
  `external_mongo_data`) dentro de `urbanpulse_network`.
- `.env.example`: añadidas `EXTERNAL_MONGO_PORT`, `EXTERNAL_DATA_MONGO_URI`, `EXTERNAL_DATA_SERVICE_URL`,
  `EXTERNAL_INTERNAL_API_KEY`, `AEMET_API_KEY`, `AEMET_REFRESH_MS`, `EMT_CATALOG_URL`, `EMT_ARRIVALS_URL` y
  `EMT_REFRESH_MS`.

## Resultado de los tests

```
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```

## Siguiente paso

Tarea 2: documentos MongoDB (`EmtStop`, `EmtArrival`, `AemetWeather`), índices geoespaciales y repositorios.
