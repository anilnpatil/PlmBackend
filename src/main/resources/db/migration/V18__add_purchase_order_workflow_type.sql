ALTER TABLE purchase_order_documents
    ADD COLUMN IF NOT EXISTS workflow_type VARCHAR(20) NOT NULL DEFAULT 'PURCHASE';

ALTER TABLE purchase_order_documents
    DROP CONSTRAINT IF EXISTS ck_purchase_order_workflow_type;

ALTER TABLE purchase_order_documents
    ADD CONSTRAINT ck_purchase_order_workflow_type
    CHECK (workflow_type IN ('PURCHASE', 'MANUFACTURING'));

CREATE INDEX IF NOT EXISTS idx_purchase_order_project_discipline_workflow
    ON purchase_order_documents (project_id, discipline, workflow_type, created_at DESC);
