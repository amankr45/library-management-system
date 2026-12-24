-- ============================================================
-- V3: Add overdue tracking and fine columns to book_issues
-- Safe defaults ensure existing rows remain valid.
-- ============================================================

ALTER TABLE book_issues
    ADD COLUMN IF NOT EXISTS overdue_days INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS fine_amount NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    ADD COLUMN IF NOT EXISTS fine_paid BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX IF NOT EXISTS idx_book_issues_overdue_lookup
    ON book_issues (due_date)
    WHERE return_date IS NULL;
