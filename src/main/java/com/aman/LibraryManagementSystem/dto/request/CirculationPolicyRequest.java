package com.aman.LibraryManagementSystem.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public class CirculationPolicyRequest {

    @NotNull(message = "Loan duration days is required.")
    @Min(value = 1, message = "Loan duration days must be at least 1.")
    private Integer loanDurationDays;

    @NotNull(message = "Max active loans is required.")
    @Min(value = 1, message = "Max active loans must be at least 1.")
    private Integer maxActiveLoans;

    @NotNull(message = "Max renewals is required.")
    @Min(value = 1, message = "Max renewals must be at least 1.")
    private Integer maxRenewals;

    @NotNull(message = "Renewal duration days is required.")
    @Min(value = 1, message = "Renewal duration days must be at least 1.")
    private Integer renewalDurationDays;

    @Min(value = 1, message = "Max active holds must be at least 1.")
    private Integer maxActiveHolds;

    @Min(value = 1, message = "Hold pickup window days must be at least 1.")
    private Integer holdPickupWindowDays;

    public CirculationPolicyRequest() {}

    public CirculationPolicyRequest(
            Integer loanDurationDays,
            Integer maxActiveLoans,
            Integer maxRenewals,
            Integer renewalDurationDays) {
        this(loanDurationDays, maxActiveLoans, maxRenewals, renewalDurationDays, null, null);
    }

    public CirculationPolicyRequest(
            Integer loanDurationDays,
            Integer maxActiveLoans,
            Integer maxRenewals,
            Integer renewalDurationDays,
            Integer maxActiveHolds,
            Integer holdPickupWindowDays) {
        this.loanDurationDays = loanDurationDays;
        this.maxActiveLoans = maxActiveLoans;
        this.maxRenewals = maxRenewals;
        this.renewalDurationDays = renewalDurationDays;
        this.maxActiveHolds = maxActiveHolds;
        this.holdPickupWindowDays = holdPickupWindowDays;
    }

    public Integer getLoanDurationDays() {
        return loanDurationDays;
    }

    public void setLoanDurationDays(Integer loanDurationDays) {
        this.loanDurationDays = loanDurationDays;
    }

    public Integer getMaxActiveLoans() {
        return maxActiveLoans;
    }

    public void setMaxActiveLoans(Integer maxActiveLoans) {
        this.maxActiveLoans = maxActiveLoans;
    }

    public Integer getMaxRenewals() {
        return maxRenewals;
    }

    public void setMaxRenewals(Integer maxRenewals) {
        this.maxRenewals = maxRenewals;
    }

    public Integer getRenewalDurationDays() {
        return renewalDurationDays;
    }

    public void setRenewalDurationDays(Integer renewalDurationDays) {
        this.renewalDurationDays = renewalDurationDays;
    }

    public Integer getMaxActiveHolds() {
        return maxActiveHolds;
    }

    public void setMaxActiveHolds(Integer maxActiveHolds) {
        this.maxActiveHolds = maxActiveHolds;
    }

    public Integer getHoldPickupWindowDays() {
        return holdPickupWindowDays;
    }

    public void setHoldPickupWindowDays(Integer holdPickupWindowDays) {
        this.holdPickupWindowDays = holdPickupWindowDays;
    }
}
