-- ============================================================
-- V1: Initial Library Management System Schema
-- Matches JPA entities: books, members, users, book_issues
-- ============================================================

CREATE SEQUENCE IF NOT EXISTS book_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS member_sequence START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS user_id_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS book_issue_sequence START WITH 1 INCREMENT BY 1;

CREATE TABLE IF NOT EXISTS books (
    id BIGINT NOT NULL,
    title VARCHAR(200) NOT NULL,
    author VARCHAR(100) NOT NULL,
    isbn VARCHAR(20) NOT NULL UNIQUE,
    category VARCHAR(255) NOT NULL CHECK (category IN ('PROGRAMMING', 'FICTION', 'SCIENCE', 'HISTORY', 'BIOGRAPHY', 'SELF_HELP')),
    status VARCHAR(255) NOT NULL CHECK (status IN ('AVAILABLE', 'ISSUED', 'LOST', 'DAMAGED', 'RESERVED')),
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS members (
    id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(150) NOT NULL UNIQUE,
    phone VARCHAR(20) NOT NULL,
    membership_type VARCHAR(30) NOT NULL CHECK (membership_type IN ('STUDENT', 'FACULTY', 'STAFF')),
    status VARCHAR(30) NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE', 'SUSPENDED')),
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS users (
    id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(150) NOT NULL,
    password VARCHAR(255) NOT NULL,
    role VARCHAR(30) NOT NULL CHECK (role IN ('ADMIN', 'LIBRARIAN')),
    enabled BOOLEAN NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email)
);

CREATE TABLE IF NOT EXISTS book_issues (
    id BIGINT NOT NULL,
    book_id BIGINT NOT NULL,
    member_id BIGINT NOT NULL,
    issue_date DATE NOT NULL,
    due_date DATE NOT NULL,
    return_date DATE,
    issue_status VARCHAR(255) NOT NULL CHECK (issue_status IN ('ISSUED', 'RETURNED', 'OVERDUE')),
    PRIMARY KEY (id),
    CONSTRAINT fk_book_issues_book FOREIGN KEY (book_id) REFERENCES books (id),
    CONSTRAINT fk_book_issues_member FOREIGN KEY (member_id) REFERENCES members (id)
);
