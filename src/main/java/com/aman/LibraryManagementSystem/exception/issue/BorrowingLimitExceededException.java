package com.aman.LibraryManagementSystem.exception.issue;

public class BorrowingLimitExceededException extends RuntimeException {

    public BorrowingLimitExceededException(String message) {
        super(message);
    }
}
