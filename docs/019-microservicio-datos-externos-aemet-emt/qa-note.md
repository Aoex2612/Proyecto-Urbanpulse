# QA Note — Feature 019: Microservicio de Datos Externos (AEMET y EMT)

## 1. Resumen de la validación y veredicto
**Veredicto:** **APROBADA ✅**

La implementación de la Feature 019 cumple con todos los requisitos funcionales (`RF-1` a `RF-10`), requisitos no funcionales, casos límite y criterios de aceptación de [spec.md](../../features/019-microservicio-datos-externos-aemet-emt/spec.md), así como con la arquitectura definida en [ADR-15](../ADR/ADR-15-microservicio-datos-externos-aemet-emt.md) y el issue #103 (microservicio independiente con MongoDB y tareas programadas).

- **`external-data-service`:** 47 tests ejecutados, 0 fallos, 0 errores, 5 omitidos (integración MongoDB/Testcontainers).
- **`Backend`:** 794 tests ejecutados, 0 fallos, 0 errores, 0 omitidos (con PostgreSQL levantado).
- **`frontend`:** `eslint .` sin errores y 343 tests en verde (39 archivos).

---

## 2. Tabla de Trazabilidad de Requisitos Funcionales (EARS) y Cobertura de Tests

| Requisito | Descripción resumida | Tests que lo cubren | Estado |
| --- | --- | --- | --- |
| **RF-1** | Ingesta periódica de AEMET | `AemetClientTest` (5), `AemetIngestionServiceTest` | ✅ Verde |
| **RF-2** | Ingesta periódica de EMT (< 5 min) | `EmtClientTest` (6), `EmtIngestionServiceTest` (4) | ✅ Verde |
| **RF-3** | Conservación de copia válida ante fallos | `AemetIngestionServiceTest`, `EmtIngestionServiceTest` | ✅ Verde |
| **RF-4** | Consulta de contexto por coordenadas + territorio bajo demanda | `ContextControllerTest`, `ExternalContextQueryServiceTest`, `IncidentControllerV2Test` | ✅ Verde |
| **RF-5** | Radio por defecto de 1 km en paradas EMT | `ContextServiceTest`, `ContextControllerTest` | ✅ Verde |
| **RF-6** | Radio ajustable por parámetro | `ContextServiceTest`, `ContextControllerTest` | ✅ Verde |
| **RF-7** | Paginación en lecturas masivas | `ContextControllerTest` | ✅ Verde |
| **RF-8** | Frescura de EMT (vacío si >= 5 min) | `EmtFreshnessPolicyTest`, `ContextServiceTest` | ✅ Verde |
| **RF-9** | AEMET sin caducidad (sirve última predicción) | `EmtFreshnessPolicyTest`, `ContextServiceTest` | ✅ Verde |
| **RF-10** | Degradación controlada en Core (timeout + Circuit Breaker) | `ExternalDataClientTest` (4), `ExternalContextQueryServiceTest`, `ExternalContextCard.test.jsx` | ✅ Verde |

---

## 3. Métricas de Cobertura Técnica de Código

### `external-data-service` (JaCoCo — 14 clases)
| Métrica | Cubierto / Total | Porcentaje |
| --- | --- | --- |
| Líneas | 456 / 530 | **86.04%** |
| Ramas | 162 / 230 | **70.43%** |
| Instrucciones | 2002 / 2262 | **88.51%** |

### `Backend` (JaCoCo — 97 clases)
| Métrica | Cubierto / Total | Porcentaje |
| --- | --- | --- |
| Líneas | 3327 / 3972 | **83.76%** |
| Ramas | 1353 / 2067 | **65.46%** |
| Instrucciones | 15356 / 18711 | **82.07%** |

### `frontend` (Vitest Coverage — All files)
| Métrica | Porcentaje |
| --- | --- |
| Sentencias | **83.39%** |
| Ramas | **74.07%** |
| Funciones | **78.23%** |
| Líneas | **84.36%** |

---

## 4. Instrucciones de prueba manual

1. **Levantar bases de datos:**
   ```bash
   docker compose up -d postgres external-mongo
   ```
2. **Arrancar el microservicio de datos externos** (con `AEMET_API_KEY` configurada en `.env` o variable de entorno):
   ```bash
   cd external-data-service
   mvn spring-boot:run
   ```
3. **Arrancar el Backend principal y el Frontend:**
   ```bash
   cd Backend && mvn spring-boot:run
   cd frontend && npm run dev
   ```
4. **Verificar en la aplicación:**
   - Abrir una incidencia en Málaga en el mapa y comprobar que en el modal de detalle aparece la tarjeta de contexto externo con meteorología de AEMET, barrio/distrito y paradas de autobús de EMT cercanas (radio de 1 km).
   - Detener `external-data-service` y recargar el detalle de una incidencia: comprobar que la incidencia sigue abriéndose con normalidad mostrando el contexto vacío (degradación controlada).
