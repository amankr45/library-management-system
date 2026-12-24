package com.aman.LibraryManagementSystem.enums;

public enum MembershipType {
    STUDENT(14, 3, 2, 7),
    FACULTY(30, 10, 3, 14),
    STAFF(21, 5, 2, 7);

    private final int loanDurationDays;
    private final int maxActiveLoans;
    private final int maxRenewals;
    private final int renewalDurationDays;

    MembershipType(
            int loanDurationDays,
            int maxActiveLoans,
            int maxRenewals,
            int renewalDurationDays
    ) {
        this.loanDurationDays = loanDurationDays;
        this.maxActiveLoans = maxActiveLoans;
        this.maxRenewals = maxRenewals;
        this.renewalDurationDays = renewalDurationDays;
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
}
