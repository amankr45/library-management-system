package com.aman.LibraryManagementSystem.exception;

import org.springframework.http.HttpStatus;

import java.util.Objects;

public abstract class DomainException extends RuntimeException {

    private final HttpStatus status;

    protected DomainException(HttpStatus status, String message) {
        super(message);
        this.status = Objects.requireNonNull(status, "HttpStatus must not be null");
    }

    public HttpStatus getStatus() {
        return status;
    }
}
