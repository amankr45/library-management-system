-- ============================================================
-- V8: Add book_holds table and hold policy columns on
-- circulation_policies
-- ============================================================

ALTER TABLE circulation_policies
    ADD COLUMN IF NOT EXISTS max_active_holds INTEGER NOT NULL DEFAULT 3,
    ADD COLUMN IF NOT EXISTS hold_pickup_window_days INTEGER NOT NULL DEFAULT 3;

UPDATE circulation_policies
SET max_active_holds = 10,
    hold_pickup_window_days = 7
WHERE membership_type = 'FACULTY'
  AND max_active_holds = 3
  AND hold_pickup_window_days = 3;

UPDATE circulation_policies
SET max_active_holds = 5,
    hold_pickup_window_days = 5
WHERE membership_type = 'STAFF'
  AND max_active_holds = 3
  AND hold_pickup_window_days = 3;

CREATE SEQUENCE IF NOT EXISTS book_hold_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE IF NOT EXISTS book_holds (
    id BIGINT NOT NULL,
    book_id BIGINT NOT NULL,
    book_copy_id BIGINT,
    member_id BIGINT NOT NULL,
    status VARCHAR(30) NOT NULL CHECK (status IN ('QUEUED', 'READY_FOR_PICKUP', 'FULFILLED', 'CANCELLED', 'EXPIRED')),
    placed_at TIMESTAMP WITH TIME ZONE NOT NULL,
    ready_at TIMESTAMP WITH TIME ZONE,
    pickup_expires_at TIMESTAMP WITH TIME ZONE,
    fulfilled_at TIMESTAMP WITH TIME ZONE,
    cancelled_at TIMESTAMP WITH TIME ZONE,
    version BIGINT,
    PRIMARY KEY (id),
    CONSTRAINT fk_book_holds_book FOREIGN KEY (book_id) REFERENCES books (id),
    CONSTRAINT fk_book_holds_book_copy FOREIGN KEY (book_copy_id) REFERENCES book_copies (id),
    CONSTRAINT fk_book_holds_member FOREIGN KEY (member_id) REFERENCES members (id)
);

CREATE INDEX IF NOT EXISTS idx_book_holds_book_status_placed
    ON book_holds (book_id, status, placed_at, id);

CREATE INDEX IF NOT EXISTS idx_book_holds_member_status
    ON book_holds (member_id, status);

CREATE INDEX IF NOT EXISTS idx_book_holds_status_expires
    ON book_holds (status, pickup_expires_at);

CREATE INDEX IF NOT EXISTS idx_book_holds_copy_status
    ON book_holds (book_copy_id, status);
