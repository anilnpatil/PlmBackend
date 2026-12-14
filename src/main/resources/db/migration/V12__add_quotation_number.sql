ALTER TABLE purchase_component_workflows
    ADD COLUMN IF NOT EXISTS quotation_number VARCHAR(100);

ALTER TABLE manufacturing_component_workflows
    ADD COLUMN IF NOT EXISTS quotation_number VARCHAR(100);

ALTER TABLE electrical_procurement_workflows
    ADD COLUMN IF NOT EXISTS quotation_number VARCHAR(100);
