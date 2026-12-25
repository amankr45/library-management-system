package com.aman.LibraryManagementSystem.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aman.LibraryManagementSystem.config.SecurityConfig;
import com.aman.LibraryManagementSystem.dto.request.MemberRequest;
import com.aman.LibraryManagementSystem.dto.response.CursorPageResponse;
import com.aman.LibraryManagementSystem.dto.response.MemberResponse;
import com.aman.LibraryManagementSystem.dto.response.PageResponse;
import com.aman.LibraryManagementSystem.enums.MemberStatus;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.exception.ResourceInUseException;
import com.aman.LibraryManagementSystem.exception.member.DuplicateMemberException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotFoundException;
import com.aman.LibraryManagementSystem.exception.pagination.InvalidCursorException;
import com.aman.LibraryManagementSystem.exception.pagination.InvalidPaginationParameterException;
import com.aman.LibraryManagementSystem.security.CustomUserDetailsService;
import com.aman.LibraryManagementSystem.service.MemberService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(MemberController.class)
@Import(SecurityConfig.class)
class MemberControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private MemberService memberService;

    @MockitoBean private CustomUserDetailsService userDetailsService;

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor jwtWithRole(Role role) {
        return jwt().jwt(builder -> builder.claim("role", role.name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    private MemberResponse createMemberResponse() {

        return new MemberResponse(
                1L,
                "Aman Kumar",
                "aman@test.com",
                "9876543210",
                MembershipType.STUDENT,
                MemberStatus.ACTIVE);
    }

    @Test
    void shouldCreateMemberSuccessfully() throws Exception {

        when(memberService.createMember(any(MemberRequest.class)))
                .thenReturn(createMemberResponse());

        mockMvc.perform(
                        post("/members")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                        {
                          "name": "Aman Kumar",
                          "email": "aman@test.com",
                          "phone": "9876543210",
                          "membershipType": "STUDENT"
                        }
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Aman Kumar"))
                .andExpect(jsonPath("$.memberStatus").value("ACTIVE"));

        verify(memberService).createMember(any(MemberRequest.class));
    }

    @Test
    void shouldGetMemberByIdSuccessfully() throws Exception {

        when(memberService.getMemberById(1L)).thenReturn(createMemberResponse());

        mockMvc.perform(get("/members/{id}", 1L).with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.email").value("aman@test.com"));

        verify(memberService).getMemberById(1L);
    }

    @Test
    void shouldGetAllMembersSuccessfully() throws Exception {

        PageResponse<MemberResponse> pageResponse =
                new PageResponse<>(List.of(createMemberResponse()), 0, 20, 1, 1, true, true);

        when(memberService.getAllMembers(eq(null), eq(null), eq(null), any(Pageable.class)))
                .thenReturn(pageResponse);

        mockMvc.perform(get("/members").with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Aman Kumar"))
                .andExpect(jsonPath("$.content[0].membershipType").value("STUDENT"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(true));

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(memberService).getAllMembers(eq(null), eq(null), eq(null), pageableCaptor.capture());

        Pageable captured = pageableCaptor.getValue();
        assertThat(captured.getPageNumber()).isEqualTo(0);
        assertThat(captured.getPageSize()).isEqualTo(20);
        assertThat(captured.getSort().getOrderFor("id")).isNotNull();
        assertThat(captured.getSort().getOrderFor("id").getDirection())
                .isEqualTo(Sort.Direction.ASC);
    }

    @Test
    void shouldSearchMembersSuccessfully() throws Exception {
        PageResponse<MemberResponse> pageResponse =
                new PageResponse<>(List.of(createMemberResponse()), 0, 20, 1, 1, true, true);

        when(memberService.getAllMembers(eq("aman"), eq(null), eq(null), any(Pageable.class)))
                .thenReturn(pageResponse);

        mockMvc.perform(get("/members").with(jwtWithRole(Role.LIBRARIAN)).param("search", "aman"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Aman Kumar"))
                .andExpect(jsonPath("$.totalElements").value(1));

        verify(memberService).getAllMembers(eq("aman"), eq(null), eq(null), any(Pageable.class));
    }

    @Test
    void shouldFilterMembersByStatusSuccessfully() throws Exception {
        PageResponse<MemberResponse> pageResponse =
                new PageResponse<>(List.of(createMemberResponse()), 0, 20, 1, 1, true, true);

        when(memberService.getAllMembers(
                        eq(null), eq(MemberStatus.ACTIVE), eq(null), any(Pageable.class)))
                .thenReturn(pageResponse);

        mockMvc.perform(get("/members").with(jwtWithRole(Role.LIBRARIAN)).param("status", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].memberStatus").value("ACTIVE"));

        verify(memberService)
                .getAllMembers(eq(null), eq(MemberStatus.ACTIVE), eq(null), any(Pageable.class));
    }

    @Test
    void shouldFilterMembersByMembershipTypeSuccessfully() throws Exception {
        PageResponse<MemberResponse> pageResponse =
                new PageResponse<>(List.of(createMemberResponse()), 0, 20, 1, 1, true, true);

        when(memberService.getAllMembers(
                        eq(null), eq(null), eq(MembershipType.STUDENT), any(Pageable.class)))
                .thenReturn(pageResponse);

        mockMvc.perform(
                        get("/members")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .param("membershipType", "STUDENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].membershipType").value("STUDENT"));

        verify(memberService)
                .getAllMembers(eq(null), eq(null), eq(MembershipType.STUDENT), any(Pageable.class));
    }

    @Test
    void shouldFilterMembersBySearchStatusAndMembershipType() throws Exception {
        PageResponse<MemberResponse> pageResponse =
                new PageResponse<>(List.of(createMemberResponse()), 0, 10, 1, 1, true, true);

        when(memberService.getAllMembers(
                        eq("aman"),
                        eq(MemberStatus.ACTIVE),
                        eq(MembershipType.STUDENT),
                        any(Pageable.class)))
                .thenReturn(pageResponse);

        mockMvc.perform(
                        get("/members")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .param("search", "aman")
                                .param("status", "ACTIVE")
                                .param("membershipType", "STUDENT")
                                .param("page", "0")
                                .param("size", "10")
                                .param("sort", "name,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Aman Kumar"))
                .andExpect(jsonPath("$.content[0].memberStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.content[0].membershipType").value("STUDENT"));

        verify(memberService)
                .getAllMembers(
                        eq("aman"),
                        eq(MemberStatus.ACTIVE),
                        eq(MembershipType.STUDENT),
                        any(Pageable.class));
    }

    @Test
    void shouldReturnBadRequestForInvalidStatusQueryParameter() throws Exception {
        mockMvc.perform(
                        get("/members")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .param("status", "INVALID_STATUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(
                        jsonPath(
                                "$.message",
                                containsString(
                                        "Invalid value 'INVALID_STATUS' for parameter 'status'")))
                .andExpect(jsonPath("$.message", containsString("ACTIVE")))
                .andExpect(jsonPath("$.path").value("/members"));
    }

    @Test
    void shouldReturnBadRequestForInvalidMembershipTypeQueryParameter() throws Exception {
        mockMvc.perform(
                        get("/members")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .param("membershipType", "INVALID_TYPE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(
                        jsonPath(
                                "$.message",
                                containsString(
                                        "Invalid value 'INVALID_TYPE' for parameter"
                                                + " 'membershipType'")))
                .andExpect(jsonPath("$.message", containsString("STUDENT")))
                .andExpect(jsonPath("$.path").value("/members"));
    }

    @Test
    void shouldClampOversizedPageRequestToMaxPageSize() throws Exception {

        PageResponse<MemberResponse> pageResponse =
                new PageResponse<>(List.of(createMemberResponse()), 0, 100, 1, 1, true, true);

        when(memberService.getAllMembers(eq(null), eq(null), eq(null), any(Pageable.class)))
                .thenReturn(pageResponse);

        mockMvc.perform(
                        get("/members")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .param("page", "0")
                                .param("size", "10000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(memberService).getAllMembers(eq(null), eq(null), eq(null), pageableCaptor.capture());

        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(100);
    }

    @Test
    void shouldGetAllMembersByCursorAndLimitSuccessfully() throws Exception {
        CursorPageResponse<MemberResponse> cursorPage =
                new CursorPageResponse<>(List.of(createMemberResponse()), 1, true, "bTox");

        when(memberService.getAllMembers("bTow", 10)).thenReturn(cursorPage);

        mockMvc.perform(
                        get("/members")
                                .param("cursor", "bTow")
                                .param("limit", "10")
                                .with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.nextCursor").value("bTox"));

        verify(memberService).getAllMembers("bTow", 10);
    }

    @Test
    void shouldReturnBadRequestWhenMemberCursorIsInvalid() throws Exception {
        when(memberService.getAllMembers("invalid!", null))
                .thenThrow(new InvalidCursorException("Invalid cursor token."));

        mockMvc.perform(
                        get("/members")
                                .param("cursor", "invalid!")
                                .with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid cursor token."));
    }

    @Test
    void shouldReturnBadRequestWhenMemberLimitIsInvalid() throws Exception {
        when(memberService.getAllMembers(null, 0))
                .thenThrow(
                        new InvalidPaginationParameterException(
                                "Limit must be a positive integer."));

        mockMvc.perform(get("/members").param("limit", "0").with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Limit must be a positive integer."));
    }

    @Test
    void shouldUpdateMemberSuccessfully() throws Exception {

        MemberResponse response = createMemberResponse();
        response.setName("Aman Sharma");

        when(memberService.updateMember(
                        org.mockito.ArgumentMatchers.eq(1L), any(MemberRequest.class)))
                .thenReturn(response);

        mockMvc.perform(
                        put("/members/{id}", 1L)
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                        {
                          "name": "Aman Sharma",
                          "email": "aman@test.com",
                          "phone": "9876543210",
                          "membershipType": "STUDENT"
                        }
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Aman Sharma"));

        verify(memberService)
                .updateMember(org.mockito.ArgumentMatchers.eq(1L), any(MemberRequest.class));
    }

    @Test
    void shouldDeleteMemberSuccessfully() throws Exception {

        doNothing().when(memberService).deleteMember(1L);

        mockMvc.perform(delete("/members/{id}", 1L).with(jwtWithRole(Role.ADMIN)))
                .andExpect(status().isNoContent());

        verify(memberService).deleteMember(1L);
    }

    @Test
    void shouldReturnForbiddenWhenLibrarianDeletesMember() throws Exception {

        mockMvc.perform(delete("/members/{id}", 1L).with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isForbidden());

        verify(memberService, never()).deleteMember(1L);
    }

    @Test
    void shouldReturnNotFoundWhenMemberDoesNotExist() throws Exception {

        when(memberService.getMemberById(999L)).thenThrow(new MemberNotFoundException(999L));

        mockMvc.perform(get("/members/{id}", 999L).with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Member not found with id : 999"))
                .andExpect(jsonPath("$.path").value("/members/999"));
    }

    @Test
    void shouldReturnBadRequestForInvalidMemberRequest() throws Exception {

        mockMvc.perform(
                        post("/members")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "A",
                                          "email": "aman@test.com",
                                          "phone": "9876543210",
                                          "membershipType": "STUDENT"
                                        }
                                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(
                        jsonPath("$.fieldErrors.name")
                                .value("Name must be between 2 and 100 characters."));
    }

    @Test
    void shouldReturnConflictWhenEmailAlreadyExists() throws Exception {

        when(memberService.createMember(any(MemberRequest.class)))
                .thenThrow(new DuplicateMemberException("aman@test.com"));

        mockMvc.perform(
                        post("/members")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "Aman Kumar",
                                          "email": "aman@test.com",
                                          "phone": "9876543210",
                                          "membershipType": "STUDENT"
                                        }
                                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(
                        jsonPath("$.message").value("Member with 'aman@test.com' already exists."));
    }

    @Test
    void shouldCreateMemberWithInternationalE164PhoneNumber() throws Exception {

        MemberResponse response =
                new MemberResponse(
                        2L,
                        "Jane Doe",
                        "jane@test.com",
                        "+14155552671",
                        MembershipType.STUDENT,
                        MemberStatus.ACTIVE);

        when(memberService.createMember(any(MemberRequest.class))).thenReturn(response);

        mockMvc.perform(
                        post("/members")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "Jane Doe",
                                          "email": "jane@test.com",
                                          "phone": "+14155552671",
                                          "membershipType": "STUDENT"
                                        }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(2))
                .andExpect(jsonPath("$.phone").value("+14155552671"));

        verify(memberService).createMember(any(MemberRequest.class));
    }

    @Test
    void shouldRejectInvalidInternationalPhoneNumber() throws Exception {

        mockMvc.perform(
                        post("/members")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "Jane Doe",
                                          "email": "jane@test.com",
                                          "phone": "+0123456789",
                                          "membershipType": "STUDENT"
                                        }
                                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(
                        jsonPath("$.fieldErrors.phone")
                                .value(
                                        "Phone number must be a valid international phone number"
                                                + " (7 to 15 digits, optional leading '+')."));
    }

    @Test
    void shouldReturnBadRequestForMalformedJsonOnMemberCreate() throws Exception {

        mockMvc.perform(
                        post("/members")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{ \"name\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(
                        jsonPath("$.message")
                                .value("Malformed JSON request or invalid field value."))
                .andExpect(jsonPath("$.path").value("/members"));
    }

    @Test
    void shouldReturnConflictWhenDeletingMemberWithIssueRecords() throws Exception {

        doThrow(
                        new ResourceInUseException(
                                "Cannot delete member with id 1 because they have existing issue records."))
                .when(memberService)
                .deleteMember(1L);

        mockMvc.perform(delete("/members/{id}", 1L).with(jwtWithRole(Role.ADMIN)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(
                        jsonPath("$.message")
                                .value(
                                        "Cannot delete member with id 1 because they have existing issue records."))
                .andExpect(jsonPath("$.path").value("/members/1"));
    }

    @Test
    void shouldReturnConflictWithoutLeakingSqlOnMemberDataIntegrityViolation() throws Exception {

        doThrow(
                        new DataIntegrityViolationException(
                                "ERROR: update or delete on table \"members\" violates"
                                        + " foreign key constraint \"fk_book_issues_member\""))
                .when(memberService)
                .deleteMember(1L);

        mockMvc.perform(delete("/members/{id}", 1L).with(jwtWithRole(Role.ADMIN)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(
                        jsonPath("$.message")
                                .value(
                                        "Request conflicts with existing data or database constraints."))
                .andExpect(jsonPath("$.message", not(containsString("fk_book_issues_member"))))
                .andExpect(jsonPath("$.path").value("/members/1"));
    }

    @Test
    void shouldReturnInternalServerErrorOnUnexpectedMemberException() throws Exception {

        when(memberService.getMemberById(1L))
                .thenThrow(new RuntimeException("Database connection pool exhausted"));

        mockMvc.perform(get("/members/{id}", 1L).with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.error").value("Internal Server Error"))
                .andExpect(
                        jsonPath("$.message")
                                .value("An unexpected error occurred. Please try again later."))
                .andExpect(jsonPath("$.message", not(containsString("Database connection pool"))))
                .andExpect(jsonPath("$.path").value("/members/1"));
    }
}
