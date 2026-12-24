package com.aman.LibraryManagementSystem.exception.pagination;

public class InvalidCursorException extends RuntimeException {

    public InvalidCursorException(String message) {
        super(message);
    }
}
