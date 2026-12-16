# QA Note — Feature 019: Microservicio de Datos Externos (AEMET y EMT)

## 1. Resumen de la validación y veredicto
**Veredicto:** **APROBADA ✅**

La implementación de la Feature 019 cumple con todos los requisitos funcionales (`RF-1` a `RF-10`), requisitos no funcionales, casos límite y criterios de aceptación de [spec.md](../../features/019-microservicio-datos-externos-aemet-emt/spec.md), así como con la arquitectura definida en [ADR-15](../ADR/ADR-15-microservicio-datos-externos-aemet-emt.md) y el issue #103 (microservicio independiente con MongoDB y tareas programadas).

- **`external-data-service`:** 48 tests ejecutados, 0 fallos, 0 errores, 0 omitidos (con MongoDB levantado).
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
2. **Arrancar el microservicio de datos externos** exportando la clave real de AEMET en la variable de entorno `AEMET_API_KEY` (nunca en el repositorio):
   ```bash
   # PowerShell
   $env:AEMET_API_KEY='<clave>'
   $env:JAVA_TOOL_OPTIONS='-Djavax.net.ssl.trustStoreType=WINDOWS-ROOT'  # certificados de EMT en Windows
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

---

## 5. Notas de validación con servicios reales

- **AEMET (`AEMET_API_KEY`):** sin clave válida la API responde `401` y el servicio conserva la última predicción disponible (queda vacía). Con clave válida se ingieren predicciones horarias reales. AEMET limita peticiones y puede devolver `429` si se consulta en bucle; el reintento programado (cada hora) lo resuelve sin intervención. La clave se inyecta por variable de entorno y **no se versiona**.
- **Formato de AEMET:** la API real devuelve series por hora (`prediccion.dia[].temperatura[]`, `precipitacion[]`, `estadoCielo[]`, `vientoAndRachaMax[]`), no `hora[]`. El parser se adaptó a este formato (commit `1cbfbb2`).
- **EMT – certificados:** en Windows es necesario `JAVA_TOOL_OPTIONS=-Djavax.net.ssl.trustStoreType=WINDOWS-ROOT` para evitar `PKIX path building failed` contra `datosabiertos.malaga.eu`.
- **EMT – llegadas:** el endpoint no oficial (`GetEstimacionesByStopCode`) devuelve `404`, por lo que las paradas se muestran con la lista de llegadas vacía ("Sin llegadas próximas") en lugar de ocultarse.
- **Geocodificación inversa:** `datosabiertos.malaga.eu` puede devolver `409/503`; el Backend cae a Nominatim, de modo que el distrito puede quedar vacío aunque el barrio se resuelva.
