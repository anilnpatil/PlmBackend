ALTER TABLE design_file_roots
    ADD COLUMN IF NOT EXISTS folder_type VARCHAR(32) NOT NULL DEFAULT 'MECHANICAL';

ALTER TABLE design_file_roots
    DROP CONSTRAINT IF EXISTS uk_design_file_root_project_path;

ALTER TABLE design_file_roots
    ADD CONSTRAINT uk_design_file_root_project_path
        UNIQUE (project_id, folder_type, folder_path);
