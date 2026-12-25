package com.aman.LibraryManagementSystem.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aman.LibraryManagementSystem.config.SecurityConfig;
import com.aman.LibraryManagementSystem.dto.request.CirculationPolicyRequest;
import com.aman.LibraryManagementSystem.dto.response.CirculationPolicyResponse;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.exception.policy.CirculationPolicyNotFoundException;
import com.aman.LibraryManagementSystem.security.CustomUserDetailsService;
import com.aman.LibraryManagementSystem.service.CirculationPolicyService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(CirculationPolicyController.class)
@Import(SecurityConfig.class)
class CirculationPolicyControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private CirculationPolicyService circulationPolicyService;

    @MockitoBean private CustomUserDetailsService userDetailsService;

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor jwtWithRole(Role role) {
        return jwt().jwt(builder -> builder.claim("role", role.name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Test
    void shouldGetAllPoliciesSuccessfully() throws Exception {
        List<CirculationPolicyResponse> policies =
                List.of(
                        new CirculationPolicyResponse(MembershipType.STUDENT, 14, 3, 2, 7),
                        new CirculationPolicyResponse(MembershipType.FACULTY, 30, 10, 3, 14),
                        new CirculationPolicyResponse(MembershipType.STAFF, 21, 5, 2, 7));

        when(circulationPolicyService.getAllPolicies()).thenReturn(policies);

        mockMvc.perform(get("/circulation-policies").with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].membershipType").value("STUDENT"))
                .andExpect(jsonPath("$[0].loanDurationDays").value(14))
                .andExpect(jsonPath("$[1].membershipType").value("FACULTY"))
                .andExpect(jsonPath("$[2].membershipType").value("STAFF"));

        verify(circulationPolicyService).getAllPolicies();
    }

    @Test
    void shouldGetPolicyByMembershipTypeSuccessfully() throws Exception {
        CirculationPolicyResponse response =
                new CirculationPolicyResponse(MembershipType.FACULTY, 30, 10, 3, 14);

        when(circulationPolicyService.getPolicyByMembershipType(MembershipType.FACULTY))
                .thenReturn(response);

        mockMvc.perform(
                        get("/circulation-policies/{membershipType}", "FACULTY")
                                .with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membershipType").value("FACULTY"))
                .andExpect(jsonPath("$.loanDurationDays").value(30))
                .andExpect(jsonPath("$.maxActiveLoans").value(10))
                .andExpect(jsonPath("$.maxRenewals").value(3))
                .andExpect(jsonPath("$.renewalDurationDays").value(14));

        verify(circulationPolicyService).getPolicyByMembershipType(MembershipType.FACULTY);
    }

    @Test
    void shouldUpdatePolicySuccessfully() throws Exception {
        CirculationPolicyResponse updated =
                new CirculationPolicyResponse(MembershipType.FACULTY, 45, 12, 4, 14);

        when(circulationPolicyService.updatePolicy(
                        eq(MembershipType.FACULTY), any(CirculationPolicyRequest.class)))
                .thenReturn(updated);

        mockMvc.perform(
                        put("/circulation-policies/{membershipType}", "FACULTY")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                            "loanDurationDays": 45,
                                            "maxActiveLoans": 12,
                                            "maxRenewals": 4,
                                            "renewalDurationDays": 14
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membershipType").value("FACULTY"))
                .andExpect(jsonPath("$.loanDurationDays").value(45))
                .andExpect(jsonPath("$.maxActiveLoans").value(12))
                .andExpect(jsonPath("$.maxRenewals").value(4))
                .andExpect(jsonPath("$.renewalDurationDays").value(14));

        verify(circulationPolicyService)
                .updatePolicy(eq(MembershipType.FACULTY), any(CirculationPolicyRequest.class));
    }

    @Test
    void shouldReturnBadRequestWhenPolicyValuesAreNotPositive() throws Exception {
        mockMvc.perform(
                        put("/circulation-policies/{membershipType}", "STUDENT")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                            "loanDurationDays": 0,
                                            "maxActiveLoans": -1,
                                            "maxRenewals": 0,
                                            "renewalDurationDays": -5
                                        }
                                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.loanDurationDays").exists())
                .andExpect(jsonPath("$.fieldErrors.maxActiveLoans").exists())
                .andExpect(jsonPath("$.fieldErrors.maxRenewals").exists())
                .andExpect(jsonPath("$.fieldErrors.renewalDurationDays").exists());
    }

    @Test
    void shouldReturnNotFoundWhenPolicyDoesNotExist() throws Exception {
        when(circulationPolicyService.getPolicyByMembershipType(MembershipType.STAFF))
                .thenThrow(new CirculationPolicyNotFoundException(MembershipType.STAFF));

        mockMvc.perform(
                        get("/circulation-policies/{membershipType}", "STAFF")
                                .with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void shouldReturnUnauthorizedWithoutJwt() throws Exception {
        mockMvc.perform(get("/circulation-policies")).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldReturnForbiddenWhenJwtHasNoRoleAuthority() throws Exception {
        mockMvc.perform(get("/circulation-policies").with(jwt())).andExpect(status().isForbidden());

        verify(circulationPolicyService, never()).getAllPolicies();
    }

    @Test
    void shouldUpdatePolicyHoldLimitsAndPickupWindow() throws Exception {
        CirculationPolicyResponse updated =
                new CirculationPolicyResponse(MembershipType.STUDENT, 14, 3, 2, 7, 4, 5);

        when(circulationPolicyService.updatePolicy(
                        eq(MembershipType.STUDENT), any(CirculationPolicyRequest.class)))
                .thenReturn(updated);

        mockMvc.perform(
                        put("/circulation-policies/{membershipType}", "STUDENT")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                            "loanDurationDays": 14,
                                            "maxActiveLoans": 3,
                                            "maxRenewals": 2,
                                            "renewalDurationDays": 7,
                                            "maxActiveHolds": 4,
                                            "holdPickupWindowDays": 5
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxActiveHolds").value(4))
                .andExpect(jsonPath("$.holdPickupWindowDays").value(5));
    }

    @Test
    void shouldRejectNonPositiveHoldPolicyValues() throws Exception {
        mockMvc.perform(
                        put("/circulation-policies/{membershipType}", "STUDENT")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                            "loanDurationDays": 14,
                                            "maxActiveLoans": 3,
                                            "maxRenewals": 2,
                                            "renewalDurationDays": 7,
                                            "maxActiveHolds": 0,
                                            "holdPickupWindowDays": -2
                                        }
                                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.maxActiveHolds").exists())
                .andExpect(jsonPath("$.fieldErrors.holdPickupWindowDays").exists());
    }
}
