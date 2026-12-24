package com.aman.LibraryManagementSystem.dto.response;

import com.aman.LibraryManagementSystem.enums.MembershipType;

public class CirculationPolicyResponse {

    private MembershipType membershipType;
    private int loanDurationDays;
    private int maxActiveLoans;
    private int maxRenewals;
    private int renewalDurationDays;

    public CirculationPolicyResponse() {
    }

    public CirculationPolicyResponse(
            MembershipType membershipType,
            int loanDurationDays,
            int maxActiveLoans,
            int maxRenewals,
            int renewalDurationDays
    ) {
        this.membershipType = membershipType;
        this.loanDurationDays = loanDurationDays;
        this.maxActiveLoans = maxActiveLoans;
        this.maxRenewals = maxRenewals;
        this.renewalDurationDays = renewalDurationDays;
    }

    public MembershipType getMembershipType() {
        return membershipType;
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
