package com.aman.LibraryManagementSystem.entity;

import com.aman.LibraryManagementSystem.enums.MembershipType;
import jakarta.persistence.*;

@Entity
@Table(name = "circulation_policies")
public class CirculationPolicy {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "membership_type", nullable = false, length = 30)
    private MembershipType membershipType;

    @Column(name = "loan_duration_days", nullable = false)
    private int loanDurationDays;

    @Column(name = "max_active_loans", nullable = false)
    private int maxActiveLoans;

    @Column(name = "max_renewals", nullable = false)
    private int maxRenewals;

    @Column(name = "renewal_duration_days", nullable = false)
    private int renewalDurationDays;

    @Column(name = "max_active_holds", nullable = false)
    private int maxActiveHolds;

    @Column(name = "hold_pickup_window_days", nullable = false)
    private int holdPickupWindowDays;

    protected CirculationPolicy() {}

    public CirculationPolicy(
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
                membershipType.getMaxActiveHolds(),
                membershipType.getHoldPickupWindowDays());
    }

    public CirculationPolicy(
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

    public void setLoanDurationDays(int loanDurationDays) {
        this.loanDurationDays = loanDurationDays;
    }

    public int getMaxActiveLoans() {
        return maxActiveLoans;
    }

    public void setMaxActiveLoans(int maxActiveLoans) {
        this.maxActiveLoans = maxActiveLoans;
    }

    public int getMaxRenewals() {
        return maxRenewals;
    }

    public void setMaxRenewals(int maxRenewals) {
        this.maxRenewals = maxRenewals;
    }

    public int getRenewalDurationDays() {
        return renewalDurationDays;
    }

    public void setRenewalDurationDays(int renewalDurationDays) {
        this.renewalDurationDays = renewalDurationDays;
    }

    public int getMaxActiveHolds() {
        return maxActiveHolds;
    }

    public void setMaxActiveHolds(int maxActiveHolds) {
        this.maxActiveHolds = maxActiveHolds;
    }

    public int getHoldPickupWindowDays() {
        return holdPickupWindowDays;
    }

    public void setHoldPickupWindowDays(int holdPickupWindowDays) {
        this.holdPickupWindowDays = holdPickupWindowDays;
    }
}
