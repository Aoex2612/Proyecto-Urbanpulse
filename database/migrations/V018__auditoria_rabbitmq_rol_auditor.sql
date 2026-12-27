-- =============================================================================
-- Migracion V018 - Feature 018: Auditoria con RabbitMQ y rol AUDITOR
-- =============================================================================
-- Script idempotente para bases de datos YA EXISTENTES (el esquema base y el seed
-- se crean con database/init/diagramUrbanPulse.sql). Cubre:
--   1. Alta del rol AUDITOR en la restriccion CHECK de users.role.
--   2. Alta de la tabla audit_outbox y del indice idx_audit_outbox_status_created.
--
-- Uso:
--   docker exec -i db_postgres psql -U admin -d urban_pulse_db < database/migrations/V018__auditoria_rabbitmq_rol_auditor.sql
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. Permitir el rol AUDITOR en bases existentes
-- ---------------------------------------------------------------------------

DO $$
DECLARE
    existing_constraint text;
BEGIN
    FOR existing_constraint IN
        SELECT conname
        FROM pg_constraint
        WHERE conrelid = '"users"'::regclass
          AND contype = 'c'
          AND pg_get_constraintdef(oid) ILIKE '%role%'
    LOOP
        EXECUTE format('ALTER TABLE "users" DROP CONSTRAINT IF EXISTS %I', existing_constraint);
    END LOOP;
END $$;

ALTER TABLE "users"
    ADD CONSTRAINT "users_role_check"
    CHECK ("role" IN ('CITIZEN','OPERATOR','TECHNICIAN','ADMIN','ANALYST','AUDITOR'));

-- ---------------------------------------------------------------------------
-- 2. Tabla outbox de auditoria (Transactional Outbox) e indice de publicacion
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS "audit_outbox" (
    "id"                 BIGSERIAL PRIMARY KEY,
    "event_id"           UUID UNIQUE NOT NULL,
    "incident_public_id" UUID NOT NULL,
    "event_type"         varchar(64) NOT NULL,
    "payload_json"       text NOT NULL,
    "status"             varchar(20) NOT NULL DEFAULT 'PENDING',
    "created_at"         timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "sent_at"            timestamptz
);

CREATE INDEX IF NOT EXISTS idx_audit_outbox_status_created
    ON "audit_outbox" ("status", "created_at");
