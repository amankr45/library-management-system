package com.aman.LibraryManagementSystem.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aman.LibraryManagementSystem.config.SecurityConfig;
import com.aman.LibraryManagementSystem.dto.request.GoogleLoginRequest;
import com.aman.LibraryManagementSystem.dto.request.LoginRequest;
import com.aman.LibraryManagementSystem.dto.request.LogoutRequest;
import com.aman.LibraryManagementSystem.dto.request.RefreshTokenRequest;
import com.aman.LibraryManagementSystem.dto.response.AuthResponse;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.security.CustomUserDetailsService;
import com.aman.LibraryManagementSystem.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class AuthControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private AuthService authService;

    @MockitoBean private CustomUserDetailsService userDetailsService;

    @Test
    void shouldReturnOkWhenGoogleLoginSucceeds() throws Exception {
        AuthResponse response =
                new AuthResponse(
                        "jwt-token-123",
                        new AuthResponse.UserResponse(
                                1L, "Staff Member", "staff@library.org", Role.LIBRARIAN));

        when(authService.googleLogin(any(GoogleLoginRequest.class))).thenReturn(response);

        mockMvc.perform(
                        post("/api/auth/google")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "token": "valid-google-token"
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("jwt-token-123"))
                .andExpect(jsonPath("$.user.email").value("staff@library.org"))
                .andExpect(jsonPath("$.user.role").value("LIBRARIAN"));
    }

    @Test
    void shouldReturnUnauthorizedWhenGoogleTokenIsUnverifiedOrInvalid() throws Exception {
        when(authService.googleLogin(any(GoogleLoginRequest.class)))
                .thenThrow(
                        new BadCredentialsException(
                                "Google account email address is not verified."));

        mockMvc.perform(
                        post("/api/auth/google")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "token": "unverified-token"
                                        }
                                        """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(
                        jsonPath("$.message")
                                .value("Google account email address is not verified."))
                .andExpect(jsonPath("$.path").value("/api/auth/google"));
    }

    @Test
    void shouldReturnForbiddenWhenGoogleAccountIsNotLinkedOrAuthorized() throws Exception {
        when(authService.googleLogin(any(GoogleLoginRequest.class)))
                .thenThrow(
                        new AccessDeniedException(
                                "Google account is not linked to an authorized user."));

        mockMvc.perform(
                        post("/api/auth/google")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "token": "unknown-user-token"
                                        }
                                        """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(
                        jsonPath("$.message")
                                .value("Google account is not linked to an authorized user."))
                .andExpect(jsonPath("$.path").value("/api/auth/google"));
    }

    @Test
    void shouldReturnForbiddenWhenUserAccountIsDisabled() throws Exception {
        when(authService.googleLogin(any(GoogleLoginRequest.class)))
                .thenThrow(new DisabledException("User account is disabled."));

        mockMvc.perform(
                        post("/api/auth/google")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "token": "disabled-user-token"
                                        }
                                        """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("User account is disabled."))
                .andExpect(jsonPath("$.path").value("/api/auth/google"));
    }

    @Test
    void shouldReturnBadRequestWhenGoogleTokenIsBlank() throws Exception {
        mockMvc.perform(
                        post("/api/auth/google")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "token": ""
                                        }
                                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.token").value("Google ID token is required"));
    }

    @Test
    void shouldReturnTokenRefreshTokenAndExpiresInOnLogin() throws Exception {
        AuthResponse response =
                new AuthResponse(
                        "access-jwt-1",
                        "refresh-token-1",
                        900L,
                        new AuthResponse.UserResponse(
                                1L, "Staff Member", "staff@library.org", Role.LIBRARIAN));

        when(authService.login(any(LoginRequest.class))).thenReturn(response);

        mockMvc.perform(
                        post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "email": "staff@library.org",
                                          "password": "password123"
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("access-jwt-1"))
                .andExpect(jsonPath("$.refreshToken").value("refresh-token-1"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.user.email").value("staff@library.org"));
    }

    @Test
    void shouldReturnRotatedTokensWhenRefreshSucceeds() throws Exception {
        AuthResponse response =
                new AuthResponse(
                        "access-jwt-2",
                        "refresh-token-2",
                        900L,
                        new AuthResponse.UserResponse(
                                1L, "Staff Member", "staff@library.org", Role.LIBRARIAN));

        when(authService.refresh(any(RefreshTokenRequest.class))).thenReturn(response);

        mockMvc.perform(
                        post("/api/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "refreshToken": "refresh-token-1"
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("access-jwt-2"))
                .andExpect(jsonPath("$.refreshToken").value("refresh-token-2"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.user.email").value("staff@library.org"));
    }

    @Test
    void shouldReturnUnauthorizedWhenRefreshTokenIsRevokedOrInvalid() throws Exception {
        when(authService.refresh(any(RefreshTokenRequest.class)))
                .thenThrow(new BadCredentialsException("Refresh token has been revoked."));

        mockMvc.perform(
                        post("/api/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "refreshToken": "revoked-token"
                                        }
                                        """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Refresh token has been revoked."))
                .andExpect(jsonPath("$.path").value("/api/auth/refresh"));
    }

    @Test
    void shouldReturnBadRequestWhenRefreshTokenIsBlank() throws Exception {
        mockMvc.perform(
                        post("/api/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "refreshToken": ""
                                        }
                                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(
                        jsonPath("$.fieldErrors.refreshToken").value("Refresh token is required"));
    }

    @Test
    void shouldReturnNoContentWhenLogoutSucceeds() throws Exception {
        doNothing().when(authService).logout(any(LogoutRequest.class));

        mockMvc.perform(
                        post("/api/auth/logout")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "refreshToken": "active-or-revoked-token"
                                        }
                                        """))
                .andExpect(status().isNoContent());

        verify(authService).logout(any(LogoutRequest.class));
    }

    @Test
    void shouldReturnBadRequestWhenLogoutRefreshTokenIsBlank() throws Exception {
        mockMvc.perform(
                        post("/api/auth/logout")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "refreshToken": "  "
                                        }
                                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(
                        jsonPath("$.fieldErrors.refreshToken").value("Refresh token is required"));
    }

    @Test
    void shouldDenyUnlistedAuthPaths() throws Exception {
        mockMvc.perform(post("/api/auth/other")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/login")).andExpect(status().isUnauthorized());
    }
}
