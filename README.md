# UrbanPulse

[![CI Pipeline](https://github.com/Aoex2612/Proyecto-Urbanpulse/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Aoex2612/Proyecto-Urbanpulse/actions/workflows/ci.yml)
![Versión](https://img.shields.io/badge/version-0.1.0-blue.svg)
![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.4.3-6DB33F?logo=springboot&logoColor=white)
![Maven](https://img.shields.io/badge/Maven-3.9+-C71A36?logo=apachemaven&logoColor=white)
![JaCoCo](https://img.shields.io/badge/Coverage-JaCoCo-blueviolet)
![React](https://img.shields.io/badge/React-19-61DAFB?logo=react&logoColor=black)
![Vite](https://img.shields.io/badge/Vite-6-646CFF?logo=vite&logoColor=white)
![Vitest](https://img.shields.io/badge/Tested_with-Vitest-FCC72B?logo=vitest&logoColor=black)
![ESLint](https://img.shields.io/badge/Linter-ESLint-4B32C3?logo=eslint&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-ready-2496ED?logo=docker&logoColor=white)
![Docker Compose](https://img.shields.io/badge/Docker_Compose-v2+-2496ED?logo=docker&logoColor=white)

Plataforma integral para la gestión, monitorización y resolución de incidencias urbanas en tiempo real. UrbanPulse centraliza el reporte ciudadano geolocalizado, la coordinación interdepartamental, la supervisión operativa y el seguimiento del ciclo de vida de cada aviso en la ciudad.

Proyecto desarrollado para la asignatura Desarrollo Software en Plataformas en la Nube (DSPN), Escuela Técnica Superior de Ingeniería Informática (ETSII).

---

## Tabla de contenidos

1. [Visión general](#visión-general)
2. [Arquitectura y tecnologías](#arquitectura-y-tecnologías)
3. [Estructura del repositorio](#estructura-del-repositorio)
4. [Requisitos previos](#requisitos-previos)
5. [Instalación y ejecución](#instalación-y-ejecución)
   - [Arranque rápido con Docker Compose](#arranque-rápido-con-docker-compose)
   - [Paso 1: Base de datos (Docker)](#paso-1-base-de-datos-docker)
   - [Paso 2: Backend (Spring Boot)](#paso-2-backend-spring-boot)
   - [Paso 2.1: Microservicio de Datos Externos (AEMET y EMT)](#paso-21-microservicio-de-datos-externos-aemet-y-emt)
   - [Paso 3: Frontend (React + Vite)](#paso-3-frontend-react--vite)
6. [Cuentas de prueba preconfiguradas](#cuentas-de-prueba-preconfiguradas)
7. [Estándares y documentación técnica](#estándares-y-documentación-técnica)
8. [Equipo](#equipo)

---

## Visión general

UrbanPulse aborda la problemática del mantenimiento de infraestructuras y servicios municipales mediante una plataforma centralizada que ofrece:

- Reporte de incidencias geolocalizadas mediante coordenadas decimales (latitud y longitud).
- Adjuntos multimedia (fotografías y evidencias) asociados a cada reporte.
- Panel de triaje y operaciones urbanas con control de acceso basado en roles (RBAC).
- Asignación a departamentos municipales y seguimiento de operarios y técnicos.
- Trazabilidad y auditoría inmutable de los cambios de estado.
- Enriquecimiento contextual futuro (sensores ambientales, condiciones climáticas y tráfico).

---

## Arquitectura y tecnologías

El proyecto sigue una arquitectura desacoplada basada en microservicios/monolito modular:

- **Backend:**
  - Lenguaje: Java 21
  - Framework: Spring Boot 3.4.3 (Spring Security 6, Spring Data JPA)
  - Desacoplamiento y mapeo: Mappers desacoplados (`org.bulbaseros.mappers`) para transformar entidades a DTOs en la capa de servicios (`service`), evitando exponer el modelo de dominio directamente
  - Productividad y boilerplate: Uso de anotaciones Lombok (`@Data`, `@AllArgsConstructor`, `@NoArgsConstructor`, etc.)
  - Autenticación: Tokens JWT (HMAC-SHA256, JJWT 0.12.6) y cifrado de contraseñas con BCrypt
  - Gestor de dependencias: Apache Maven
  - Directorio principal: `Backend/` (paquete base `org.bulbaseros`)

- **Frontend:**
  - Biblioteca de interfaz: React 19
  - Entorno y empaquetador: Vite 6
  - Enrutamiento: React Router 7 con guardias de rol (`RoleGuard`, `ProtectedRoute`)
  - Cliente HTTP: Axios con interceptor automático para cabeceras Bearer
  - Linter: ESLint
  - Directorio principal: `frontend/`

- **Persistencia:**
  - Motor relacional: PostgreSQL 16 (Alpine) orquestado mediante Docker Compose
  - Base de datos de testing: H2 Database en memoria (modo PostgreSQL)
  - Mapeo de enumeraciones: `VARCHAR` con restricciones `CHECK` para total compatibilidad con JPA (ADR-01)
  - Directorio de scripts: `database/`

---

## Estructura del repositorio

```text
.
├── Backend/                 # Servidor de API REST y lógica de negocio (Java 21 / Spring Boot)
│   ├── Dockerfile           # Imagen multi-stage (Maven / Temurin 21 JRE Alpine, usuario no root)
│   ├── pom.xml              # Fichero de configuración y dependencias Maven
│   └── src/                 # Código fuente (config, controller, dto, entity, mappers, security, service) y tests
├── external-data-service/   # Microservicio de datos externos AEMET y EMT (Java 21 / Spring Boot)
│   ├── Dockerfile           # Imagen multi-stage equivalente
│   └── src/                 # Código fuente y tests del microservicio
├── frontend/                # Aplicación cliente web SPA (React 19 / Vite)
│   ├── Dockerfile           # Imagen multi-stage (Node / Nginx con configuración runtime)
│   ├── nginx.conf           # Fallback SPA y cabeceras de /config.js
│   ├── package.json         # Dependencias y scripts de Node.js
│   ├── vite.config.js       # Configuración de Vite
│   └── src/                 # Vistas (pages), componentes, estilos y servicios Axios
├── database/                # Configuración y scripts de persistencia
│   ├── init/
│   │   └── diagramUrbanPulse.sql  # Esquema DDL, claves foráneas, índices, triggers y seed
│   └── README.md            # Parámetros y comandos de gestión de base de datos
├── constitution/            # Directrices de gobernanza y arquitectura
│   ├── mission.md           # Misión, principios y alcance del sistema
│   ├── roadmap.md           # Hoja de ruta y estado de las funcionalidades
│   └── tech-stack.md        # Especificación técnica detallada y convenciones
├── docs/                    # Documentación técnica de diseño
│   ├── ADR/                 # Architectural Decision Records (ADR-01 a ADR-27)
│   ├── SWDD/                # Software Design Documents (DD-001 a DD-012), enlazados a los ADR
│   └── api.md               # Especificación de contratos de API REST
├── features/                # Especificaciones del flujo SDD = Spec-Driven Development (spec.md, plan.md, tasks.md)
├── docker-compose.yml       # Orquestación de contenedores (infraestructura, Backend, external-data-service y frontend)
└── README.md                # Este documento
```

---

## Requisitos previos

Para ejecutar y desarrollar en este proyecto se requiere:

- **Java Development Kit (JDK):** Versión 21 recomendada (mínimo 17).
- **Apache Maven:** 3.8 o superior.
- **Node.js:** Versión 20 LTS o superior (incluye `npm`).
- **Docker Desktop:** Con Docker Compose v2+ en ejecución.

---

## Instalación y ejecución

### Arranque rápido con Docker Compose

Con Docker Desktop (Docker Compose v2+) es posible levantar el stack completo (PostgreSQL, `external-mongo`, RabbitMQ, Backend, `external-data-service` y frontend servido con Nginx) sin instalar Java ni Node:

1. Crear el fichero `.env` desde la plantilla:
   ```bash
   cp .env.example .env
   ```
   Ajusta las variables necesarias; el catálogo completo está documentado en [`docs/development.md`](docs/development.md#9-variables-de-entorno-y-seguridad).
2. Construir y levantar los servicios:
   ```bash
   docker compose up -d --build
   ```
3. Comprobar que todos los contenedores están saludables y que los servicios responden:
   ```bash
   docker compose ps
   curl -f http://localhost:8080/actuator/health
   curl -f http://localhost:8081/actuator/health
   ```
   El frontend queda disponible en `http://localhost:5173`; su configuración runtime (`/config.js`) se genera al arrancar a partir de `VITE_API_URL` y `VITE_AUDIT_API_URL`.
4. Para detener el stack:
   ```bash
   docker compose down
   ```

Los pasos siguientes describen el flujo de desarrollo local con los runtimes instalados, que sigue funcionando igual: levanta solo la infraestructura necesaria (`docker compose up -d postgres rabbitmq` y `external-mongo` para el microservicio) y ejecuta cada componente en local.

### Paso 1: Base de datos (Docker)

Desde la **raíz del proyecto**, levanta PostgreSQL (que ejecutará automáticamente el script de inicialización con las tablas y datos semilla) y RabbitMQ:

```bash
docker compose up -d postgres rabbitmq
```

Para verificar que la base de datos está lista y saludable:

```bash
docker compose ps
docker exec -it db_postgres psql -U admin -d urban_pulse_db -c "SELECT email, role FROM users;"
```

### Paso 2: Backend (Spring Boot)

1. Acceder al directorio del backend:
   ```bash
   cd Backend
   ```

2. Ejecutar los tests unitarios y de integración:
   ```bash
   mvn clean test
   ```

3. Iniciar el servidor Spring Boot conectado a PostgreSQL:
   ```bash
   mvn spring-boot:run
   ```
   El backend arrancará escuchando en `http://localhost:8080`.

### Paso 2.1: Microservicio de Datos Externos (AEMET y EMT)

1. Asegurar que el contenedor de MongoDB del microservicio está levantado:
   ```bash
   docker compose up -d external-mongo
   ```

2. Configurar las variables de entorno necesarias (o dejar los valores por defecto de `application.yml`): `AEMET_API_KEY`, `EXTERNAL_INTERNAL_API_KEY`, `EMT_CATALOG_URL`, `EMT_ARRIVALS_URL`.

3. Ejecutar los tests y arrancar el microservicio:
   ```bash
   cd external-data-service
   mvn clean test
   mvn spring-boot:run
   ```
   El microservicio escuchará en `http://localhost:8081`. El Backend lo consume mediante `EXTERNAL_DATA_SERVICE_URL` (por defecto `http://localhost:8081`).

### Paso 3: Frontend (React + Vite)

1. Acceder al directorio del frontend:
   ```bash
   cd frontend
   ```

2. Instalar dependencias:
   ```bash
   npm install
   ```

3. Iniciar el servidor local de desarrollo:
   ```bash
   npm run dev
   ```
   La aplicación web estará disponible en `http://localhost:5173`. Las URLs de API se resuelven en runtime mediante `VITE_API_URL` y `VITE_AUDIT_API_URL` (o los valores locales `http://localhost:8080` y `http://localhost:8082` si no se definen).

4. Ejecutar la suite de pruebas del frontend:
   ```bash
   npm test
   ```
   Para generar el reporte de cobertura en consola y HTML:
   ```bash
   npm run test:coverage
   ```

5. Validar el código con el linter:
   ```bash
   npm run lint
   ```

---

## Cuentas de prueba preconfiguradas

La base de datos incluye usuarios semilla precargados con contraseñas seguras hasheadas mediante BCrypt para evaluar los flujos de autenticación y control de acceso (RBAC):

| Rol | Correo electrónico | Contraseña (sensible a mayúsculas) | Permisos y vistas |
| :--- | :--- | :--- | :--- |
| **ADMIN** | `admin@urbanpulse.es` | `Admin1234` | Acceso a administración y triaje operativo completo |
| **OPERATOR** | `operator@urbanpulse.es` | `Operator1234` | Acceso al Panel de Operador (`/operator-panel`) y cambio de estados |
| **CITIZEN** | `citizen@urbanpulse.es` | `Citizen1234` | Portal ciudadano (`/`), consulta y reporte de incidencias |

*(Nuevos ciudadanos pueden registrarse libremente a través de la vista `/register` recibiendo automáticamente el rol `CITIZEN`).*

---

## Estándares y documentación técnica

- **Misión y Gobernanza:** Consulta los principios rectores en [`constitution/mission.md`](constitution/mission.md).
- **Especificación Técnica:** Revisa las directrices de arquitectura y límites en [`constitution/tech-stack.md`](constitution/tech-stack.md).
- **Decisiones de Arquitectura:** Registradas en [`docs/ADR/`](docs/ADR/) (ver [`ADR-01: Persistencia de Enums con JPA`](docs/ADR/ADR-01-persistencia-enums-jpa.md)). La serie está numerada de forma única y cronológica de [`ADR-01`](docs/ADR/ADR-01-persistencia-enums-jpa.md) a [`ADR-27`](docs/ADR/ADR-27-12-factor-contenedores-y-configuracion-por-entorno.md), con índice completo en [`docs/ADR/README.md`](docs/ADR/README.md).
- **Software Design Documents (DD):** Propuestas y revisiones de diseño en [`docs/SWDD`](docs/SWDD/), una por ADR y por funcionalidad, construidas con la plantilla [`.github/SOFTWARE_DESIGN_DOCUMENT_TEMPLATE.md`](.github/SOFTWARE_DESIGN_DOCUMENT_TEMPLATE.md). Cada DD enlaza sus ADR y cada ADR enlaza al DD correspondiente.
- **Gestión de Funcionalidades (SDD = Spec-Driven Development):** Cada funcionalidad cuenta con su especificación (`spec.md`), plan (`plan.md`) y tareas (`tasks.md`) dentro de [`features/`](features/). No debe confundirse con los Software Design Documents anteriores.

---

## Equipo

Proyecto desarrollado por el equipo **Bulbaseros**.
