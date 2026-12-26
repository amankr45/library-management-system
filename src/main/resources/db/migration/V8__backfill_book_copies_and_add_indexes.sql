-- ============================================================
-- V8: Add foreign-key indexes on book_copies and book_issues,
-- and perform one-time idempotent set-based backfill for
-- legacy books without copies and unlinked book_issues.
-- ============================================================

CREATE INDEX IF NOT EXISTS idx_book_copies_book_id
    ON book_copies (book_id);

CREATE INDEX IF NOT EXISTS idx_book_issues_book_copy_id
    ON book_issues (book_copy_id);

INSERT INTO book_copies (id, book_id, barcode, status, version)
SELECT
    u.copy_id,
    u.book_id,
    'LEGACY-' || u.isbn || '-' || u.copy_id,
    u.status,
    0
FROM (
    SELECT
        nextval('book_copy_seq') AS copy_id,
        b.id AS book_id,
        b.isbn,
        COALESCE(b.status, 'AVAILABLE') AS status
    FROM books b
    WHERE NOT EXISTS (
        SELECT 1
        FROM book_copies bc
        WHERE bc.book_id = b.id
    )
) u;

UPDATE book_issues
SET book_copy_id = (
    SELECT MIN(bc.id)
    FROM book_copies bc
    WHERE bc.book_id = book_issues.book_id
)
WHERE book_copy_id IS NULL
  AND EXISTS (
      SELECT 1
      FROM book_copies bc
      WHERE bc.book_id = book_issues.book_id
  );
