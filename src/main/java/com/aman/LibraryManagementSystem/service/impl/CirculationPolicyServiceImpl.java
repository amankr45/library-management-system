package com.aman.LibraryManagementSystem.service.impl;

import com.aman.LibraryManagementSystem.dto.request.CirculationPolicyRequest;
import com.aman.LibraryManagementSystem.dto.response.CirculationPolicyResponse;
import com.aman.LibraryManagementSystem.entity.CirculationPolicy;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.exception.policy.CirculationPolicyNotFoundException;
import com.aman.LibraryManagementSystem.mapper.CirculationPolicyMapper;
import com.aman.LibraryManagementSystem.repository.CirculationPolicyRepository;
import com.aman.LibraryManagementSystem.service.CirculationPolicyService;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CirculationPolicyServiceImpl implements CirculationPolicyService {

    private final CirculationPolicyRepository circulationPolicyRepository;
    private final CirculationPolicyMapper circulationPolicyMapper;

    public CirculationPolicyServiceImpl(
            CirculationPolicyRepository circulationPolicyRepository,
            CirculationPolicyMapper circulationPolicyMapper) {
        this.circulationPolicyRepository = circulationPolicyRepository;
        this.circulationPolicyMapper = circulationPolicyMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CirculationPolicyResponse> getAllPolicies() {
        return circulationPolicyRepository.findAll().stream()
                .map(circulationPolicyMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CirculationPolicyResponse getPolicyByMembershipType(MembershipType membershipType) {
        CirculationPolicy policy =
                circulationPolicyRepository
                        .findById(membershipType)
                        .orElseThrow(() -> new CirculationPolicyNotFoundException(membershipType));

        return circulationPolicyMapper.toResponse(policy);
    }

    @Override
    @Transactional
    public CirculationPolicyResponse updatePolicy(
            MembershipType membershipType, CirculationPolicyRequest request) {
        CirculationPolicy policy =
                circulationPolicyRepository
                        .findById(membershipType)
                        .orElseThrow(() -> new CirculationPolicyNotFoundException(membershipType));

        circulationPolicyMapper.updateEntity(request, policy);
        CirculationPolicy updatedPolicy = circulationPolicyRepository.save(policy);

        return circulationPolicyMapper.toResponse(updatedPolicy);
    }
}
