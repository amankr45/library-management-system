package com.aman.LibraryManagementSystem.exception.policy;

import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class CirculationPolicyNotFoundException extends DomainException {

    public CirculationPolicyNotFoundException(MembershipType membershipType) {
        super(
                HttpStatus.NOT_FOUND,
                "Circulation policy not found for membership type : " + membershipType);
    }
}
