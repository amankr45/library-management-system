package com.aman.LibraryManagementSystem.dto.response;

public class BatchImportRowError {

    private int lineNumber;
    private String isbn;
    private String message;

    public BatchImportRowError() {
    }

    public BatchImportRowError(int lineNumber, String isbn, String message) {
        this.lineNumber = lineNumber;
        this.isbn = isbn;
        this.message = message;
    }

    public int getLineNumber() {
        return lineNumber;
    }

    public void setLineNumber(int lineNumber) {
        this.lineNumber = lineNumber;
    }

    public String getIsbn() {
        return isbn;
    }

    public void setIsbn(String isbn) {
        this.isbn = isbn;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
