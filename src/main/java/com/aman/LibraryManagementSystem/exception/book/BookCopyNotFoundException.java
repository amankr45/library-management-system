package com.aman.LibraryManagementSystem.exception.book;

public class BookCopyNotFoundException extends RuntimeException {

    public BookCopyNotFoundException(Long copyId) {
        super("Book copy not found : " + copyId);
    }

    public BookCopyNotFoundException(Long bookId, Long copyId) {
        super("Book copy " + copyId + " not found for book : " + bookId);
    }

    public BookCopyNotFoundException(String barcode) {
        super("Book copy not found with barcode : " + barcode);
    }
}
