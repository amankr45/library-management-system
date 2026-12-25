-- ============================================================
-- V8: Add amount_paid column to fines for partial payments,
-- backfill settled PAID fines, and index fines by member/status
-- ============================================================

ALTER TABLE fines
    ADD COLUMN IF NOT EXISTS amount_paid NUMERIC(10, 2) NOT NULL DEFAULT 0.00;

UPDATE fines
SET amount_paid = amount
WHERE status = 'PAID'
  AND amount_paid = 0.00;

CREATE INDEX IF NOT EXISTS idx_fines_member_status
    ON fines (member_id, status);
