# Tarea 01 — DTO y mapper ligeros de mapa

**Feature:** 013 — Lectura paginada y respuesta ligera de incidencias
**Fecha:** 2026-11-28
**Rama:** `refactor/feature13_listados_paginado`
**Requisitos cubiertos:** RF-1, RF-2, RF-3, RF-5 · NFR-1, NFR-3

## Objetivo

Disponer de un contrato de respuesta ligero para el mapa y de un mapper dedicado que lo construya sin resolver relaciones ni datos personales, de modo que la ruta del mapa no pueda provocar consultas N+1 ni exponer el correo del ciudadano.

## Archivos creados

| Archivo | Contenido |
| :--- | :--- |
| `Backend/src/main/java/org/bulbaseros/dto/v2/IncidentMapResponseV2.java` | DTO con `id`, `latitude`, `longitude`, `status`, `priority`, `category`, `createdAt` y `title`. Lombok `@Data`, `@Builder`, `@NoArgsConstructor`, `@AllArgsConstructor` y Javadoc de clase y campos. |
| `Backend/src/main/java/org/bulbaseros/mappers/IncidentMapMapperV2.java` | `@Component` sin dependencias inyectadas. Métodos `toDto(Incidencia)` y `toDtoList(List<Incidencia>)`. |
| `Backend/src/test/java/org/bulbaseros/dto/v2/IncidentMapResponseV2Test.java` | Prueba de contrato de serialización con Jackson (`findAndRegisterModules()`). |
| `Backend/src/test/java/org/bulbaseros/mappers/IncidentMapMapperV2Test.java` | Pruebas unitarias de mapeo, coordenadas, listas y truncado del título. |

## Decisiones tomadas

- **Campos del DTO:** se limita a los ocho campos aprobados en `spec.md` (RF-1). No existen propiedades para `description`, `citizenEmail`, `citizenName`, `citizenId`, `urbanAssets`, `urbanContext`, `activeAssignments`, `address`, `district`, `neighborhood`, `accuracyMeters`, `priorityReason` ni `updatedAt`, por lo que Jackson no puede serializarlas (RF-2, NFR-3).
- **Rangos de coordenadas:** una incidencia se omite del mapa si `latitude` o `longitude` son nulas o si la latitud queda fuera de `[-90, 90]` o la longitud fuera de `[-180, 180]` (RF-3). Los límites exactos se aceptan como válidos. `NaN` también queda descartado porque cualquier comparación de rango con `NaN` es falsa.
- **Truncado del título:** si la longitud supera 80 caracteres se toman los primeros 79 y se añade el carácter `…` (U+2026), de forma que la longitud total es exactamente 80. Un título de 80 caracteres se mantiene intacto y un título nulo sigue siendo nulo (decisión de clarificación de la spec).
- **Sin repositorios:** el mapper no inyecta `TareasRepository` ni ningún otro repositorio; solo copia campos de la entidad. Así la ruta del mapa no puede arrastrar el N+1 de `IncidentMapperV2` (RF-5).
- **`toDtoList`:** devuelve lista vacía si la entrada es nula, mapea en orden y filtra los `null` producidos por coordenadas inválidas, preservando el orden relativo de las incidencias válidas.
- **`id`:** se serializa el `publicId` (UUID) como `String`; si la entidad no lo tuviera, el campo queda nulo en lugar de lanzar excepción.

## Comandos ejecutados

```powershell
cd Backend
mvn -q "-Dtest=IncidentMapMapperV2Test,IncidentMapResponseV2Test" test
```

> Nota: en PowerShell el separador `,` de `-Dtest` debe ir entre comillas para que no se interprete como separador de argumentos.

## Resultado de los tests

| Test | Ejecutados | Fallos | Errores | Omitidos |
| :--- | ---: | ---: | ---: | ---: |
| `IncidentMapMapperV2Test` | 13 | 0 | 0 | 0 |
| `IncidentMapResponseV2Test` | 3 | 0 | 0 | 0 |
| **Total** | **16** | **0** | **0** | **0** |

Cobertura de los casos exigidos:

- Mapeo completo de campos del DTO.
- `id` nulo cuando no hay `publicId`.
- Omisión de latitud nula, longitud nula y ambas nulas.
- Omisión de latitud 91/-91 y longitud 181/-181; aceptación de los límites ±90/±180.
- `toDtoList(null)` y lista vacía devuelven lista vacía.
- `toDtoList` filtra inválidas (incluida una entidad nula) y respeta el orden.
- Título de 80 caracteres intacto, 81 y 200 caracteres truncados a 80 con `…`, título nulo intacto.
- Contrato de serialización: el JSON contiene los ocho campos permitidos y ninguno de los excluidos.

## Problemas encontrados

- **Parseo de argumentos en PowerShell:** `-Dtest=A,B` falla con «Falta un argumento»; se resolvió entrecomillando el valor (`"-Dtest=A,B"`). No requiere cambios en el proyecto.
- **Cobertura de ramas del truncado:** el caso de título exactamente de 80 caracteres se prueba explícitamente para fijar el límite y evitar regresiones de off-by-one.

## Siguiente paso

Tarea 02: exponer `GET /api/v2/incidents/map` en `IncidentControllerV2` y `getActiveIncidentsMapV2()` en `IncidentService`, reutilizando este mapper.
