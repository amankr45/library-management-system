-- ============================================================
-- V2: Enable pg_trgm and add functional GIN trigram indexes
-- Supports case-insensitive leading-wildcard LIKE '%q%' search
-- in BookSpecifications.search on title, author, and isbn.
-- ============================================================

CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX IF NOT EXISTS idx_books_title_trgm
    ON books USING gin (lower(title) gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_books_author_trgm
    ON books USING gin (lower(author) gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_books_isbn_trgm
    ON books USING gin (lower(isbn) gin_trgm_ops);
