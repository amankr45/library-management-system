package com.aman.LibraryManagementSystem.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aman.LibraryManagementSystem.config.SecurityConfig;
import com.aman.LibraryManagementSystem.dto.request.GoogleLoginRequest;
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
}
