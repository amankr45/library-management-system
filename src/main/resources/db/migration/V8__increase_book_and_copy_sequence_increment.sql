-- ============================================================
-- V8: Pool book_seq and book_copy_seq sequence allocation to 50
-- Matches @SequenceGenerator(allocationSize = 50) on Book and BookCopy
-- ============================================================

ALTER SEQUENCE book_seq INCREMENT BY 50;
ALTER SEQUENCE book_copy_seq INCREMENT BY 50;
