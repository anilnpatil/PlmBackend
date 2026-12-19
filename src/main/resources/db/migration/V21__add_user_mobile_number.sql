ALTER TABLE auth_users
    ADD COLUMN IF NOT EXISTS mobile_number VARCHAR(25);
