-- ============================================================
-- V8: Add composite index on book_copies (book_id, status)
-- Supports grouped status-count queries via index-only scans
-- and accelerates per-book status lookups.
-- ============================================================

CREATE INDEX IF NOT EXISTS idx_book_copies_book_id_status
    ON book_copies (book_id, status);
