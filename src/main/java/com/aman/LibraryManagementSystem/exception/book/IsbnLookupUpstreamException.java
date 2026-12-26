package com.aman.LibraryManagementSystem.exception.book;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class IsbnLookupUpstreamException extends DomainException {

    public IsbnLookupUpstreamException(HttpStatus status, String message) {
        super(status, message);
    }
}
