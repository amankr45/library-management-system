package com.aman.LibraryManagementSystem.mapper;

import com.aman.LibraryManagementSystem.dto.request.CirculationPolicyRequest;
import com.aman.LibraryManagementSystem.dto.response.CirculationPolicyResponse;
import com.aman.LibraryManagementSystem.entity.CirculationPolicy;
import org.springframework.stereotype.Component;

@Component
public class CirculationPolicyMapper {

    public CirculationPolicyResponse toResponse(CirculationPolicy policy) {
        if (policy == null) {
            return null;
        }

        return new CirculationPolicyResponse(
                policy.getMembershipType(),
                policy.getLoanDurationDays(),
                policy.getMaxActiveLoans(),
                policy.getMaxRenewals(),
                policy.getRenewalDurationDays(),
                policy.getMaxActiveHolds(),
                policy.getHoldPickupWindowDays());
    }

    public void updateEntity(CirculationPolicyRequest request, CirculationPolicy policy) {
        if (request == null || policy == null) {
            return;
        }

        policy.setLoanDurationDays(request.getLoanDurationDays());
        policy.setMaxActiveLoans(request.getMaxActiveLoans());
        policy.setMaxRenewals(request.getMaxRenewals());
        policy.setRenewalDurationDays(request.getRenewalDurationDays());
        if (request.getMaxActiveHolds() != null) {
            policy.setMaxActiveHolds(request.getMaxActiveHolds());
        }
        if (request.getHoldPickupWindowDays() != null) {
            policy.setHoldPickupWindowDays(request.getHoldPickupWindowDays());
        }
    }
}
