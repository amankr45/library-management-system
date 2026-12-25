package com.aman.LibraryManagementSystem.exception.book;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class BookCopyNotFoundException extends DomainException {

    public BookCopyNotFoundException(Long copyId) {
        super(HttpStatus.NOT_FOUND, "Book copy not found : " + copyId);
    }

    public BookCopyNotFoundException(Long bookId, Long copyId) {
        super(HttpStatus.NOT_FOUND, "Book copy " + copyId + " not found for book : " + bookId);
    }
}
