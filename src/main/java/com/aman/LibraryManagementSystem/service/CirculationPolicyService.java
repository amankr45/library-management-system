package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.dto.request.CirculationPolicyRequest;
import com.aman.LibraryManagementSystem.dto.response.CirculationPolicyResponse;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import java.util.List;

public interface CirculationPolicyService {

    List<CirculationPolicyResponse> getAllPolicies();

    CirculationPolicyResponse getPolicyByMembershipType(MembershipType membershipType);

    CirculationPolicyResponse updatePolicy(
            MembershipType membershipType, CirculationPolicyRequest request);
}
