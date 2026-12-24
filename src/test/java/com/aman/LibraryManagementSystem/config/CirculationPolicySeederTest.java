package com.aman.LibraryManagementSystem.config;

import com.aman.LibraryManagementSystem.entity.CirculationPolicy;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.repository.CirculationPolicyRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CirculationPolicySeederTest {

    @Mock
    private CirculationPolicyRepository circulationPolicyRepository;

    @InjectMocks
    private CirculationPolicySeeder circulationPolicySeeder;

    @Test
    void shouldSeedDefaultPoliciesForAllMembershipTypesWhenMissing() {
        when(circulationPolicyRepository.existsById(any(MembershipType.class)))
                .thenReturn(false);

        circulationPolicySeeder.run(null);

        ArgumentCaptor<CirculationPolicy> captor = ArgumentCaptor.forClass(CirculationPolicy.class);
        verify(circulationPolicyRepository, times(3)).save(captor.capture());

        List<MembershipType> seededTypes = captor.getAllValues()
                .stream()
                .map(CirculationPolicy::getMembershipType)
                .toList();

        assertEquals(3, seededTypes.size());
        assertTrue(seededTypes.contains(MembershipType.STUDENT));
        assertTrue(seededTypes.contains(MembershipType.FACULTY));
        assertTrue(seededTypes.contains(MembershipType.STAFF));
    }

    @Test
    void shouldNotDuplicatePoliciesWhenRowsAlreadyExist() {
        when(circulationPolicyRepository.existsById(any(MembershipType.class)))
                .thenReturn(true);

        circulationPolicySeeder.run(null);

        verify(circulationPolicyRepository, never()).save(any(CirculationPolicy.class));
    }

    @Test
    void shouldSeedOnlyMissingPolicies() {
        when(circulationPolicyRepository.existsById(MembershipType.STUDENT)).thenReturn(true);
        when(circulationPolicyRepository.existsById(MembershipType.FACULTY)).thenReturn(false);
        when(circulationPolicyRepository.existsById(MembershipType.STAFF)).thenReturn(true);

        circulationPolicySeeder.seedDefaultPolicies();

        ArgumentCaptor<CirculationPolicy> captor = ArgumentCaptor.forClass(CirculationPolicy.class);
        verify(circulationPolicyRepository, times(1)).save(captor.capture());
        assertEquals(MembershipType.FACULTY, captor.getValue().getMembershipType());
    }
}
