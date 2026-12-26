package com.aman.LibraryManagementSystem.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aman.LibraryManagementSystem.TestcontainersConfiguration;
import com.aman.LibraryManagementSystem.dto.response.GoogleUserResponse;
import com.aman.LibraryManagementSystem.entity.RefreshToken;
import com.aman.LibraryManagementSystem.entity.User;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.repository.RefreshTokenRepository;
import com.aman.LibraryManagementSystem.repository.UserRepository;
import com.aman.LibraryManagementSystem.security.RefreshTokenHasher;
import com.aman.LibraryManagementSystem.service.GoogleAuthService;
import com.aman.LibraryManagementSystem.service.RefreshTokenCleanupScheduler;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthRefreshAndLogoutIntegrationTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private UserRepository userRepository;

    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @Autowired private PasswordEncoder passwordEncoder;

    @Autowired private RefreshTokenCleanupScheduler cleanupScheduler;

    @MockitoBean private GoogleAuthService googleAuthService;

    private User staffUser;

    @BeforeEach
    void setUp() {
        refreshTokenRepository.deleteAll();
        userRepository.deleteAll();

        staffUser =
                userRepository.save(
                        new User(
                                "Circulation Desk",
                                "circulation@library.org",
                                passwordEncoder.encode("StrongPass123!"),
                                Role.LIBRARIAN,
                                "google-sub-circulation"));
    }

    @AfterEach
    void tearDown() {
        refreshTokenRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void shouldLoginRotateRefreshTokenDetectReplayAndAllowIdempotentLogout() throws Exception {
        // 1. Login via email/password
        MvcResult loginResult =
                mockMvc.perform(
                                post("/api/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "email": "circulation@library.org",
                                                  "password": "StrongPass123!"
                                                }
                                                """))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.token").isNotEmpty())
                        .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                        .andExpect(jsonPath("$.expiresIn").value(900))
                        .andExpect(jsonPath("$.user.email").value("circulation@library.org"))
                        .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String accessToken1 = loginJson.get("token").asText();
        String refreshToken1 = loginJson.get("refreshToken").asText();

        // Verify DB stores only SHA-256 hash, never plaintext
        List<RefreshToken> storedAfterLogin = refreshTokenRepository.findAll();
        assertThat(storedAfterLogin).hasSize(1);
        assertThat(storedAfterLogin.get(0).getTokenHash())
                .isEqualTo(RefreshTokenHasher.sha256Hex(refreshToken1))
                .isNotEqualTo(refreshToken1);

        // 2. Refresh token rotates token pair and invalidates refreshToken1
        MvcResult refreshResult =
                mockMvc.perform(
                                post("/api/auth/refresh")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "refreshToken": "%s"
                                                }
                                                """
                                                        .formatted(refreshToken1)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.token").isNotEmpty())
                        .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                        .andExpect(jsonPath("$.expiresIn").value(900))
                        .andExpect(jsonPath("$.user.email").value("circulation@library.org"))
                        .andReturn();

        JsonNode refreshJson =
                objectMapper.readTree(refreshResult.getResponse().getContentAsString());
        String accessToken2 = refreshJson.get("token").asText();
        String refreshToken2 = refreshJson.get("refreshToken").asText();

        assertThat(accessToken2).isNotEqualTo(accessToken1);
        assertThat(refreshToken2).isNotEqualTo(refreshToken1);

        // Verify new access token works on protected endpoint
        mockMvc.perform(get("/books").header("Authorization", "Bearer " + accessToken2))
                .andExpect(status().isOk());

        // 3. Replay old rotated refreshToken1 -> HTTP 401 AND revokes entire family
        mockMvc.perform(
                        post("/api/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "refreshToken": "%s"
                                        }
                                        """
                                                .formatted(refreshToken1)))
                .andExpect(status().isUnauthorized());

        // 4. Subsequent refresh using refreshToken2 also fails with HTTP 401
        mockMvc.perform(
                        post("/api/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "refreshToken": "%s"
                                        }
                                        """
                                                .formatted(refreshToken2)))
                .andExpect(status().isUnauthorized());

        // 5. Google login also issues refreshToken and expiresIn
        when(googleAuthService.verifyGoogleToken("valid-google-id-token"))
                .thenReturn(
                        new GoogleUserResponse(
                                "google-sub-circulation",
                                "circulation@library.org",
                                "Circulation Desk"));

        MvcResult googleResult =
                mockMvc.perform(
                                post("/api/auth/google")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "token": "valid-google-id-token"
                                                }
                                                """))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.token").isNotEmpty())
                        .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                        .andExpect(jsonPath("$.expiresIn").value(900))
                        .andReturn();

        String googleRefreshToken =
                objectMapper
                        .readTree(googleResult.getResponse().getContentAsString())
                        .get("refreshToken")
                        .asText();

        // 6. Logout revokes family and returns 204; repeating logout still returns 204
        mockMvc.perform(
                        post("/api/auth/logout")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "refreshToken": "%s"
                                        }
                                        """
                                                .formatted(googleRefreshToken)))
                .andExpect(status().isNoContent());

        mockMvc.perform(
                        post("/api/auth/logout")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "refreshToken": "%s"
                                        }
                                        """
                                                .formatted(googleRefreshToken)))
                .andExpect(status().isNoContent());

        // Refresh after logout fails with 401
        mockMvc.perform(
                        post("/api/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "refreshToken": "%s"
                                        }
                                        """
                                                .formatted(googleRefreshToken)))
                .andExpect(status().isUnauthorized());

        // Cleanup runs cleanly without error
        assertThat(cleanupScheduler.cleanupExpiredAndRevokedTokens()).isGreaterThanOrEqualTo(0);
    }

    @Test
    void shouldRejectRefreshWithUnauthorizedWhenUserIsDisabled() throws Exception {
        MvcResult loginResult =
                mockMvc.perform(
                                post("/api/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "email": "circulation@library.org",
                                                  "password": "StrongPass123!"
                                                }
                                                """))
                        .andExpect(status().isOk())
                        .andReturn();

        String refreshToken =
                objectMapper
                        .readTree(loginResult.getResponse().getContentAsString())
                        .get("refreshToken")
                        .asText();

        staffUser.setEnabled(false);
        userRepository.save(staffUser);

        mockMvc.perform(
                        post("/api/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "refreshToken": "%s"
                                        }
                                        """
                                                .formatted(refreshToken)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldDenyUnlistedAuthEndpoints() throws Exception {
        mockMvc.perform(post("/api/auth/unknown")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/login")).andExpect(status().isUnauthorized());
    }
}
