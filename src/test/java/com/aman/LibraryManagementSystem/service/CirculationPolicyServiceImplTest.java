package com.aman.LibraryManagementSystem.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.aman.LibraryManagementSystem.dto.request.CirculationPolicyRequest;
import com.aman.LibraryManagementSystem.dto.response.CirculationPolicyResponse;
import com.aman.LibraryManagementSystem.entity.CirculationPolicy;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.exception.policy.CirculationPolicyNotFoundException;
import com.aman.LibraryManagementSystem.mapper.CirculationPolicyMapper;
import com.aman.LibraryManagementSystem.repository.CirculationPolicyRepository;
import com.aman.LibraryManagementSystem.service.impl.CirculationPolicyServiceImpl;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CirculationPolicyServiceImplTest {

    @Mock private CirculationPolicyRepository circulationPolicyRepository;

    @Mock private CirculationPolicyMapper circulationPolicyMapper;

    @InjectMocks private CirculationPolicyServiceImpl circulationPolicyService;

    @Test
    void shouldGetAllPolicies() {
        CirculationPolicy studentPolicy =
                new CirculationPolicy(MembershipType.STUDENT, 14, 3, 2, 7);
        CirculationPolicy facultyPolicy =
                new CirculationPolicy(MembershipType.FACULTY, 30, 10, 3, 14);
        CirculationPolicyResponse studentResp =
                new CirculationPolicyResponse(MembershipType.STUDENT, 14, 3, 2, 7);
        CirculationPolicyResponse facultyResp =
                new CirculationPolicyResponse(MembershipType.FACULTY, 30, 10, 3, 14);

        when(circulationPolicyRepository.findAll())
                .thenReturn(List.of(studentPolicy, facultyPolicy));
        when(circulationPolicyMapper.toResponse(studentPolicy)).thenReturn(studentResp);
        when(circulationPolicyMapper.toResponse(facultyPolicy)).thenReturn(facultyResp);

        List<CirculationPolicyResponse> result = circulationPolicyService.getAllPolicies();

        assertEquals(2, result.size());
        assertSame(studentResp, result.getFirst());
        assertSame(facultyResp, result.get(1));
    }

    @Test
    void shouldGetPolicyByMembershipType() {
        CirculationPolicy policy = new CirculationPolicy(MembershipType.FACULTY, 30, 10, 3, 14);
        CirculationPolicyResponse response =
                new CirculationPolicyResponse(MembershipType.FACULTY, 30, 10, 3, 14);

        when(circulationPolicyRepository.findById(MembershipType.FACULTY))
                .thenReturn(Optional.of(policy));
        when(circulationPolicyMapper.toResponse(policy)).thenReturn(response);

        CirculationPolicyResponse result =
                circulationPolicyService.getPolicyByMembershipType(MembershipType.FACULTY);

        assertSame(response, result);
    }

    @Test
    void shouldThrowNotFoundWhenPolicyMissing() {
        when(circulationPolicyRepository.findById(MembershipType.STAFF))
                .thenReturn(Optional.empty());

        assertThrows(
                CirculationPolicyNotFoundException.class,
                () -> circulationPolicyService.getPolicyByMembershipType(MembershipType.STAFF));
    }

    @Test
    void shouldUpdatePolicySuccessfully() {
        CirculationPolicy policy = new CirculationPolicy(MembershipType.FACULTY, 30, 10, 3, 14);
        CirculationPolicyRequest request = new CirculationPolicyRequest(45, 15, 5, 21);
        CirculationPolicyResponse response =
                new CirculationPolicyResponse(MembershipType.FACULTY, 45, 15, 5, 21);

        when(circulationPolicyRepository.findById(MembershipType.FACULTY))
                .thenReturn(Optional.of(policy));
        when(circulationPolicyRepository.save(policy)).thenReturn(policy);
        when(circulationPolicyMapper.toResponse(policy)).thenReturn(response);

        CirculationPolicyResponse result =
                circulationPolicyService.updatePolicy(MembershipType.FACULTY, request);

        assertSame(response, result);
        verify(circulationPolicyMapper).updateEntity(request, policy);
        verify(circulationPolicyRepository).save(policy);
    }

    @Test
    void shouldThrowNotFoundWhenUpdatingMissingPolicy() {
        CirculationPolicyRequest request = new CirculationPolicyRequest(21, 5, 2, 7);
        when(circulationPolicyRepository.findById(MembershipType.STUDENT))
                .thenReturn(Optional.empty());

        assertThrows(
                CirculationPolicyNotFoundException.class,
                () -> circulationPolicyService.updatePolicy(MembershipType.STUDENT, request));
        verify(circulationPolicyRepository, never()).save(any());
    }
}
