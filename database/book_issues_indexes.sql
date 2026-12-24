-- Composite and descending indexes for book_issues pagination and history queries.
-- Equivalent to @Table(indexes = ...) on com.aman.LibraryManagementSystem.entity.BookIssue
-- for environments that manage PostgreSQL schemas manually instead of Hibernate ddl-auto=update.

CREATE INDEX IF NOT EXISTS idx_book_issues_member_issue_date
    ON book_issues (member_id, issue_date DESC, id DESC);

CREATE INDEX IF NOT EXISTS idx_book_issues_book_issue_date
    ON book_issues (book_id, issue_date DESC, id DESC);

CREATE INDEX IF NOT EXISTS idx_book_issues_issue_date
    ON book_issues (issue_date DESC, id DESC);
