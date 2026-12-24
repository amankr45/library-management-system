package com.aman.LibraryManagementSystem.security;

import com.aman.LibraryManagementSystem.config.SecurityConfig;
import com.aman.LibraryManagementSystem.controller.BookController;
import com.aman.LibraryManagementSystem.dto.response.BookPageResponse;
import com.aman.LibraryManagementSystem.entity.User;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.repository.UserRepository;
import com.aman.LibraryManagementSystem.service.BookService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BookController.class)
@Import({SecurityConfig.class, JwtService.class})
class JwtValidationSecurityTest {

    private static final String EXPECTED_ISSUER = "library-management-system";
    private static final String EXPECTED_AUDIENCE = "library-management-api";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private BookService bookService;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    @MockitoBean
    private UserRepository userRepository;

    private User activeUser;

    @BeforeEach
    void setUp() {
        activeUser = new User(
                "Librarian User",
                "librarian@library.test",
                "encoded-password",
                Role.LIBRARIAN
        );
        ReflectionTestUtils.setField(activeUser, "id", 1L);

        BookPageResponse emptyPage = new BookPageResponse(
                List.of(),
                0,
                12,
                0,
                0,
                true,
                true
        );

        when(bookService.getAllBooks(
                eq(null),
                eq(null),
                eq(null),
                any(Pageable.class)
        )).thenReturn(emptyPage);
    }

    @Test
    void shouldAllowValidTokenForEnabledUserAndEmitIssuerAndAudienceClaims() throws Exception {
        when(userRepository.findByEmail(activeUser.getEmail()))
                .thenReturn(Optional.of(activeUser));

        String mintedToken = jwtService.generateToken(activeUser);

        Jwt decoded = jwtDecoder.decode(mintedToken);
        assertThat(decoded.getClaimAsString("iss")).isEqualTo(EXPECTED_ISSUER);
        assertThat(decoded.getAudience()).containsExactly(EXPECTED_AUDIENCE);
        assertThat(decoded.getSubject()).isEqualTo(activeUser.getEmail());

        mockMvc.perform(
                        get("/books")
                                .header("Authorization", "Bearer " + mintedToken)
                )
                .andExpect(status().isOk());
    }

    @Test
    void shouldRejectTokenWhenUserAccountIsDisabled() throws Exception {
        when(userRepository.findByEmail(activeUser.getEmail()))
                .thenReturn(Optional.of(activeUser));

        String mintedToken = jwtService.generateToken(activeUser);
        activeUser.setEnabled(false);

        mockMvc.perform(
                        get("/books")
                                .header("Authorization", "Bearer " + mintedToken)
                )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectTokenWithForeignIssuerAndAudience() throws Exception {
        when(userRepository.findByEmail(activeUser.getEmail()))
                .thenReturn(Optional.of(activeUser));

        String foreignToken = encodeCustomJwt(
                "https://foreign-service.invalid",
                List.of("other-application"),
                activeUser.getEmail()
        );

        mockMvc.perform(
                        get("/books")
                                .header("Authorization", "Bearer " + foreignToken)
                )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectTokenWithMissingIssuerClaim() throws Exception {
        when(userRepository.findByEmail(activeUser.getEmail()))
                .thenReturn(Optional.of(activeUser));

        String tokenWithoutIssuer = encodeCustomJwt(
                null,
                List.of(EXPECTED_AUDIENCE),
                activeUser.getEmail()
        );

        mockMvc.perform(
                        get("/books")
                                .header("Authorization", "Bearer " + tokenWithoutIssuer)
                )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectTokenWithMissingAudienceClaim() throws Exception {
        when(userRepository.findByEmail(activeUser.getEmail()))
                .thenReturn(Optional.of(activeUser));

        String tokenWithoutAudience = encodeCustomJwt(
                EXPECTED_ISSUER,
                null,
                activeUser.getEmail()
        );

        mockMvc.perform(
                        get("/books")
                                .header("Authorization", "Bearer " + tokenWithoutAudience)
                )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectTokenWithWrongAudienceClaim() throws Exception {
        when(userRepository.findByEmail(activeUser.getEmail()))
                .thenReturn(Optional.of(activeUser));

        String tokenWithWrongAudience = encodeCustomJwt(
                EXPECTED_ISSUER,
                List.of("other-application"),
                activeUser.getEmail()
        );

        mockMvc.perform(
                        get("/books")
                                .header("Authorization", "Bearer " + tokenWithWrongAudience)
                )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectTokenWhenSubjectUserDoesNotExist() throws Exception {
        when(userRepository.findByEmail(activeUser.getEmail()))
                .thenReturn(Optional.empty());

        String mintedToken = jwtService.generateToken(activeUser);

        mockMvc.perform(
                        get("/books")
                                .header("Authorization", "Bearer " + mintedToken)
                )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectTokenWithMissingSubjectClaim() throws Exception {
        String tokenWithoutSubject = encodeCustomJwt(
                EXPECTED_ISSUER,
                List.of(EXPECTED_AUDIENCE),
                null
        );

        mockMvc.perform(
                        get("/books")
                                .header("Authorization", "Bearer " + tokenWithoutSubject)
                )
                .andExpect(status().isUnauthorized());
    }

    private String encodeCustomJwt(String issuer, List<String> audience, String subject) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder builder = JwtClaimsSet.builder()
                .issuedAt(now)
                .expiresAt(now.plusSeconds(3600));

        if (issuer != null) {
            builder.issuer(issuer);
        }
        if (audience != null) {
            builder.audience(audience);
        }
        if (subject != null) {
            builder.subject(subject);
        }

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, builder.build())).getTokenValue();
    }
}
