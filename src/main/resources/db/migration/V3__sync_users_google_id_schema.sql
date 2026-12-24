-- ============================================================
-- V3: Align users table with User entity (google_id, nullable password)
-- Preserves V1 checksum while ensuring Hibernate validate passes.
-- ============================================================

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS google_id VARCHAR(255);

ALTER TABLE users
    ALTER COLUMN password DROP NOT NULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'uk_users_google_id'
    ) THEN
        ALTER TABLE users
            ADD CONSTRAINT uk_users_google_id UNIQUE (google_id);
    END IF;
END $$;
