DO $$
BEGIN
    IF to_regclass('project_stock_items') IS NOT NULL THEN
        ALTER TABLE project_stock_items
            DROP CONSTRAINT IF EXISTS project_stock_items_availability_status_check;
        ALTER TABLE project_stock_items
            ADD CONSTRAINT project_stock_items_availability_status_check
                CHECK (availability_status IN (
                    'PENDING_CONFIRMATION', 'AVAILABLE', 'PARTIALLY_AVAILABLE', 'UNAVAILABLE'));
    END IF;

    IF to_regclass('electrical_stock_items') IS NOT NULL THEN
        ALTER TABLE electrical_stock_items
            DROP CONSTRAINT IF EXISTS electrical_stock_items_availability_status_check;
        ALTER TABLE electrical_stock_items
            ADD CONSTRAINT electrical_stock_items_availability_status_check
                CHECK (availability_status IN (
                    'PENDING_CONFIRMATION', 'AVAILABLE', 'PARTIALLY_AVAILABLE', 'UNAVAILABLE'));
    END IF;
END $$;
