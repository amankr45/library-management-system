package com.aman.LibraryManagementSystem.exception.policy;

import com.aman.LibraryManagementSystem.enums.MembershipType;

public class CirculationPolicyNotFoundException extends RuntimeException {

    public CirculationPolicyNotFoundException(MembershipType membershipType) {
        super("Circulation policy not found for membership type : " + membershipType);
    }
}
