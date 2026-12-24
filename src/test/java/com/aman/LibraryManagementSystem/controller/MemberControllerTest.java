package com.aman.LibraryManagementSystem.controller;

import com.aman.LibraryManagementSystem.dto.request.MemberRequest;
import com.aman.LibraryManagementSystem.dto.response.CursorPageResponse;
import com.aman.LibraryManagementSystem.dto.response.MemberResponse;
import com.aman.LibraryManagementSystem.enums.MemberStatus;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.exception.ResourceInUseException;
import com.aman.LibraryManagementSystem.exception.member.DuplicateMemberException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotFoundException;
import com.aman.LibraryManagementSystem.exception.pagination.InvalidCursorException;
import com.aman.LibraryManagementSystem.exception.pagination.InvalidPaginationParameterException;
import com.aman.LibraryManagementSystem.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.aman.LibraryManagementSystem.config.SecurityConfig;
import com.aman.LibraryManagementSystem.security.CustomUserDetailsService;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import java.util.List;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MemberController.class)
@Import(SecurityConfig.class)
class MemberControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MemberService memberService;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor jwtWithRole(
            Role role
    ) {
        return jwt()
                .jwt(builder -> builder.claim("role", role.name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    private MemberResponse createMemberResponse() {

        return new MemberResponse(
                1L,
                "Aman Kumar",
                "aman@test.com",
                "9876543210",
                MembershipType.STUDENT,
                MemberStatus.ACTIVE
        );
    }

    @Test
    void shouldCreateMemberSuccessfully() throws Exception {

        when(memberService.createMember(any(MemberRequest.class)))
                .thenReturn(createMemberResponse());

        mockMvc.perform(
                        post("/members")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                        {
                          "name": "Aman Kumar",
                          "email": "aman@test.com",
                          "phone": "9876543210",
                          "membershipType": "STUDENT"
                        }
                        """)
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Aman Kumar"))
                .andExpect(jsonPath("$.memberStatus").value("ACTIVE"));

        verify(memberService).createMember(any(MemberRequest.class));
    }

    @Test
    void shouldGetMemberByIdSuccessfully() throws Exception {

        when(memberService.getMemberById(1L))
                .thenReturn(createMemberResponse());

        mockMvc.perform(
                        get("/members/{id}", 1L)
                                .with(jwtWithRole(Role.LIBRARIAN))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.email").value("aman@test.com"));

        verify(memberService).getMemberById(1L);
    }

    @Test
    void shouldGetAllMembersSuccessfully() throws Exception {

        CursorPageResponse<MemberResponse> page = new CursorPageResponse<>(
                List.of(createMemberResponse()),
                1,
                true,
                "bTox"
        );

        when(memberService.getAllMembers(null, null))
                .thenReturn(page);

        mockMvc.perform(get("/members").with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.nextCursor").value("bTox"))
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Aman Kumar"))
                .andExpect(jsonPath("$.content[0].membershipType").value("STUDENT"));

        verify(memberService).getAllMembers(null, null);
    }

    @Test
    void shouldPassCursorAndLimitParametersWhenGettingMembers() throws Exception {

        CursorPageResponse<MemberResponse> page = new CursorPageResponse<>(
                List.of(createMemberResponse()),
                1,
                false,
                null
        );

        when(memberService.getAllMembers("bTox", 10))
                .thenReturn(page);

        mockMvc.perform(
                        get("/members")
                                .param("cursor", "bTox")
                                .param("limit", "10")
                                .with(jwtWithRole(Role.LIBRARIAN))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.hasNext").value(false))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());

        verify(memberService).getAllMembers("bTox", 10);
    }

    @Test
    void shouldReturnBadRequestWhenMemberCursorIsInvalid() throws Exception {

        when(memberService.getAllMembers("bad-cursor", null))
                .thenThrow(new InvalidCursorException("Invalid cursor token."));

        mockMvc.perform(
                        get("/members")
                                .param("cursor", "bad-cursor")
                                .with(jwtWithRole(Role.LIBRARIAN))
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Invalid cursor token."))
                .andExpect(jsonPath("$.path").value("/members"));
    }

    @Test
    void shouldReturnBadRequestWhenMemberLimitIsNonPositive() throws Exception {

        when(memberService.getAllMembers(null, 0))
                .thenThrow(new InvalidPaginationParameterException("Limit must be a positive integer."));

        mockMvc.perform(
                        get("/members")
                                .param("limit", "0")
                                .with(jwtWithRole(Role.LIBRARIAN))
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Limit must be a positive integer."));
    }

    @Test
    void shouldUpdateMemberSuccessfully() throws Exception {

        MemberResponse response = createMemberResponse();
        response.setName("Aman Sharma");

        when(memberService.updateMember(
                org.mockito.ArgumentMatchers.eq(1L),
                any(MemberRequest.class)
        )).thenReturn(response);

        mockMvc.perform(
                        put("/members/{id}", 1L)
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                        {
                          "name": "Aman Sharma",
                          "email": "aman@test.com",
                          "phone": "9876543210",
                          "membershipType": "STUDENT"
                        }
                        """)
                )
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.name")
                                .value("Aman Sharma")
                );

        verify(memberService).updateMember(
                org.mockito.ArgumentMatchers.eq(1L),
                any(MemberRequest.class)
        );
    }

    @Test
    void shouldDeleteMemberSuccessfully() throws Exception {

        doNothing().when(memberService).deleteMember(1L);

        mockMvc.perform(
                        delete("/members/{id}", 1L)
                                .with(jwtWithRole(Role.ADMIN))
                )
                .andExpect(status().isNoContent());

        verify(memberService).deleteMember(1L);
    }

    @Test
    void shouldReturnForbiddenWhenLibrarianDeletesMember() throws Exception {

        mockMvc.perform(
                        delete("/members/{id}", 1L)
                                .with(jwtWithRole(Role.LIBRARIAN))
                )
                .andExpect(status().isForbidden());

        verify(memberService, never()).deleteMember(1L);
    }

    @Test
    void shouldReturnNotFoundWhenMemberDoesNotExist() throws Exception {

        when(memberService.getMemberById(999L))
                .thenThrow(new MemberNotFoundException(999L));

        mockMvc.perform(get("/members/{id}", 999L)
                        .with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(
                        jsonPath("$.message")
                                .value("Member not found with id : 999")
                )
                .andExpect(jsonPath("$.path").value("/members/999"));
    }

    @Test
    void shouldReturnBadRequestForInvalidMemberRequest() throws Exception {

        mockMvc.perform(
                        post("/members")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "name": "A",
                                          "email": "aman@test.com",
                                          "phone": "9876543210",
                                          "membershipType": "STUDENT"
                                        }
                                        """)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(
                        jsonPath("$.fieldErrors.name")
                                .value(
                                        "Name must be between 2 and 100 characters."
                                )
                );
    }

    @Test
    void shouldReturnConflictWhenEmailAlreadyExists() throws Exception {

        when(memberService.createMember(any(MemberRequest.class)))
                .thenThrow(new DuplicateMemberException("aman@test.com"));

        mockMvc.perform(
                        post("/members")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "name": "Aman Kumar",
                                          "email": "aman@test.com",
                                          "phone": "9876543210",
                                          "membershipType": "STUDENT"
                                        }
                                        """)
                )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(
                        jsonPath("$.message")
                                .value(
                                        "Member with 'aman@test.com' already exists."
                                )
                );
    }

    @Test
    void shouldCreateMemberWithInternationalE164PhoneNumber() throws Exception {

        MemberResponse response = new MemberResponse(
                2L,
                "Jane Doe",
                "jane@test.com",
                "+14155552671",
                MembershipType.STUDENT,
                MemberStatus.ACTIVE
        );

        when(memberService.createMember(any(MemberRequest.class)))
                .thenReturn(response);

        mockMvc.perform(
                        post("/members")
                                .with(jwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "name": "Jane Doe",
                                          "email": "jane@test.com",
                                          "phone": "+14155552671",
                                          "membershipType": "STUDENT"
                                        }
                                        """)
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(2))
                .andExpect(jsonPath("$.phone").value("+14155552671"));

        verify(memberService).createMember(any(MemberRequest.class));
    }

    @Test
    void shouldRejectInvalidInternationalPhoneNumber() throws Exception {

        mockMvc.perform(
                        post("/members")
                                .with(jwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "name": "Jane Doe",
                                          "email": "jane@test.com",
                                          "phone": "+0123456789",
                                          "membershipType": "STUDENT"
                                        }
                                        """)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.phone")
                        .value("Phone number must be a valid international phone number (7 to 15 digits, optional leading '+')."));
    }

    @Test
    void shouldReturnBadRequestForMalformedJsonOnMemberCreate() throws Exception {

        mockMvc.perform(
                        post("/members")
                                .with(jwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{ \"name\": ")
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message")
                        .value("Malformed JSON request or invalid field value."))
                .andExpect(jsonPath("$.path").value("/members"));
    }

    @Test
    void shouldReturnConflictWhenDeletingMemberWithIssueRecords() throws Exception {

        doThrow(new ResourceInUseException(
                "Cannot delete member with id 1 because they have existing issue records."
        )).when(memberService).deleteMember(1L);

        mockMvc.perform(
                        delete("/members/{id}", 1L)
                                .with(jwt())
                )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message")
                        .value("Cannot delete member with id 1 because they have existing issue records."))
                .andExpect(jsonPath("$.path").value("/members/1"));
    }

    @Test
    void shouldReturnConflictWithoutLeakingSqlOnMemberDataIntegrityViolation() throws Exception {

        doThrow(new DataIntegrityViolationException(
                "ERROR: update or delete on table \"members\" violates foreign key constraint \"fk_book_issues_member\""
        )).when(memberService).deleteMember(1L);

        mockMvc.perform(
                        delete("/members/{id}", 1L)
                                .with(jwt())
                )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message")
                        .value("Request conflicts with existing data or database constraints."))
                .andExpect(jsonPath("$.message", not(containsString("fk_book_issues_member"))))
                .andExpect(jsonPath("$.path").value("/members/1"));
    }

    @Test
    void shouldReturnInternalServerErrorOnUnexpectedMemberException() throws Exception {

        when(memberService.getMemberById(1L))
                .thenThrow(new RuntimeException("Database connection pool exhausted"));

        mockMvc.perform(
                        get("/members/{id}", 1L)
                                .with(jwt())
                )
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.error").value("Internal Server Error"))
                .andExpect(jsonPath("$.message")
                        .value("An unexpected error occurred. Please try again later."))
                .andExpect(jsonPath("$.message", not(containsString("Database connection pool"))))
                .andExpect(jsonPath("$.path").value("/members/1"));
    }
}