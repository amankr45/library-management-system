package com.aman.LibraryManagementSystem.dto.response;

import com.aman.LibraryManagementSystem.enums.MembershipType;

public class CirculationPolicyResponse {

    private MembershipType membershipType;
    private int loanDurationDays;
    private int maxActiveLoans;
    private int maxRenewals;
    private int renewalDurationDays;
    private int maxActiveHolds;
    private int holdPickupWindowDays;

    public CirculationPolicyResponse() {}

    public CirculationPolicyResponse(
            MembershipType membershipType,
            int loanDurationDays,
            int maxActiveLoans,
            int maxRenewals,
            int renewalDurationDays) {
        this(
                membershipType,
                loanDurationDays,
                maxActiveLoans,
                maxRenewals,
                renewalDurationDays,
                membershipType != null ? membershipType.getMaxActiveHolds() : 0,
                membershipType != null ? membershipType.getHoldPickupWindowDays() : 0);
    }

    public CirculationPolicyResponse(
            MembershipType membershipType,
            int loanDurationDays,
            int maxActiveLoans,
            int maxRenewals,
            int renewalDurationDays,
            int maxActiveHolds,
            int holdPickupWindowDays) {
        this.membershipType = membershipType;
        this.loanDurationDays = loanDurationDays;
        this.maxActiveLoans = maxActiveLoans;
        this.maxRenewals = maxRenewals;
        this.renewalDurationDays = renewalDurationDays;
        this.maxActiveHolds = maxActiveHolds;
        this.holdPickupWindowDays = holdPickupWindowDays;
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

    public int getMaxActiveHolds() {
        return maxActiveHolds;
    }

    public int getHoldPickupWindowDays() {
        return holdPickupWindowDays;
    }
}
