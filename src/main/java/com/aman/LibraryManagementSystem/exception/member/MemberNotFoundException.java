package com.aman.LibraryManagementSystem.exception.member;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class MemberNotFoundException extends DomainException {
    public MemberNotFoundException(Long id) {
        super(HttpStatus.NOT_FOUND, "Member not found with id : " + id);
    }

    public MemberNotFoundException(String email) {
        super(HttpStatus.NOT_FOUND, "Member not found with email : " + email);
    }
}
