-- =============================================================================
-- Migracion V017 — Unificacion de reportes ciudadanos en incidencias normalizadas
-- =============================================================================
-- Script idempotente para bases de datos YA EXISTENTES (el esquema base y el seed
-- se crean con database/init/diagramUrbanPulse.sql). Cubre:
--   1. Alta de la tabla citizen_reports y del campo incidents.report_count.
--   2. Backfill de un reporte ciudadano por cada incidencia historica y su contador.
--   3. Reasociacion de los adjuntos historicos a su reporte (attachments.citizen_report_id).
--
-- Uso:
--   docker exec -i db_postgres psql -U admin -d urban_pulse_db < database/migrations/V017__unificacion_reportes_ciudadanos.sql
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. Esquema (IF NOT EXISTS: seguro si Hibernate ya creo las estructuras)
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS "citizen_reports" (
    "id"              BIGSERIAL PRIMARY KEY,
    "public_id"       UUID UNIQUE NOT NULL DEFAULT gen_random_uuid(),
    "incident_id"     bigint NOT NULL,
    "reporter_id"     bigint NOT NULL,
    "description"     text,
    "latitude"        double precision NOT NULL,
    "longitude"       double precision NOT NULL,
    "accuracy_meters" double precision,
    "address"         varchar(255),
    "district"        varchar(100),
    "neighborhood"    varchar(100),
    "review_status"   varchar(20) NOT NULL DEFAULT 'PENDING'
                      CHECK ("review_status" IN ('PENDING','CONFIRMED')),
    "created_at"      timestamptz DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE "incidents"
    ADD COLUMN IF NOT EXISTS "report_count" integer NOT NULL DEFAULT 0;

ALTER TABLE "attachments"
    ADD COLUMN IF NOT EXISTS "citizen_report_id" bigint;

-- Claves foraneas (solo si aun no existen)
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'citizen_reports_incident_id_fkey') THEN
        ALTER TABLE "citizen_reports"
            ADD CONSTRAINT "citizen_reports_incident_id_fkey" FOREIGN KEY ("incident_id")
            REFERENCES "incidents" ("id") ON DELETE CASCADE;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'citizen_reports_reporter_id_fkey') THEN
        ALTER TABLE "citizen_reports"
            ADD CONSTRAINT "citizen_reports_reporter_id_fkey" FOREIGN KEY ("reporter_id")
            REFERENCES "users" ("id") ON DELETE RESTRICT;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'attachments_citizen_report_id_fkey') THEN
        ALTER TABLE "attachments"
            ADD CONSTRAINT "attachments_citizen_report_id_fkey" FOREIGN KEY ("citizen_report_id")
            REFERENCES "citizen_reports" ("id") ON DELETE SET NULL;
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_citizen_reports_incident ON "citizen_reports" ("incident_id");
CREATE INDEX IF NOT EXISTS idx_citizen_reports_reporter ON "citizen_reports" ("reporter_id");
CREATE INDEX IF NOT EXISTS idx_attachments_report       ON "attachments" ("citizen_report_id");

-- ---------------------------------------------------------------------------
-- 2. Backfill: un reporte ciudadano inicial por incidencia historica
-- ---------------------------------------------------------------------------

INSERT INTO "citizen_reports"
    ("incident_id", "reporter_id", "description", "latitude", "longitude",
     "accuracy_meters", "address", "district", "neighborhood", "review_status", "created_at")
SELECT
    i.id, i.citizen_id, i.description, i.latitude, i.longitude,
    i.accuracy_meters, i.address, i.district, i.neighborhood, 'CONFIRMED', i.created_at
FROM "incidents" i
WHERE NOT EXISTS (SELECT 1 FROM "citizen_reports" r WHERE r.incident_id = i.id);

UPDATE "incidents" i
SET "report_count" = (SELECT COUNT(*) FROM "citizen_reports" r WHERE r.incident_id = i.id);

-- ---------------------------------------------------------------------------
-- 3. Reasociacion de adjuntos historicos al primer reporte de su incidencia
-- ---------------------------------------------------------------------------

UPDATE "attachments" a
SET "citizen_report_id" = (
    SELECT r.id FROM "citizen_reports" r WHERE r.incident_id = a."incident_id" ORDER BY r.id LIMIT 1
)
WHERE a."citizen_report_id" IS NULL;

-- ---------------------------------------------------------------------------
-- 4. Sincronizacion de la secuencia de los reportes
-- ---------------------------------------------------------------------------

SELECT setval('citizen_reports_id_seq', (SELECT COALESCE(MAX(id), 1) FROM "citizen_reports"));
