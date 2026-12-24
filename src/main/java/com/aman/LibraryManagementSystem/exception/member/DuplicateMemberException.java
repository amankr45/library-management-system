package com.aman.LibraryManagementSystem.exception.member;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class DuplicateMemberException extends DomainException {

    public DuplicateMemberException(String email) {
        super(HttpStatus.CONFLICT, "Member with '" + email + "' already exists.");
    }
}
