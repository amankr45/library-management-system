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
                policy.getRenewalDurationDays()
        );
    }

    public void updateEntity(CirculationPolicyRequest request, CirculationPolicy policy) {
        if (request == null || policy == null) {
            return;
        }

        policy.setLoanDurationDays(request.getLoanDurationDays());
        policy.setMaxActiveLoans(request.getMaxActiveLoans());
        policy.setMaxRenewals(request.getMaxRenewals());
        policy.setRenewalDurationDays(request.getRenewalDurationDays());
    }
}
