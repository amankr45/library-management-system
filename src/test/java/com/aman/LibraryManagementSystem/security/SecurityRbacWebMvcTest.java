package com.aman.LibraryManagementSystem.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aman.LibraryManagementSystem.config.SecurityConfig;
import com.aman.LibraryManagementSystem.controller.BookController;
import com.aman.LibraryManagementSystem.controller.BookIssueController;
import com.aman.LibraryManagementSystem.controller.MemberController;
import com.aman.LibraryManagementSystem.dto.response.BookIssuePageResponse;
import com.aman.LibraryManagementSystem.dto.response.BookIssueResponse;
import com.aman.LibraryManagementSystem.dto.response.BookPageResponse;
import com.aman.LibraryManagementSystem.dto.response.MemberResponse;
import com.aman.LibraryManagementSystem.dto.response.PageResponse;
import com.aman.LibraryManagementSystem.entity.User;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.repository.UserRepository;
import com.aman.LibraryManagementSystem.service.BookIssueService;
import com.aman.LibraryManagementSystem.service.BookService;
import com.aman.LibraryManagementSystem.service.MemberService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({BookController.class, MemberController.class, BookIssueController.class})
@Import({SecurityConfig.class, JwtService.class})
class SecurityRbacWebMvcTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private JwtService jwtService;

    @Autowired private JwtEncoder jwtEncoder;

    @Autowired private JwtDecoder jwtDecoder;

    @Autowired private JwtAuthenticationConverter jwtAuthenticationConverter;

    @Autowired private BookController bookController;

    @Autowired private MemberController memberController;

    @Autowired private UserAccountStatusService userAccountStatusService;

    @MockitoBean private BookService bookService;

    @MockitoBean private MemberService memberService;

    @MockitoBean private BookIssueService bookIssueService;

    @MockitoBean private CustomUserDetailsService userDetailsService;

    @MockitoBean private UserRepository userRepository;

    @BeforeEach
    void setUpEnabledUsers() {
        userAccountStatusService.evictAll();
        User librarian = createUser(Role.LIBRARIAN);
        User admin = createUser(Role.ADMIN);
        User customUser =
                new User("Custom User", "custom@library.test", "encoded-password", Role.LIBRARIAN);
        when(userRepository.existsByEmailAndEnabledTrue(librarian.getEmail())).thenReturn(true);
        when(userRepository.existsByEmailAndEnabledTrue(admin.getEmail())).thenReturn(true);
        when(userRepository.existsByEmailAndEnabledTrue(customUser.getEmail())).thenReturn(true);
    }

    private User createUser(Role role) {
        User user =
                new User(
                        role.name() + " User",
                        role.name().toLowerCase() + "@library.test",
                        "encoded-password",
                        role);
        ReflectionTestUtils.setField(user, "id", role == Role.ADMIN ? 1L : 2L);
        return user;
    }

    private String encodeCustomRoleToken(String roleClaim) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claimsBuilder =
                JwtClaimsSet.builder()
                        .issuer("library-management-system")
                        .audience(List.of("library-management-api"))
                        .subject("custom@library.test")
                        .issuedAt(now)
                        .expiresAt(now.plusSeconds(3600));

        if (roleClaim != null) {
            claimsBuilder.claim("role", roleClaim);
        }

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder
                .encode(JwtEncoderParameters.from(header, claimsBuilder.build()))
                .getTokenValue();
    }

    @Test
    void shouldMapJwtRoleClaimsToExpectedAuthorities() {
        String librarianToken = jwtService.generateToken(createUser(Role.LIBRARIAN));
        String adminToken = jwtService.generateToken(createUser(Role.ADMIN));
        String missingRoleToken = encodeCustomRoleToken(null);
        String unknownRoleToken = encodeCustomRoleToken("GUEST");

        Jwt librarianJwt = jwtDecoder.decode(librarianToken);
        Jwt adminJwt = jwtDecoder.decode(adminToken);
        Jwt missingRoleJwt = jwtDecoder.decode(missingRoleToken);
        Jwt unknownRoleJwt = jwtDecoder.decode(unknownRoleToken);

        AbstractAuthenticationToken librarianAuth =
                jwtAuthenticationConverter.convert(librarianJwt);
        AbstractAuthenticationToken adminAuth = jwtAuthenticationConverter.convert(adminJwt);
        AbstractAuthenticationToken missingRoleAuth =
                jwtAuthenticationConverter.convert(missingRoleJwt);
        AbstractAuthenticationToken unknownRoleAuth =
                jwtAuthenticationConverter.convert(unknownRoleJwt);

        assertThat(librarianAuth.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .contains("ROLE_LIBRARIAN")
                .doesNotContain("ROLE_ADMIN");
        assertThat(adminAuth.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .contains("ROLE_ADMIN")
                .doesNotContain("ROLE_LIBRARIAN");
        assertThat(missingRoleAuth.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .noneMatch(authority -> authority.startsWith("ROLE_"));
        assertThat(unknownRoleAuth.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .noneMatch(authority -> authority.startsWith("ROLE_"));
    }

    @Test
    void shouldForbidLibrarianFromDeletingBooksAndMembers() throws Exception {
        String librarianToken = jwtService.generateToken(createUser(Role.LIBRARIAN));

        mockMvc.perform(delete("/books/1").header("Authorization", "Bearer " + librarianToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(delete("/members/1").header("Authorization", "Bearer " + librarianToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        verify(bookService, never()).deleteBook(1L);
        verify(memberService, never()).deleteMember(1L);
    }

    @Test
    @WithMockUser(roles = "LIBRARIAN")
    void shouldRejectDirectControllerDeleteCallsForLibrarianViaMethodSecurity() {
        assertThatThrownBy(() -> bookController.deleteBook(1L))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> memberController.deleteMember(1L))
                .isInstanceOf(AccessDeniedException.class);

        verify(bookService, never()).deleteBook(1L);
        verify(memberService, never()).deleteMember(1L);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldAllowDirectControllerDeleteCallsForAdminViaMethodSecurity() {
        doNothing().when(bookService).deleteBook(1L);
        doNothing().when(memberService).deleteMember(1L);

        bookController.deleteBook(1L);
        memberController.deleteMember(1L);

        verify(bookService).deleteBook(1L);
        verify(memberService).deleteMember(1L);
    }

    @Test
    void shouldAllowAdminToDeleteBooksAndMembers() throws Exception {
        String adminToken = jwtService.generateToken(createUser(Role.ADMIN));
        doNothing().when(bookService).deleteBook(1L);
        doNothing().when(memberService).deleteMember(1L);

        mockMvc.perform(delete("/books/1").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/members/1").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        verify(bookService).deleteBook(1L);
        verify(memberService).deleteMember(1L);
    }

    @Test
    void shouldAllowLibrarianAndAdminOnOperationalEndpoints() throws Exception {
        String librarianToken = jwtService.generateToken(createUser(Role.LIBRARIAN));
        String adminToken = jwtService.generateToken(createUser(Role.ADMIN));

        BookPageResponse emptyPage = new BookPageResponse(List.of(), 0, 12, 0, 0, true, true);
        BookIssuePageResponse emptyIssuePage =
                new BookIssuePageResponse(List.of(), 0, 20, 0, 0, true, true);
        when(bookService.getAllBooks(eq(null), eq(null), eq(null), any(Pageable.class)))
                .thenReturn(emptyPage);
        PageResponse<MemberResponse> emptyMemberPage =
                new PageResponse<>(List.of(), 0, 20, 0, 0, true, true);
        PageResponse<BookIssueResponse> emptyBookIssuePage =
                new PageResponse<>(List.of(), 0, 20, 0, 0, true, true);
        when(memberService.getAllMembers(any(Pageable.class))).thenReturn(emptyMemberPage);
        when(bookIssueService.getAllBookIssues(any(Pageable.class))).thenReturn(emptyBookIssuePage);
        when(bookIssueService.getOverdueBookIssues(any(Pageable.class))).thenReturn(emptyIssuePage);

        for (String token : List.of(librarianToken, adminToken)) {
            mockMvc.perform(get("/books").header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/members").header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/book-issues").header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/book-issues/overdue").header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void shouldRejectTokensWithMissingOrUnrecognizedRoleClaims() throws Exception {
        String missingRoleToken = encodeCustomRoleToken(null);
        String unknownRoleToken = encodeCustomRoleToken("SUPERUSER");

        for (String token : List.of(missingRoleToken, unknownRoleToken)) {
            mockMvc.perform(get("/books").header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());

            mockMvc.perform(delete("/books/1").header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());

            mockMvc.perform(delete("/members/1").header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        verify(bookService, never()).deleteBook(1L);
        verify(memberService, never()).deleteMember(1L);
    }
}
