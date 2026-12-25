package com.aman.LibraryManagementSystem.enums;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MembershipTypeTest {

    @Test
    void shouldExposeStudentPolicyDefaults() {
        assertEquals(14, MembershipType.STUDENT.getLoanDurationDays());
        assertEquals(3, MembershipType.STUDENT.getMaxActiveLoans());
        assertEquals(2, MembershipType.STUDENT.getMaxRenewals());
        assertEquals(7, MembershipType.STUDENT.getRenewalDurationDays());
        assertEquals(3, MembershipType.STUDENT.getMaxActiveHolds());
        assertEquals(3, MembershipType.STUDENT.getHoldPickupWindowDays());
    }

    @Test
    void shouldExposeFacultyPolicyDefaults() {
        assertEquals(30, MembershipType.FACULTY.getLoanDurationDays());
        assertEquals(10, MembershipType.FACULTY.getMaxActiveLoans());
        assertEquals(3, MembershipType.FACULTY.getMaxRenewals());
        assertEquals(14, MembershipType.FACULTY.getRenewalDurationDays());
        assertEquals(10, MembershipType.FACULTY.getMaxActiveHolds());
        assertEquals(7, MembershipType.FACULTY.getHoldPickupWindowDays());
    }

    @Test
    void shouldExposeStaffPolicyDefaults() {
        assertEquals(21, MembershipType.STAFF.getLoanDurationDays());
        assertEquals(5, MembershipType.STAFF.getMaxActiveLoans());
        assertEquals(2, MembershipType.STAFF.getMaxRenewals());
        assertEquals(7, MembershipType.STAFF.getRenewalDurationDays());
        assertEquals(5, MembershipType.STAFF.getMaxActiveHolds());
        assertEquals(5, MembershipType.STAFF.getHoldPickupWindowDays());
    }
}
