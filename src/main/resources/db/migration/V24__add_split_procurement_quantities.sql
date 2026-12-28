DO $$
BEGIN
    IF to_regclass('design_register_parts') IS NOT NULL THEN
        ALTER TABLE design_register_parts
            ADD COLUMN IF NOT EXISTS procurement_quantity NUMERIC(12, 3);
    END IF;

    IF to_regclass('project_stock_items') IS NOT NULL THEN
        ALTER TABLE project_stock_items
            ADD COLUMN IF NOT EXISTS required_quantity NUMERIC(12, 3);
    END IF;

    IF to_regclass('electrical_parts') IS NOT NULL THEN
        ALTER TABLE electrical_parts
            ADD COLUMN IF NOT EXISTS procurement_quantity NUMERIC(12, 3);
    END IF;

    IF to_regclass('electrical_stock_items') IS NOT NULL THEN
        ALTER TABLE electrical_stock_items
            ADD COLUMN IF NOT EXISTS required_quantity NUMERIC(12, 3);
    END IF;
END $$;
