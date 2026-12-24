-- ============================================================
-- V6: Add composite and descending indexes on book_issues
-- Supports paginated history queries ordered by issue_date DESC
-- without full table scans or in-memory sorts.
-- ============================================================

CREATE INDEX IF NOT EXISTS idx_book_issues_member_issue_date
    ON book_issues (member_id, issue_date DESC, id DESC);

CREATE INDEX IF NOT EXISTS idx_book_issues_book_issue_date
    ON book_issues (book_id, issue_date DESC, id DESC);

CREATE INDEX IF NOT EXISTS idx_book_issues_issue_date
    ON book_issues (issue_date DESC, id DESC);
