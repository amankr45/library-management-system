package com.aman.LibraryManagementSystem.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aman.LibraryManagementSystem.config.SecurityConfig;
import com.aman.LibraryManagementSystem.dto.response.FinePageResponse;
import com.aman.LibraryManagementSystem.dto.response.FineResponse;
import com.aman.LibraryManagementSystem.enums.FineStatus;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.exception.fine.FineAlreadySettledException;
import com.aman.LibraryManagementSystem.exception.fine.FineNotFoundException;
import com.aman.LibraryManagementSystem.exception.fine.InvalidFinePaymentException;
import com.aman.LibraryManagementSystem.security.CustomUserDetailsService;
import com.aman.LibraryManagementSystem.service.FineService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(FineController.class)
@Import(SecurityConfig.class)
class FineControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private FineService fineService;

    @MockitoBean private CustomUserDetailsService userDetailsService;

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor jwtWithRole(Role role) {
        return jwt().jwt(builder -> builder.claim("role", role.name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Test
    void shouldListFinesWithFiltersAndPagination() throws Exception {
        FineResponse fineResponse =
                new FineResponse(
                        10L,
                        1L,
                        2L,
                        5L,
                        new BigDecimal("5.00"),
                        FineStatus.UNPAID,
                        LocalDate.of(2026, 9, 1),
                        null,
                        null);
        FinePageResponse pageResponse =
                new FinePageResponse(List.of(fineResponse), 0, 20, 1L, 1, true, true);

        when(fineService.getFines(eq(2L), eq(FineStatus.UNPAID), any(Pageable.class)))
                .thenReturn(pageResponse);

        mockMvc.perform(
                        get("/fines")
                                .param("memberId", "2")
                                .param("status", "UNPAID")
                                .param("page", "0")
                                .param("size", "20")
                                .with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(10))
                .andExpect(jsonPath("$.content[0].bookIssueId").value(1))
                .andExpect(jsonPath("$.content[0].memberId").value(2))
                .andExpect(jsonPath("$.content[0].overdueDays").value(5))
                .andExpect(jsonPath("$.content[0].amount").value(5.00))
                .andExpect(jsonPath("$.content[0].status").value("UNPAID"))
                .andExpect(jsonPath("$.totalElements").value(1));

        verify(fineService).getFines(eq(2L), eq(FineStatus.UNPAID), any(Pageable.class));
    }

    @Test
    void shouldPayFineSuccessfully() throws Exception {
        FineResponse paidResponse =
                new FineResponse(
                        10L,
                        1L,
                        2L,
                        5L,
                        new BigDecimal("5.00"),
                        FineStatus.PAID,
                        LocalDate.of(2026, 9, 1),
                        LocalDate.of(2026, 9, 5),
                        null);

        when(fineService.payFine(10L)).thenReturn(paidResponse);

        mockMvc.perform(put("/fines/{fineId}/pay", 10L).with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.settledDate").value("2026-09-05"));

        verify(fineService).payFine(10L);
    }

    @Test
    void shouldWaiveFineWithReasonSuccessfully() throws Exception {
        FineResponse waivedResponse =
                new FineResponse(
                        10L,
                        1L,
                        2L,
                        5L,
                        new BigDecimal("5.00"),
                        FineStatus.WAIVED,
                        LocalDate.of(2026, 9, 1),
                        LocalDate.of(2026, 9, 5),
                        "Approved by head librarian");

        when(fineService.waiveFine(10L, "Approved by head librarian")).thenReturn(waivedResponse);

        mockMvc.perform(
                        put("/fines/{fineId}/waive", 10L)
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "reason": "Approved by head librarian"
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.status").value("WAIVED"))
                .andExpect(jsonPath("$.settledDate").value("2026-09-05"))
                .andExpect(jsonPath("$.waiverReason").value("Approved by head librarian"));

        verify(fineService).waiveFine(10L, "Approved by head librarian");
    }

    @Test
    void shouldReturnConflictWhenFineAlreadySettled() throws Exception {
        when(fineService.payFine(10L))
                .thenThrow(new FineAlreadySettledException("Fine already paid"));

        mockMvc.perform(put("/fines/{fineId}/pay", 10L).with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isConflict());
    }

    @Test
    void shouldReturnNotFoundWhenFineDoesNotExist() throws Exception {
        when(fineService.waiveFine(999L, "Exception")).thenThrow(new FineNotFoundException(999L));

        mockMvc.perform(
                        put("/fines/{fineId}/waive", 999L)
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "reason": "Exception"
                                        }
                                        """))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldRequireJwtAuthenticationForFineEndpoints() throws Exception {
        mockMvc.perform(get("/fines")).andExpect(status().isUnauthorized());

        mockMvc.perform(put("/fines/{fineId}/pay", 10L)).andExpect(status().isUnauthorized());

        mockMvc.perform(put("/fines/{fineId}/waive", 10L)).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldReturnForbiddenWhenJwtHasNoRoleAuthority() throws Exception {
        mockMvc.perform(get("/fines").with(jwt())).andExpect(status().isForbidden());

        mockMvc.perform(put("/fines/{fineId}/pay", 10L).with(jwt()))
                .andExpect(status().isForbidden());

        verify(fineService, never()).getFines(any(), any(), any());
        verify(fineService, never()).payFine(any());
    }

    @Test
    void shouldRecordPartialPaymentSuccessfully() throws Exception {
        FineResponse partialResponse =
                new FineResponse(
                        10L,
                        1L,
                        2L,
                        5L,
                        new BigDecimal("15.00"),
                        new BigDecimal("5.00"),
                        new BigDecimal("10.00"),
                        FineStatus.UNPAID,
                        LocalDate.of(2026, 9, 1),
                        null,
                        null);

        when(fineService.recordPayment(10L, new BigDecimal("5.00"))).thenReturn(partialResponse);

        mockMvc.perform(
                        post("/fines/{fineId}/payments", 10L)
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "amount": 5.00
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.amount").value(15.00))
                .andExpect(jsonPath("$.amountPaid").value(5.00))
                .andExpect(jsonPath("$.remainingAmount").value(10.00))
                .andExpect(jsonPath("$.status").value("UNPAID"));

        verify(fineService).recordPayment(10L, new BigDecimal("5.00"));
    }

    @Test
    void shouldReturnBadRequestForInvalidOrOverpayingFinePayment() throws Exception {
        mockMvc.perform(
                        post("/fines/{fineId}/payments", 10L)
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "amount": 0.00
                                        }
                                        """))
                .andExpect(status().isBadRequest());

        when(fineService.recordPayment(10L, new BigDecimal("25.00")))
                .thenThrow(new InvalidFinePaymentException("Exceeds remaining balance"));

        mockMvc.perform(
                        post("/fines/{fineId}/payments", 10L)
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "amount": 25.00
                                        }
                                        """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRequireAuthAndRoleForFinePaymentEndpoint() throws Exception {
        mockMvc.perform(
                        post("/fines/{fineId}/payments", 10L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"amount\": 5.00}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(
                        post("/fines/{fineId}/payments", 10L)
                                .with(jwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"amount\": 5.00}"))
                .andExpect(status().isForbidden());

        verify(fineService, never()).recordPayment(any(), any());
    }
}
