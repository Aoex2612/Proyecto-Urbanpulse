# ADR-020: Separación entre Reporte Ciudadano e Incidencia Normalizada

**Estado:** Propuesto  
**Fecha:** 2026-12-13  
**Contexto:** Feature `020-unificacion-reportes-ciudadanos` (Issue #102)

## Contexto
El modelo actual asocia cada aviso ciudadano directamente como una fila de incidencia, marcando los duplicados como `REJECTED`. Esto impide conservar evidencias adicionales (fotografías, descripciones) y bloquea el seguimiento y las notificaciones para los ciudadanos cuyos reportes fueron marcados como duplicados.

## Decisión
Separar conceptualmente y en persistencia (PostgreSQL / JPA) dos entidades:
1. **Incidencia Normalizada (`Incident`)**: representa el suceso urbano único consolidado (identificado por `public_id` UUID), su estado operativo, categoría, ubicación consolidada, contador de reportes (`reportCount`) y estado de revisión de unificación.
2. **Reporte Ciudadano (`CitizenReport`)**: representa cada aviso individual enviado por un ciudadano (`N:1` con `Incident`), conservando su autor, texto descriptivo, coordenadas, fecha, fotografías asociadas y estado de confirmación de unificación.

## Alternativas consideradas
- **Mantener una única tabla de incidencias con autorreferencia (`parent_incident_id`)**: descartada porque mezcla atributos de triaje/resolución con atributos individuales de cada aviso ciudadano y complica las consultas de *"Mis incidencias"* y privacidad por reportante.
- **Mantener el rechazo de duplicados (`REJECTED`)**: descartada por pérdida de evidencias y falta de trazabilidad ciudadana.

## Consecuencias
- **Positivas:** Trazabilidad completa `1:N`, preservación de todas las fotografías y descripciones, seguimiento y notificaciones para todos los reportantes sin exponer datos de terceros.
- **Negativas / Costes:** Requiere migración del esquema SQL y adaptación de servicios, mappers, DTOs y vistas de detalle de operador y *"Mis incidencias"*.
