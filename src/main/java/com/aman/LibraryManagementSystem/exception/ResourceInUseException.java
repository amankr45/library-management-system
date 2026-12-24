package com.aman.LibraryManagementSystem.exception;

import org.springframework.http.HttpStatus;

public class ResourceInUseException extends DomainException {

    public ResourceInUseException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
