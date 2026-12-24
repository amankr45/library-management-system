-- ============================================================
-- V7: Sync schema for book_copies, fines, circulation_policies,
-- and book_issues columns (book_copy_id, renewal_count)
-- ============================================================

CREATE SEQUENCE IF NOT EXISTS book_copy_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS fine_sequence START WITH 1 INCREMENT BY 1;

CREATE TABLE IF NOT EXISTS book_copies (
    id BIGINT NOT NULL,
    book_id BIGINT NOT NULL,
    barcode VARCHAR(64) NOT NULL UNIQUE,
    status VARCHAR(255) NOT NULL CHECK (status IN ('AVAILABLE', 'ISSUED', 'LOST', 'DAMAGED', 'RESERVED')),
    version BIGINT,
    PRIMARY KEY (id),
    CONSTRAINT fk_book_copies_book FOREIGN KEY (book_id) REFERENCES books (id)
);

ALTER TABLE book_issues
    ADD COLUMN IF NOT EXISTS book_copy_id BIGINT,
    ADD COLUMN IF NOT EXISTS renewal_count INTEGER NOT NULL DEFAULT 0;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'fk_book_issues_book_copy'
    ) THEN
        ALTER TABLE book_issues
            ADD CONSTRAINT fk_book_issues_book_copy
            FOREIGN KEY (book_copy_id) REFERENCES book_copies (id);
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS circulation_policies (
    membership_type VARCHAR(30) NOT NULL CHECK (membership_type IN ('STUDENT', 'FACULTY', 'STAFF')),
    loan_duration_days INTEGER NOT NULL,
    max_active_loans INTEGER NOT NULL,
    max_renewals INTEGER NOT NULL,
    renewal_duration_days INTEGER NOT NULL,
    PRIMARY KEY (membership_type)
);

CREATE TABLE IF NOT EXISTS fines (
    id BIGINT NOT NULL,
    book_issue_id BIGINT NOT NULL UNIQUE,
    member_id BIGINT NOT NULL,
    overdue_days BIGINT NOT NULL,
    amount NUMERIC(10, 2) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('UNPAID', 'PAID', 'WAIVED')),
    assessed_date DATE NOT NULL,
    settled_date DATE,
    waiver_reason VARCHAR(500),
    PRIMARY KEY (id),
    CONSTRAINT fk_fines_book_issue FOREIGN KEY (book_issue_id) REFERENCES book_issues (id),
    CONSTRAINT fk_fines_member FOREIGN KEY (member_id) REFERENCES members (id)
);
