-- ============================================================
-- V8: Add composite B-tree indexes on book_copies and fines
-- Supports catalog copy lookups, checkout FOR UPDATE locking,
-- and filtered/sorted fine listing without full table scans.
-- ============================================================

CREATE INDEX IF NOT EXISTS idx_book_copies_book_id_id
    ON book_copies (book_id, id);

CREATE INDEX IF NOT EXISTS idx_book_copies_book_id_status_id
    ON book_copies (book_id, status, id);

CREATE INDEX IF NOT EXISTS idx_fines_member_status_assessed_date
    ON fines (member_id, status, assessed_date DESC, id DESC);

CREATE INDEX IF NOT EXISTS idx_fines_status_assessed_date
    ON fines (status, assessed_date DESC, id DESC);

CREATE INDEX IF NOT EXISTS idx_fines_assessed_date
    ON fines (assessed_date DESC, id DESC);
