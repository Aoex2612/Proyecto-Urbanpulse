# ADR-15: Microservicio de Datos Externos con Ingesta Programada y Aislamiento de Proveedores

- **Estado:** Aceptado
- **Fecha:** 2026-12-05
- **Autores:** UrbanPulse Architecture & Development Team

## Contexto

El enriquecimiento contextual se ejecuta hoy dentro del Backend principal consultando APIs externas bajo demanda (`ExternalContextService` contra Open-Meteo, `MalagaOpenDataService` contra el portal municipal). Añadir AEMET y EMT mantiene esa dependencia directa y expone al núcleo a latencias, límites de petición y caídas de terceros. Además, los tiempos de llegada de EMT solo son útiles si son recientes (5 minutos), lo que exige refresco continuo y una política de descarte por antigüedad.

## Opciones consideradas

* Mantener la ingesta dentro del Backend principal, con tablas propias para AEMET/EMT.
* Crear un microservicio Spring Boot independiente con almacenamiento MongoDB propio, ingesta programada y una API REST de solo lectura.
* Crear el mismo microservicio con PostgreSQL/PostGIS propio.
* Introducir un broker de mensajería (Kafka/RabbitMQ) entre el proveedor, el servicio de datos y el núcleo.

## Decisión tomada

Optamos por un **microservicio Spring Boot independiente (`external-data-service/`) con base de datos MongoDB 7 propia**, ingesta programada mediante `@Scheduled` y una API REST interna consumida por el Backend principal con timeout corto y Circuit Breaker.

### Razón / Por qué se tomó la decisión

* Aísla fallos, latencias y límites de AEMET/EMT del flujo de incidencias, sin compartir pool de conexiones ni transacciones con el núcleo.
* MongoDB ofrece índices geoespaciales `2dsphere` nativos para filtrar paradas por proximidad, sin depender de la extensión PostGIS en el contenedor PostgreSQL.
* El esquema flexible de documentos absorbe los cambios de formato de los proveedores externos sin migraciones del modelo de incidencias.
* Permite refrescar EMT cada pocos minutos y AEMET con su propio intervalo sin acoplar ambos ciclos.
* La API REST encaja con el stack existente (Spring Boot, `RestTemplate`, `CircuitBreaker`) y evita introducir infraestructura de mensajería no presente en la constitución.
* El aislamiento de almacenamiento permite reconstruir o vaciar los datos externos sin afectar al modelo de incidencias.

## Consecuencias

* Bueno: el núcleo solo conoce un contrato propio y estable; las caídas de AEMET/EMT se traducen en bloques vacíos, nunca en errores de la incidencia.
* Bueno: la frescura se evalúa en lectura, por lo que un fallo de ingesta no sirve datos de EMT mayores de 5 minutos.
* Malo: aparece un segundo despliegue, una segunda base de datos (MongoDB) y un contrato que mantener.
* Malo: se introduce una tecnología de persistencia distinta a la del núcleo (PostgreSQL), con su propio backup y monitorización.
* Neutral / Compromiso: la ingesta programada asume una única instancia del servicio; si se escala horizontalmente habrá que añadir bloqueo distribuido (p. ej. ShedLock).
