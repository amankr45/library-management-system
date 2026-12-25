package com.aman.LibraryManagementSystem.enums;

public enum MembershipType {
    STUDENT(14, 3, 2, 7, 3, 3),
    FACULTY(30, 10, 3, 14, 10, 7),
    STAFF(21, 5, 2, 7, 5, 5);

    private final int loanDurationDays;
    private final int maxActiveLoans;
    private final int maxRenewals;
    private final int renewalDurationDays;
    private final int maxActiveHolds;
    private final int holdPickupWindowDays;

    MembershipType(
            int loanDurationDays,
            int maxActiveLoans,
            int maxRenewals,
            int renewalDurationDays,
            int maxActiveHolds,
            int holdPickupWindowDays) {
        this.loanDurationDays = loanDurationDays;
        this.maxActiveLoans = maxActiveLoans;
        this.maxRenewals = maxRenewals;
        this.renewalDurationDays = renewalDurationDays;
        this.maxActiveHolds = maxActiveHolds;
        this.holdPickupWindowDays = holdPickupWindowDays;
    }

    public int getLoanDurationDays() {
        return loanDurationDays;
    }

    public int getMaxActiveLoans() {
        return maxActiveLoans;
    }

    public int getMaxRenewals() {
        return maxRenewals;
    }

    public int getRenewalDurationDays() {
        return renewalDurationDays;
    }

    public int getMaxActiveHolds() {
        return maxActiveHolds;
    }

    public int getHoldPickupWindowDays() {
        return holdPickupWindowDays;
    }
}
