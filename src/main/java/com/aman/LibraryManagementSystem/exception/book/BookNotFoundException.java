package com.aman.LibraryManagementSystem.exception.book;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class BookNotFoundException
        extends DomainException {

    public BookNotFoundException(Long id) {
        super(
                HttpStatus.NOT_FOUND,
                "Book not found : " + id
        );
    }

}