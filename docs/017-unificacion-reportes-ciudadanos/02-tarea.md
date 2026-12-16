# Tarea 02 — DTOs y mappers

**Feature:** 017 — Unificación de reportes ciudadanos en incidencias normalizadas
**Fecha:** 2026-12-13
**Rama:** `feature/017-unificacion-reportes-ciudadanos`
**Requisitos cubiertos:** RF-5, RF-8, RF-9 · RNF Privacidad

## Objetivo

Disponer de contratos separados para la vista completa de operador (`CitizenReportDTO`) y para el seguimiento ciudadano (`MyIncidentDTO`), de forma que la API no exponga datos ni evidencias de terceros.

## Archivos creados

| Archivo | Contenido |
| :--- | :--- |
| `Backend/src/main/java/org/bulbaseros/dto/CitizenReportDTO.java` | Vista completa del reporte: autor, descripción, coordenadas, territorio, fecha, estado de revisión y adjuntos. |
| `Backend/src/main/java/org/bulbaseros/dto/MyIncidentDTO.java` | Vista ciudadana consolidada: estado, prioridad, ubicación, `reportCount` y únicamente `myReport`. |
| `Backend/src/main/java/org/bulbaseros/dto/UnlinkReportRequest.java` | Incidencia destino opcional para la desvinculación. |
| `Backend/src/main/java/org/bulbaseros/mappers/CitizenReportMapper.java` | Mapeo `CitizenReport` → `CitizenReportDTO`, resolución de UUID públicos y evidencias propias. |

## Archivos modificados

| Archivo | Cambio |
| :--- | :--- |
| `Backend/src/main/java/org/bulbaseros/dto/IncidentResponse.java` | Campos `reportCount` y `citizenReportId` con acceso explícito. |
| `Backend/src/main/java/org/bulbaseros/dto/v2/IncidentResponseV2.java` | Campos `reportCount` y `citizenReportId`. |
| `Backend/src/main/java/org/bulbaseros/mappers/IncidentMapper.java` | Expone `reportCount`. |
| `Backend/src/main/java/org/bulbaseros/mappers/IncidentMapperV2.java` | Expone `reportCount`. |

## Decisiones tomadas

- **Privacidad por contrato:** `MyIncidentDTO` no contiene listas de reportes ajenos ni adjuntos consolidados; solo el `myReport` del usuario autenticado.
- **UUID públicos:** los DTO exponen `publicId` como `String`; nunca el identificador numérico interno.
- **Mapper desacoplado:** `CitizenReportMapper` admite construcción sin repositorio para pruebas unitarias y carga evidencias solo si dispone de persistencia.
- **Adjuntos por reporte:** las fotografías se resuelven con `citizenReportId`, no con el total de la incidencia.

## Comandos ejecutados

```bash
cd Backend
~/.m2/wrapper/dists/apache-maven-3.8.4-bin/52ccbt68d252mdldqsfsn03jlf/apache-maven-3.8.4/bin/mvn -q -DskipTests compile
```

## Resultado

Compilación correcta. La cobertura de mappers y DTOs se completa en la Tarea 07.

## Problemas encontrados

- Ninguno.
