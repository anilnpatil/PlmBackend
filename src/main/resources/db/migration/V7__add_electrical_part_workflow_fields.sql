ALTER TABLE electrical_parts
    ADD COLUMN IF NOT EXISTS make VARCHAR(100),
    ADD COLUMN IF NOT EXISTS mode_of_purchase VARCHAR(20),
    ADD COLUMN IF NOT EXISTS part_status VARCHAR(30),
    ADD COLUMN IF NOT EXISTS file_path VARCHAR(2048),
    ADD COLUMN IF NOT EXISTS start_date DATE,
    ADD COLUMN IF NOT EXISTS completed_date DATE;

UPDATE electrical_parts
SET mode_of_purchase = 'PURCHASE'
WHERE mode_of_purchase IS NULL;

UPDATE electrical_parts
SET part_status = 'NOT_STARTED'
WHERE part_status IS NULL;

ALTER TABLE electrical_parts
    ALTER COLUMN mode_of_purchase SET DEFAULT 'PURCHASE',
    ALTER COLUMN mode_of_purchase SET NOT NULL,
    ALTER COLUMN part_status SET DEFAULT 'NOT_STARTED',
    ALTER COLUMN part_status SET NOT NULL;
