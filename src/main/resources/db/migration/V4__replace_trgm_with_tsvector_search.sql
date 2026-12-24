-- ============================================================
-- V4: Replace pg_trgm wildcard indexes with PostgreSQL tsvector
-- full-text search (GIN) and B-tree ISBN prefix/exact index.
-- ============================================================

DROP INDEX IF EXISTS idx_books_title_trgm;
DROP INDEX IF EXISTS idx_books_author_trgm;
DROP INDEX IF EXISTS idx_books_isbn_trgm;

ALTER TABLE books
    ADD COLUMN IF NOT EXISTS search_vector tsvector
    GENERATED ALWAYS AS (
        setweight(to_tsvector('english', coalesce(title, '')), 'A') ||
        setweight(to_tsvector('english', coalesce(author, '')), 'B')
    ) STORED;

CREATE INDEX IF NOT EXISTS idx_books_search_vector_gin
    ON books USING gin (search_vector);

CREATE INDEX IF NOT EXISTS idx_books_isbn_prefix
    ON books USING btree (lower(isbn) text_pattern_ops);
