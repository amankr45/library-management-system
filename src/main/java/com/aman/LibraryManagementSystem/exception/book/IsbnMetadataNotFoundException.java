package com.aman.LibraryManagementSystem.exception.book;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class IsbnMetadataNotFoundException extends DomainException {

    public IsbnMetadataNotFoundException(String normalizedIsbn) {
        super(HttpStatus.NOT_FOUND, "No metadata found for ISBN: " + normalizedIsbn);
    }
}
