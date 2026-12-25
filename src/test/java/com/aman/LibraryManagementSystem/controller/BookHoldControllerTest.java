package com.aman.LibraryManagementSystem.controller;

import static org.mockito.ArgumentMatchers.any;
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
import com.aman.LibraryManagementSystem.dto.request.CreateHoldRequest;
import com.aman.LibraryManagementSystem.dto.response.BookHoldResponse;
import com.aman.LibraryManagementSystem.enums.HoldStatus;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.exception.hold.BookHoldNotFoundException;
import com.aman.LibraryManagementSystem.exception.hold.DuplicateHoldException;
import com.aman.LibraryManagementSystem.exception.hold.HoldLimitExceededException;
import com.aman.LibraryManagementSystem.security.CustomUserDetailsService;
import com.aman.LibraryManagementSystem.service.BookHoldService;
import java.time.Instant;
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

@WebMvcTest(BookHoldController.class)
@Import(SecurityConfig.class)
class BookHoldControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private BookHoldService bookHoldService;

    @MockitoBean private CustomUserDetailsService userDetailsService;

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor jwtWithRole(Role role) {
        return jwt().jwt(builder -> builder.claim("role", role.name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Test
    void shouldCreateHoldSuccessfully() throws Exception {
        BookHoldResponse response =
                new BookHoldResponse(
                        1L,
                        10L,
                        "Clean Code",
                        null,
                        null,
                        20L,
                        "Alice",
                        HoldStatus.QUEUED,
                        1,
                        Instant.parse("2026-08-20T12:00:00Z"),
                        null,
                        null,
                        null,
                        null);

        when(bookHoldService.createHold(any(CreateHoldRequest.class))).thenReturn(response);

        mockMvc.perform(
                        post("/holds")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"bookId\": 10, \"memberId\": 20}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.queuePosition").value(1));
    }

    @Test
    void shouldReturnBadRequestWhenCreateHoldPayloadMissingFields() throws Exception {
        mockMvc.perform(
                        post("/holds")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.bookId").exists())
                .andExpect(jsonPath("$.fieldErrors.memberId").exists());
    }

    @Test
    void shouldReturnConflictOnDuplicateHoldOrHoldLimitExceeded() throws Exception {
        when(bookHoldService.createHold(any(CreateHoldRequest.class)))
                .thenThrow(new DuplicateHoldException("Duplicate hold"));

        mockMvc.perform(
                        post("/holds")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"bookId\": 10, \"memberId\": 20}"))
                .andExpect(status().isConflict());

        when(bookHoldService.createHold(any(CreateHoldRequest.class)))
                .thenThrow(new HoldLimitExceededException("Limit reached"));

        mockMvc.perform(
                        post("/holds")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"bookId\": 10, \"memberId\": 20}"))
                .andExpect(status().isConflict());
    }

    @Test
    void shouldListHoldsByBookAndMemberAndId() throws Exception {
        BookHoldResponse response =
                new BookHoldResponse(
                        1L,
                        10L,
                        "Clean Code",
                        null,
                        null,
                        20L,
                        "Alice",
                        HoldStatus.QUEUED,
                        1,
                        Instant.parse("2026-08-20T12:00:00Z"),
                        null,
                        null,
                        null,
                        null);

        when(bookHoldService.getHolds(10L, null, HoldStatus.QUEUED)).thenReturn(List.of(response));
        when(bookHoldService.getHoldsByBook(10L, null)).thenReturn(List.of(response));
        when(bookHoldService.getHoldsByMember(20L, null)).thenReturn(List.of(response));
        when(bookHoldService.getHoldById(1L)).thenReturn(response);

        mockMvc.perform(
                        get("/holds")
                                .param("bookId", "10")
                                .param("status", "QUEUED")
                                .with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].queuePosition").value(1));

        mockMvc.perform(get("/holds/book/10").with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].bookId").value(10));

        mockMvc.perform(get("/holds/member/20").with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].memberId").value(20));

        mockMvc.perform(get("/holds/1").with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void shouldCancelHoldSuccessfully() throws Exception {
        BookHoldResponse response =
                new BookHoldResponse(
                        1L,
                        10L,
                        "Clean Code",
                        null,
                        null,
                        20L,
                        "Alice",
                        HoldStatus.CANCELLED,
                        null,
                        Instant.parse("2026-08-20T12:00:00Z"),
                        null,
                        null,
                        null,
                        Instant.parse("2026-08-20T13:00:00Z"));

        when(bookHoldService.cancelHold(1L)).thenReturn(response);

        mockMvc.perform(put("/holds/1/cancel").with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void shouldReturnNotFoundWhenHoldDoesNotExist() throws Exception {
        when(bookHoldService.getHoldById(999L)).thenThrow(new BookHoldNotFoundException(999L));

        mockMvc.perform(get("/holds/999").with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldEnforceAuthAndRoles() throws Exception {
        mockMvc.perform(get("/holds")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/holds").with(jwt())).andExpect(status().isForbidden());
        verify(bookHoldService, never()).getHolds(any(), any(), any());
    }
}
