ALTER TABLE purchase_order_documents
    ADD COLUMN workflow_type VARCHAR(20) NOT NULL DEFAULT 'PURCHASE';

ALTER TABLE purchase_order_documents
    ADD CONSTRAINT ck_purchase_order_workflow_type
    CHECK (workflow_type IN ('PURCHASE', 'MANUFACTURING'));

CREATE INDEX idx_purchase_order_project_discipline_workflow
    ON purchase_order_documents (project_id, discipline, workflow_type, created_at DESC);
