package com.aman.LibraryManagementSystem.exception.member;

import com.aman.LibraryManagementSystem.enums.MemberStatus;

public class MemberNotActiveException extends RuntimeException {

    public MemberNotActiveException(Long memberId, MemberStatus status) {
        super("Member with id : " + memberId + " is not active (current status: " + status + ")");
    }

    public MemberNotActiveException(String message) {
        super(message);
    }
}
