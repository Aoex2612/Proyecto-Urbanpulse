# Tarea 01 — DTOs, proyección y mapper de agrupaciones del mapa (Backend)

**Feature:** 012 — Rendimiento del mapa de incidencias  
**Fecha:** 2026-12-16  
**Rama:** `feature/012-mapa-rendimiento`  
**Requisitos cubiertos:** RF-1, RF-4, RF-5, RF-6, RF-11 · NFR-7

## Objetivo

Definir el contrato de respuesta ligero de agrupaciones del mapa en la API v2 (`MapClusterResponseV2` e `IncidentMapClustersResponseV2`), la proyección interna agregada (`MapClusterCellProjection`) y el mapper dedicado (`IncidentMapClusterMapperV2`) reutilizando `IncidentMapMapperV2` e `IncidentMapCompactCodec` sin consultas adicionales ni exposición de PII.

## Archivos creados / modificados

| Archivo | Contenido |
| :--- | :--- |
| `Backend/src/main/java/org/bulbaseros/dto/v2/MapClusterResponseV2.java` | DTO con `latitude`, `longitude`, `count`, `maxPriority`, `minLat`, `maxLat`, `minLng`, `maxLng`. Anotaciones Lombok (`@Data`, `@Builder`, `@NoArgsConstructor`, `@AllArgsConstructor`) y Javadoc de clase y campos. |
| `Backend/src/main/java/org/bulbaseros/dto/v2/IncidentMapClustersResponseV2.java` | DTO unificado con `mode`, `totalElements`, `clusters`, `incidents` y `truncated`. Anotaciones Lombok y Javadoc completo. |
| `Backend/src/main/java/org/bulbaseros/repository/MapClusterCellProjection.java` | Record de proyección interna (`count`, `avgLat`, `avgLng`, `minLat`, `maxLat`, `minLng`, `maxLng`, `maxPriorityRank`, `singleIncidentId`) alineado con los campos `Double` de `Incidencia`. |
| `Backend/src/main/java/org/bulbaseros/mappers/IncidentMapClusterMapperV2.java` | `@Component` sin repositorios inyectados. Reutiliza `IncidentMapMapperV2` e `IncidentMapCompactCodec` para redondear coordenadas a 4 decimales, resolver prioridad máxima (`CRITICAL > HIGH > MEDIUM > LOW`, fallback `MEDIUM`) y construir la respuesta unificada. |
| `Backend/src/test/java/org/bulbaseros/mappers/IncidentMapClusterMapperV2Test.java` | Pruebas unitarias de mapeo de prioridades (incluyendo fallback), redondeo de coordenadas, respuesta combinada, listas nulas / `truncated` y verificación Jackson de ausencia de PII (`citizenEmail`, `description`) y colecciones pesadas. |
| `features/012-mapa-rendimiento/tasks.md` | Marcadas las subtareas implementadas de la Tarea 01 con trazabilidad RF/NFR (dejando pendiente la validación global de `sdd-validate`). |

## Decisiones tomadas

- **Redondeo de coordenadas de la caja del cluster:** Además del centroide (`latitude`, `longitude`), se redondean `minLat`, `maxLat`, `minLng` y `maxLng` con `IncidentMapCompactCodec.roundCoordinate` (4 decimales) para mantener coherencia con los marcadores individuales y reducir el tamaño del JSON.
- **Prioridad máxima con fallback seguro:** `resolveMaxPriority` traduce los rangos numéricos `4 -> CRITICAL`, `3 -> HIGH`, `2 -> MEDIUM`, `1 -> LOW` y aplica `MEDIUM` como fallback ante cualquier otro valor, cubriendo incidencias sin prioridad informada.
- **Sin consultas adicionales ni PII:** `IncidentMapClusterMapperV2` solo recibe `IncidentMapMapperV2` y no inyecta ningún repositorio, garantizando ausencia de N+1 (`NFR-7`) y de datos personales (`RF-11`).

## Comandos ejecutados

```powershell
cd Backend
mvn.cmd test -Dtest=IncidentMapClusterMapperV2Test
```

## Resultado de los tests

| Test | Ejecutados | Fallos | Errores | Omitidos |
| :--- | ---: | ---: | ---: | ---: |
| `IncidentMapClusterMapperV2Test` | 12 | 0 | 0 | 0 |

## Siguiente paso

Tarea 02: Implementar `IncidenciaRepositoryCustom` e `IncidenciaRepositoryCustomImpl` con consulta agregada `FLOOR` por cuadrícula en `IncidenciaRepository` y sus pruebas en H2/PostgreSQL.
