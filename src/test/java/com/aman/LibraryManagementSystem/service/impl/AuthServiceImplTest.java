package com.aman.LibraryManagementSystem.service.impl;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.aman.LibraryManagementSystem.controller.AuthController;
import com.aman.LibraryManagementSystem.dto.request.GoogleLoginRequest;
import com.aman.LibraryManagementSystem.dto.request.LoginRequest;
import com.aman.LibraryManagementSystem.dto.request.LogoutRequest;
import com.aman.LibraryManagementSystem.dto.request.RefreshTokenRequest;
import com.aman.LibraryManagementSystem.dto.response.AuthResponse;
import com.aman.LibraryManagementSystem.dto.response.GoogleUserResponse;
import com.aman.LibraryManagementSystem.entity.RefreshToken;
import com.aman.LibraryManagementSystem.entity.User;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.repository.RefreshTokenRepository;
import com.aman.LibraryManagementSystem.repository.UserRepository;
import com.aman.LibraryManagementSystem.security.JwtService;
import com.aman.LibraryManagementSystem.security.RefreshTokenHasher;
import com.aman.LibraryManagementSystem.service.GoogleAuthService;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-15T10:00:00Z");
    private static final long REFRESH_EXPIRATION_MS = 604_800_000L;

    @Mock private AuthenticationManager authenticationManager;

    @Mock private UserRepository userRepository;

    @Mock private RefreshTokenRepository refreshTokenRepository;

    @Mock private GoogleAuthService googleAuthService;

    @Mock private JwtService jwtService;

    private Clock clock;

    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        authService =
                new AuthServiceImpl(
                        authenticationManager,
                        userRepository,
                        refreshTokenRepository,
                        googleAuthService,
                        jwtService,
                        passthroughTransactionTemplate(),
                        clock,
                        REFRESH_EXPIRATION_MS);
    }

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
                        refreshTokenRepository,
                        realGoogleAuthService,
                        jwtService,
                        passthroughTransactionTemplate(),
                        clock,
                        REFRESH_EXPIRATION_MS);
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
    void shouldIssueHashedRefreshTokenAndExpiresInOnLogin() {
        LoginRequest request = new LoginRequest();
        request.setEmail("staff@library.org");
        request.setPassword("secret");

        User user = new User("Staff Member", "staff@library.org", "encoded-pass", Role.LIBRARIAN);
        UserDetails userDetails = mock(UserDetails.class);
        when(userDetails.getUsername()).thenReturn("staff@library.org");

        Authentication auth = mock(Authentication.class);
        when(auth.getPrincipal()).thenReturn(userDetails);
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(auth);
        when(userRepository.findByEmail("staff@library.org")).thenReturn(Optional.of(user));
        when(jwtService.generateToken(user)).thenReturn("access-jwt");
        when(jwtService.getExpirationSeconds()).thenReturn(900L);

        AuthResponse response = authService.login(request);

        assertEquals("access-jwt", response.getToken());
        assertNotNull(response.getRefreshToken());
        assertFalse(response.getRefreshToken().isBlank());
        assertEquals(900L, response.getExpiresIn());

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());

        RefreshToken persisted = captor.getValue();
        assertEquals(
                RefreshTokenHasher.sha256Hex(response.getRefreshToken()), persisted.getTokenHash());
        assertNotEquals(response.getRefreshToken(), persisted.getTokenHash());
        assertEquals(FIXED_NOW.plusMillis(REFRESH_EXPIRATION_MS), persisted.getExpiresAt());
        assertNull(persisted.getRevokedAt());
    }

    @Test
    void shouldRotateRefreshTokenSuccessfully() {
        User user = new User("Staff Member", "staff@library.org", "encoded-pass", Role.LIBRARIAN);
        String oldRaw = "raw-refresh-token-1";
        String oldHash = RefreshTokenHasher.sha256Hex(oldRaw);
        RefreshToken existing =
                new RefreshToken(
                        oldHash,
                        user,
                        "family-1",
                        FIXED_NOW.minusSeconds(60),
                        FIXED_NOW.plusSeconds(3600));

        when(refreshTokenRepository.findByTokenHashForUpdate(oldHash))
                .thenReturn(Optional.of(existing));
        when(jwtService.generateToken(user)).thenReturn("new-access-jwt");
        when(jwtService.getExpirationSeconds()).thenReturn(900L);

        AuthResponse response = authService.refresh(new RefreshTokenRequest(oldRaw));

        assertEquals("new-access-jwt", response.getToken());
        assertNotNull(response.getRefreshToken());
        assertNotEquals(oldRaw, response.getRefreshToken());
        assertEquals(900L, response.getExpiresIn());

        assertTrue(existing.isRevoked());
        assertEquals(
                RefreshTokenHasher.sha256Hex(response.getRefreshToken()),
                existing.getReplacedByTokenHash());

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository, times(2)).save(captor.capture());
        RefreshToken newlySaved = captor.getAllValues().get(1);
        assertEquals("family-1", newlySaved.getFamilyId());
        assertFalse(newlySaved.isRevoked());
    }

    @Test
    void shouldRevokeEntireFamilyOnRotatedTokenReplay() {
        User user = new User("Staff Member", "staff@library.org", "encoded-pass", Role.LIBRARIAN);
        String replayedRaw = "replayed-refresh-token";
        String replayedHash = RefreshTokenHasher.sha256Hex(replayedRaw);
        RefreshToken alreadyRotated =
                new RefreshToken(
                        replayedHash,
                        user,
                        "family-replay",
                        FIXED_NOW.minusSeconds(120),
                        FIXED_NOW.plusSeconds(3600));
        alreadyRotated.revoke(FIXED_NOW.minusSeconds(60), "replacement-hash");

        when(refreshTokenRepository.findByTokenHashForUpdate(replayedHash))
                .thenReturn(Optional.of(alreadyRotated));

        assertThrows(
                BadCredentialsException.class,
                () -> authService.refresh(new RefreshTokenRequest(replayedRaw)));

        verify(refreshTokenRepository).revokeFamily("family-replay", FIXED_NOW);
        verifyNoInteractions(jwtService);
    }

    @Test
    void shouldRejectExpiredRefreshTokenWithUnauthorized() {
        User user = new User("Staff Member", "staff@library.org", "encoded-pass", Role.LIBRARIAN);
        String expiredRaw = "expired-refresh-token";
        String expiredHash = RefreshTokenHasher.sha256Hex(expiredRaw);
        RefreshToken expired =
                new RefreshToken(
                        expiredHash,
                        user,
                        "family-expired",
                        FIXED_NOW.minusSeconds(7200),
                        FIXED_NOW.minusSeconds(1));

        when(refreshTokenRepository.findByTokenHashForUpdate(expiredHash))
                .thenReturn(Optional.of(expired));

        assertThrows(
                BadCredentialsException.class,
                () -> authService.refresh(new RefreshTokenRequest(expiredRaw)));

        assertTrue(expired.isRevoked());
        verify(refreshTokenRepository).save(expired);
        verifyNoInteractions(jwtService);
    }

    @Test
    void shouldRejectRefreshForDisabledUserWithBadCredentials() {
        User disabledUser =
                new User("Disabled Staff", "disabled@library.org", "encoded-pass", Role.LIBRARIAN);
        disabledUser.setEnabled(false);

        String raw = "valid-token-for-disabled-user";
        String hash = RefreshTokenHasher.sha256Hex(raw);
        RefreshToken token =
                new RefreshToken(
                        hash,
                        disabledUser,
                        "family-disabled",
                        FIXED_NOW.minusSeconds(60),
                        FIXED_NOW.plusSeconds(3600));

        when(refreshTokenRepository.findByTokenHashForUpdate(hash)).thenReturn(Optional.of(token));

        assertThrows(
                BadCredentialsException.class,
                () -> authService.refresh(new RefreshTokenRequest(raw)));

        verify(refreshTokenRepository).revokeFamily("family-disabled", FIXED_NOW);
        verifyNoInteractions(jwtService);
    }

    @Test
    void shouldRevokeFamilyOnLogoutAndRemainIdempotentWhenUnknown() {
        User user = new User("Staff Member", "staff@library.org", "encoded-pass", Role.LIBRARIAN);
        String raw = "logout-token";
        String hash = RefreshTokenHasher.sha256Hex(raw);
        RefreshToken token =
                new RefreshToken(
                        hash,
                        user,
                        "family-logout",
                        FIXED_NOW.minusSeconds(60),
                        FIXED_NOW.plusSeconds(3600));

        when(refreshTokenRepository.findByTokenHash(hash)).thenReturn(Optional.of(token));

        authService.logout(new LogoutRequest(raw));
        verify(refreshTokenRepository).revokeFamily("family-logout", FIXED_NOW);

        String unknownRaw = "unknown-logout-token";
        when(refreshTokenRepository.findByTokenHash(RefreshTokenHasher.sha256Hex(unknownRaw)))
                .thenReturn(Optional.empty());

        assertDoesNotThrow(() -> authService.logout(new LogoutRequest(unknownRaw)));
    }
}
