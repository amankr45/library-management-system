package com.aman.LibraryManagementSystem.exception.member;

import com.aman.LibraryManagementSystem.enums.MemberStatus;
import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class MemberNotActiveException extends DomainException {

    public MemberNotActiveException(Long memberId, MemberStatus status) {
        super(
                HttpStatus.CONFLICT,
                "Member with id : " + memberId + " is not active (current status: " + status + ")");
    }

    public MemberNotActiveException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
