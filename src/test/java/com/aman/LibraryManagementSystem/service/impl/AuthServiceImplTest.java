package com.aman.LibraryManagementSystem.service.impl;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.aman.LibraryManagementSystem.controller.AuthController;
import com.aman.LibraryManagementSystem.dto.request.GoogleLoginRequest;
import com.aman.LibraryManagementSystem.dto.request.LoginRequest;
import com.aman.LibraryManagementSystem.dto.response.AuthResponse;
import com.aman.LibraryManagementSystem.dto.response.GoogleUserResponse;
import com.aman.LibraryManagementSystem.entity.User;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.repository.UserRepository;
import com.aman.LibraryManagementSystem.security.CustomUserDetails;
import com.aman.LibraryManagementSystem.security.CustomUserDetailsService;
import com.aman.LibraryManagementSystem.security.JwtService;
import com.aman.LibraryManagementSystem.service.GoogleAuthService;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock private AuthenticationManager authenticationManager;

    @Mock private UserRepository userRepository;

    @Mock private GoogleAuthService googleAuthService;

    @Mock private JwtService jwtService;

    @Spy private TransactionTemplate transactionTemplate = passthroughTransactionTemplate();

    @InjectMocks private AuthServiceImpl authService;

    private static TransactionTemplate passthroughTransactionTemplate() {
        return new TransactionTemplate() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                return action.doInTransaction(null);
            }
        };
    }

    @Test
    void shouldLoginLinkedGoogleUserSuccessfully() {
        GoogleLoginRequest request = new GoogleLoginRequest();
        request.setToken("valid-google-token");

        GoogleUserResponse googleUser =
                new GoogleUserResponse("google-sub-123", "staff@library.org", "Staff Member");

        User linkedUser =
                new User(
                        "Staff Member",
                        "staff@library.org",
                        null,
                        Role.LIBRARIAN,
                        "google-sub-123");

        when(googleAuthService.verifyGoogleToken("valid-google-token")).thenReturn(googleUser);
        when(userRepository.findByGoogleId("google-sub-123")).thenReturn(Optional.of(linkedUser));
        when(jwtService.generateToken(linkedUser)).thenReturn("jwt-token-123");

        AuthResponse response = authService.googleLogin(request);

        assertNotNull(response);
        assertEquals("jwt-token-123", response.getToken());
        assertEquals("staff@library.org", response.getUser().getEmail());
        assertEquals(Role.LIBRARIAN, response.getUser().getRole());

        verify(userRepository).findByGoogleId("google-sub-123");
        verify(userRepository, never()).findByEmail(anyString());
        verify(userRepository, never()).save(any(User.class));
        verify(jwtService).generateToken(linkedUser);
    }

    @Test
    void shouldRejectUnknownExternalGoogleAccountWithoutProvisioning() {
        GoogleLoginRequest request = new GoogleLoginRequest();
        request.setToken("external-user-token");

        GoogleUserResponse googleUser =
                new GoogleUserResponse(
                        "google-sub-external", "external-user@example.com", "External User");

        when(googleAuthService.verifyGoogleToken("external-user-token")).thenReturn(googleUser);
        when(userRepository.findByGoogleId("google-sub-external")).thenReturn(Optional.empty());

        assertThrows(AccessDeniedException.class, () -> authService.googleLogin(request));

        verify(userRepository).findByGoogleId("google-sub-external");
        verify(userRepository, never()).findByEmail(anyString());
        verify(userRepository, never()).save(any(User.class));
        verifyNoInteractions(jwtService);
    }

    @Test
    void shouldRejectEmailOnlyTakeoverOfUnlinkedLocalAccount() {
        GoogleLoginRequest request = new GoogleLoginRequest();
        request.setToken("takeover-attempt-token");

        GoogleUserResponse googleUser =
                new GoogleUserResponse("attacker-google-sub", "admin@example.com", "Attacker");

        when(googleAuthService.verifyGoogleToken("takeover-attempt-token")).thenReturn(googleUser);
        when(userRepository.findByGoogleId("attacker-google-sub")).thenReturn(Optional.empty());

        assertThrows(AccessDeniedException.class, () -> authService.googleLogin(request));

        verify(userRepository).findByGoogleId("attacker-google-sub");
        verify(userRepository, never()).findByEmail("admin@example.com");
        verify(userRepository, never()).save(any(User.class));
        verifyNoInteractions(jwtService);
    }

    @Test
    void shouldRejectDisabledLinkedGoogleUser() {
        GoogleLoginRequest request = new GoogleLoginRequest();
        request.setToken("disabled-user-token");

        GoogleUserResponse googleUser =
                new GoogleUserResponse(
                        "google-sub-disabled", "disabled@library.org", "Disabled User");

        User disabledUser =
                new User(
                        "Disabled User",
                        "disabled@library.org",
                        null,
                        Role.LIBRARIAN,
                        "google-sub-disabled");
        disabledUser.setEnabled(false);

        when(googleAuthService.verifyGoogleToken("disabled-user-token")).thenReturn(googleUser);
        when(userRepository.findByGoogleId("google-sub-disabled"))
                .thenReturn(Optional.of(disabledUser));

        assertThrows(DisabledException.class, () -> authService.googleLogin(request));

        verify(userRepository, never()).save(any(User.class));
        verifyNoInteractions(jwtService);
    }

    @Test
    void shouldBlockUnverifiedAdminEmailAndUnknownExternalEmailEndToEndThroughAuthController()
            throws Exception {
        GoogleIdTokenVerifier verifier = mock(GoogleIdTokenVerifier.class);
        GoogleAuthServiceImpl realGoogleAuthService = new GoogleAuthServiceImpl(verifier, "");
        AuthServiceImpl realAuthService =
                new AuthServiceImpl(
                        authenticationManager,
                        userRepository,
                        realGoogleAuthService,
                        jwtService,
                        passthroughTransactionTemplate());
        AuthController authController = new AuthController(realAuthService);

        // Check 1: unverified email for existing ADMIN must be rejected
        GoogleIdToken.Payload unverifiedPayload = new GoogleIdToken.Payload();
        unverifiedPayload.setSubject("google-sub-admin");
        unverifiedPayload.setEmail("admin@example.com");
        unverifiedPayload.setEmailVerified(Boolean.FALSE);

        GoogleIdToken unverifiedToken = mock(GoogleIdToken.class);
        when(unverifiedToken.getPayload()).thenReturn(unverifiedPayload);
        when(verifier.verify("unverified-admin-token")).thenReturn(unverifiedToken);

        GoogleLoginRequest unverifiedReq = new GoogleLoginRequest();
        unverifiedReq.setToken("unverified-admin-token");

        assertThrows(
                AuthenticationException.class, () -> authController.googleLogin(unverifiedReq));
        verifyNoInteractions(userRepository, jwtService);

        // Check 2: unknown external email must not be auto-provisioned as LIBRARIAN
        GoogleIdToken.Payload externalPayload = new GoogleIdToken.Payload();
        externalPayload.setSubject("google-sub-external");
        externalPayload.setEmail("external-user@example.com");
        externalPayload.setEmailVerified(Boolean.TRUE);

        GoogleIdToken externalToken = mock(GoogleIdToken.class);
        when(externalToken.getPayload()).thenReturn(externalPayload);
        when(verifier.verify("verified-external-token")).thenReturn(externalToken);
        when(userRepository.findByGoogleId("google-sub-external")).thenReturn(Optional.empty());

        GoogleLoginRequest externalReq = new GoogleLoginRequest();
        externalReq.setToken("verified-external-token");

        assertThrows(AccessDeniedException.class, () -> authController.googleLogin(externalReq));
        verify(userRepository, never()).save(any(User.class));
        verifyNoInteractions(jwtService);
    }

    @Test
    void shouldQueryUserRepositoryOnlyOnceDuringPasswordLogin() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        String encodedPassword = passwordEncoder.encode("secret-pass");

        User existingUser =
                new User("Admin User", "admin@library.test", encodedPassword, Role.ADMIN);
        ReflectionTestUtils.setField(existingUser, "id", 42L);

        when(userRepository.findByEmail("admin@library.test"))
                .thenReturn(Optional.of(existingUser));
        when(jwtService.generateToken(existingUser)).thenReturn("jwt-password-token");

        CustomUserDetailsService userDetailsService = new CustomUserDetailsService(userRepository);
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        ProviderManager providerManager = new ProviderManager(provider);

        AuthServiceImpl realAuthService =
                new AuthServiceImpl(
                        providerManager,
                        userRepository,
                        googleAuthService,
                        jwtService,
                        passthroughTransactionTemplate());

        LoginRequest request = new LoginRequest();
        request.setEmail("admin@library.test");
        request.setPassword("secret-pass");

        AuthResponse response = realAuthService.login(request);

        assertNotNull(response);
        assertEquals("jwt-password-token", response.getToken());
        assertEquals(42L, response.getUser().getId());
        assertEquals("Admin User", response.getUser().getName());
        assertEquals("admin@library.test", response.getUser().getEmail());
        assertEquals(Role.ADMIN, response.getUser().getRole());

        verify(userRepository, times(1)).findByEmail("admin@library.test");
        verify(jwtService).generateToken(existingUser);
    }

    @Test
    void shouldReuseUserFromCustomUserDetailsPrincipalWithoutRequeryingRepository() {
        User existingUser =
                new User("Librarian User", "librarian@library.test", "encoded", Role.LIBRARIAN);
        ReflectionTestUtils.setField(existingUser, "id", 7L);

        CustomUserDetails principal = new CustomUserDetails(existingUser);
        Authentication authentication =
                UsernamePasswordAuthenticationToken.authenticated(
                        principal, null, principal.getAuthorities());

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(authentication);
        when(jwtService.generateToken(existingUser)).thenReturn("jwt-reused-token");

        LoginRequest request = new LoginRequest();
        request.setEmail("librarian@library.test");
        request.setPassword("password");

        AuthResponse response = authService.login(request);

        assertNotNull(response);
        assertEquals("jwt-reused-token", response.getToken());
        assertEquals(7L, response.getUser().getId());
        assertEquals("Librarian User", response.getUser().getName());
        assertEquals("librarian@library.test", response.getUser().getEmail());
        assertEquals(Role.LIBRARIAN, response.getUser().getRole());

        verifyNoInteractions(userRepository);
        verify(jwtService).generateToken(existingUser);
    }
}
