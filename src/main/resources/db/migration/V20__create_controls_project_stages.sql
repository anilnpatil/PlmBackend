CREATE TABLE IF NOT EXISTS controls_project_stages (
    id BIGSERIAL PRIMARY KEY,
    project_id BIGINT NOT NULL,
    stage VARCHAR(40) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'NOT_STARTED',
    start_date DATE,
    complete_date DATE,
    CONSTRAINT fk_controls_project FOREIGN KEY (project_id)
        REFERENCES projects(id) ON DELETE CASCADE,
    CONSTRAINT uk_controls_project_stage UNIQUE (project_id, stage),
    CONSTRAINT ck_controls_stage_status CHECK (status IN ('NOT_STARTED', 'IN_PROGRESS', 'COMPLETED')),
    CONSTRAINT ck_controls_stage_dates CHECK (
        (status = 'NOT_STARTED' AND start_date IS NULL AND complete_date IS NULL)
        OR (status = 'IN_PROGRESS' AND start_date IS NOT NULL AND complete_date IS NULL)
        OR (status = 'COMPLETED' AND start_date IS NOT NULL AND complete_date IS NOT NULL
            AND complete_date >= start_date)
    )
);
