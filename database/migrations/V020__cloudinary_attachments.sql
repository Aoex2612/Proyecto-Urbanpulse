-- Migración V020: Almacenamiento externo de imágenes de incidencias con Cloudinary
-- Añade la columna opcional cloudinary_public_id para almacenar el identificador remoto
-- sin colisionar con public_id (UUID público de UrbanPulse, ADR-12).

ALTER TABLE "attachments"
    ADD COLUMN IF NOT EXISTS "cloudinary_public_id" varchar(255);
