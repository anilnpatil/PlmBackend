DO $$
BEGIN
    IF to_regclass('project_stock_items') IS NOT NULL THEN
        UPDATE design_register_parts part
        SET mode_of_purchase = 'PURCHASE',
            part_status = 'READY_TO_PURCHASE',
            procurement_quantity = NULL,
            completed_date = CURRENT_DATE
        FROM project_stock_items stock
        WHERE stock.design_part_id = part.id
          AND stock.availability_status = 'PARTIALLY_AVAILABLE';

        UPDATE project_stock_items
        SET availability_status = 'UNAVAILABLE',
            available_quantity = NULL
        WHERE availability_status = 'PARTIALLY_AVAILABLE';

        ALTER TABLE project_stock_items
            DROP CONSTRAINT IF EXISTS project_stock_items_availability_status_check;
        ALTER TABLE project_stock_items
            ADD CONSTRAINT project_stock_items_availability_status_check
                CHECK (availability_status IN ('PENDING_CONFIRMATION', 'AVAILABLE', 'UNAVAILABLE'));
        ALTER TABLE project_stock_items
            DROP COLUMN IF EXISTS available_quantity;
    END IF;

    IF to_regclass('electrical_stock_items') IS NOT NULL THEN
        UPDATE electrical_parts part
        SET mode_of_purchase = 'PURCHASE',
            part_status = 'READY_TO_PURCHASE',
            procurement_quantity = NULL,
            completed_date = CURRENT_DATE
        FROM electrical_stock_items stock
        WHERE stock.electrical_part_id = part.id
          AND stock.availability_status = 'PARTIALLY_AVAILABLE';

        UPDATE electrical_stock_items
        SET availability_status = 'UNAVAILABLE',
            available_quantity = NULL
        WHERE availability_status = 'PARTIALLY_AVAILABLE';

        ALTER TABLE electrical_stock_items
            DROP CONSTRAINT IF EXISTS electrical_stock_items_availability_status_check;
        ALTER TABLE electrical_stock_items
            ADD CONSTRAINT electrical_stock_items_availability_status_check
                CHECK (availability_status IN ('PENDING_CONFIRMATION', 'AVAILABLE', 'UNAVAILABLE'));
        ALTER TABLE electrical_stock_items
            DROP COLUMN IF EXISTS available_quantity;
    END IF;

    IF to_regclass('design_register_parts') IS NOT NULL THEN
        ALTER TABLE design_register_parts
            DROP COLUMN IF EXISTS procurement_quantity;
    END IF;

    IF to_regclass('electrical_parts') IS NOT NULL THEN
        ALTER TABLE electrical_parts
            DROP COLUMN IF EXISTS procurement_quantity;
    END IF;
END $$;
