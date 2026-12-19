ALTER TABLE design_register_parts
    ADD COLUMN IF NOT EXISTS version BIGINT;

UPDATE design_register_parts
SET version = 0
WHERE version IS NULL;

ALTER TABLE design_register_parts
    ALTER COLUMN version SET DEFAULT 0,
    ALTER COLUMN version SET NOT NULL;

ALTER TABLE electrical_parts
    ADD COLUMN IF NOT EXISTS version BIGINT;

UPDATE electrical_parts
SET version = 0
WHERE version IS NULL;

ALTER TABLE electrical_parts
    ALTER COLUMN version SET DEFAULT 0,
    ALTER COLUMN version SET NOT NULL;
