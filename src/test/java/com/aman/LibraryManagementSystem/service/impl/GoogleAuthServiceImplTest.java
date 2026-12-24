package com.aman.LibraryManagementSystem.service.impl;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.aman.LibraryManagementSystem.dto.response.GoogleUserResponse;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import java.io.IOException;
import java.security.GeneralSecurityException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;

@ExtendWith(MockitoExtension.class)
class GoogleAuthServiceImplTest {

    @Mock private GoogleIdTokenVerifier verifier;

    @Test
    void shouldVerifyValidGoogleTokenWhenEmailIsVerifiedAndNoDomainRestriction() throws Exception {
        GoogleAuthServiceImpl service = new GoogleAuthServiceImpl(verifier, "");

        GoogleIdToken.Payload payload = new GoogleIdToken.Payload();
        payload.setSubject("google-sub-123");
        payload.setEmail("librarian@example.com");
        payload.setEmailVerified(Boolean.TRUE);
        payload.set("name", "Library Staff");
        payload.set("picture", "https://example.com/avatar.png");

        GoogleIdToken idToken = mock(GoogleIdToken.class);
        when(idToken.getPayload()).thenReturn(payload);
        when(verifier.verify("valid-token")).thenReturn(idToken);

        GoogleUserResponse response = service.verifyGoogleToken("valid-token");

        assertEquals("google-sub-123", response.getGoogleId());
        assertEquals("librarian@example.com", response.getEmail());
        assertEquals("Library Staff", response.getName());
        assertEquals("https://example.com/avatar.png", response.getPicture());
    }

    @Test
    void shouldRejectWhenEmailVerifiedIsFalse() throws Exception {
        GoogleAuthServiceImpl service = new GoogleAuthServiceImpl(verifier, "");

        GoogleIdToken.Payload payload = new GoogleIdToken.Payload();
        payload.setSubject("google-sub-123");
        payload.setEmail("admin@example.com");
        payload.setEmailVerified(Boolean.FALSE);

        GoogleIdToken idToken = mock(GoogleIdToken.class);
        when(idToken.getPayload()).thenReturn(payload);
        when(verifier.verify("unverified-token")).thenReturn(idToken);

        BadCredentialsException exception =
                assertThrows(
                        BadCredentialsException.class,
                        () -> service.verifyGoogleToken("unverified-token"));

        assertEquals("Google account email address is not verified.", exception.getMessage());
    }

    @Test
    void shouldRejectWhenEmailVerifiedClaimIsMissing() throws Exception {
        GoogleAuthServiceImpl service = new GoogleAuthServiceImpl(verifier, "");

        GoogleIdToken.Payload payload = new GoogleIdToken.Payload();
        payload.setSubject("google-sub-123");
        payload.setEmail("admin@example.com");

        GoogleIdToken idToken = mock(GoogleIdToken.class);
        when(idToken.getPayload()).thenReturn(payload);
        when(verifier.verify("missing-verified-token")).thenReturn(idToken);

        BadCredentialsException exception =
                assertThrows(
                        BadCredentialsException.class,
                        () -> service.verifyGoogleToken("missing-verified-token"));

        assertEquals("Google account email address is not verified.", exception.getMessage());
    }

    @Test
    void shouldRejectWhenSubjectIsBlank() throws Exception {
        GoogleAuthServiceImpl service = new GoogleAuthServiceImpl(verifier, "");

        GoogleIdToken.Payload payload = new GoogleIdToken.Payload();
        payload.setSubject("   ");
        payload.setEmail("admin@example.com");
        payload.setEmailVerified(Boolean.TRUE);

        GoogleIdToken idToken = mock(GoogleIdToken.class);
        when(idToken.getPayload()).thenReturn(payload);
        when(verifier.verify("blank-sub-token")).thenReturn(idToken);

        assertThrows(
                BadCredentialsException.class, () -> service.verifyGoogleToken("blank-sub-token"));
    }

    @Test
    void shouldRejectWhenEmailIsBlank() throws Exception {
        GoogleAuthServiceImpl service = new GoogleAuthServiceImpl(verifier, "");

        GoogleIdToken.Payload payload = new GoogleIdToken.Payload();
        payload.setSubject("google-sub-123");
        payload.setEmail(" ");
        payload.setEmailVerified(Boolean.TRUE);

        GoogleIdToken idToken = mock(GoogleIdToken.class);
        when(idToken.getPayload()).thenReturn(payload);
        when(verifier.verify("blank-email-token")).thenReturn(idToken);

        assertThrows(
                BadCredentialsException.class,
                () -> service.verifyGoogleToken("blank-email-token"));
    }

    @Test
    void shouldRejectWhenHostedDomainDoesNotMatchAllowedDomain() throws Exception {
        GoogleAuthServiceImpl service = new GoogleAuthServiceImpl(verifier, "library.org");

        GoogleIdToken.Payload payload = new GoogleIdToken.Payload();
        payload.setSubject("google-sub-123");
        payload.setEmail("user@external.com");
        payload.setEmailVerified(Boolean.TRUE);
        payload.setHostedDomain("external.com");

        GoogleIdToken idToken = mock(GoogleIdToken.class);
        when(idToken.getPayload()).thenReturn(payload);
        when(verifier.verify("wrong-domain-token")).thenReturn(idToken);

        BadCredentialsException exception =
                assertThrows(
                        BadCredentialsException.class,
                        () -> service.verifyGoogleToken("wrong-domain-token"));

        assertEquals("Google account hosted domain is not authorized.", exception.getMessage());
    }

    @Test
    void shouldRejectWhenHostedDomainIsMissingAndAllowedDomainIsConfigured() throws Exception {
        GoogleAuthServiceImpl service = new GoogleAuthServiceImpl(verifier, "library.org");

        GoogleIdToken.Payload payload = new GoogleIdToken.Payload();
        payload.setSubject("google-sub-123");
        payload.setEmail("user@gmail.com");
        payload.setEmailVerified(Boolean.TRUE);

        GoogleIdToken idToken = mock(GoogleIdToken.class);
        when(idToken.getPayload()).thenReturn(payload);
        when(verifier.verify("missing-domain-token")).thenReturn(idToken);

        assertThrows(
                BadCredentialsException.class,
                () -> service.verifyGoogleToken("missing-domain-token"));
    }

    @Test
    void shouldAllowWhenHostedDomainMatchesAllowedDomainCaseInsensitively() throws Exception {
        GoogleAuthServiceImpl service = new GoogleAuthServiceImpl(verifier, "library.org");

        GoogleIdToken.Payload payload = new GoogleIdToken.Payload();
        payload.setSubject("google-sub-456");
        payload.setEmail("staff@library.org");
        payload.setEmailVerified(Boolean.TRUE);
        payload.setHostedDomain("LIBRARY.ORG");

        GoogleIdToken idToken = mock(GoogleIdToken.class);
        when(idToken.getPayload()).thenReturn(payload);
        when(verifier.verify("matching-domain-token")).thenReturn(idToken);

        GoogleUserResponse response = service.verifyGoogleToken("matching-domain-token");

        assertEquals("google-sub-456", response.getGoogleId());
        assertEquals("staff@library.org", response.getEmail());
    }

    @Test
    void shouldRejectWhenTokenIsBlankOrInvalidOrVerifierThrows() throws Exception {
        GoogleAuthServiceImpl service = new GoogleAuthServiceImpl(verifier, "");

        assertThrows(BadCredentialsException.class, () -> service.verifyGoogleToken("   "));

        when(verifier.verify("invalid-token")).thenReturn(null);
        assertThrows(
                BadCredentialsException.class, () -> service.verifyGoogleToken("invalid-token"));

        when(verifier.verify("security-error")).thenThrow(new GeneralSecurityException("bad sig"));
        assertThrows(
                BadCredentialsException.class, () -> service.verifyGoogleToken("security-error"));

        when(verifier.verify("io-error")).thenThrow(new IOException("network error"));
        assertThrows(BadCredentialsException.class, () -> service.verifyGoogleToken("io-error"));
    }
}
