DO $$
BEGIN
    IF to_regclass('project_stock_items') IS NOT NULL THEN
        ALTER TABLE project_stock_items
            ADD COLUMN IF NOT EXISTS available_quantity NUMERIC(12, 3),
            ADD COLUMN IF NOT EXISTS unavailability_reason VARCHAR(1000),
            ADD COLUMN IF NOT EXISTS confirmed_by VARCHAR(254),
            ADD COLUMN IF NOT EXISTS confirmed_at TIMESTAMPTZ,
            ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

        UPDATE project_stock_items
        SET availability_status = 'PENDING_CONFIRMATION',
            available_quantity = NULL,
            unavailability_reason = NULL,
            confirmed_by = NULL,
            confirmed_at = NULL;

        CREATE INDEX IF NOT EXISTS idx_project_stock_confirmation
            ON project_stock_items (availability_status, design_part_id);
    END IF;

    IF to_regclass('electrical_stock_items') IS NOT NULL THEN
        ALTER TABLE electrical_stock_items
            ADD COLUMN IF NOT EXISTS available_quantity NUMERIC(12, 3),
            ADD COLUMN IF NOT EXISTS unavailability_reason VARCHAR(1000),
            ADD COLUMN IF NOT EXISTS confirmed_by VARCHAR(254),
            ADD COLUMN IF NOT EXISTS confirmed_at TIMESTAMPTZ,
            ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

        UPDATE electrical_stock_items
        SET availability_status = 'PENDING_CONFIRMATION',
            available_quantity = NULL,
            unavailability_reason = NULL,
            confirmed_by = NULL,
            confirmed_at = NULL;

        CREATE INDEX IF NOT EXISTS idx_electrical_stock_confirmation
            ON electrical_stock_items (availability_status, electrical_part_id);
    END IF;
END $$;
