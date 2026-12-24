package com.aman.LibraryManagementSystem.service.impl;

import com.aman.LibraryManagementSystem.dto.response.GoogleUserResponse;
import com.aman.LibraryManagementSystem.service.GoogleAuthService;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Collections;

@Service
public class GoogleAuthServiceImpl
        implements GoogleAuthService {

    private final GoogleIdTokenVerifier verifier;
    private final String allowedDomain;

    @Autowired
    public GoogleAuthServiceImpl(
            @Value("${google.client.id}") String googleClientId,
            @Value("${google.allowed-domain:}") String allowedDomain
    ) {
        this(
                new GoogleIdTokenVerifier.Builder(
                        new NetHttpTransport(),
                        GsonFactory.getDefaultInstance()
                )
                        .setAudience(
                                Collections.singletonList(googleClientId)
                        )
                        .build(),
                allowedDomain
        );
    }

    GoogleAuthServiceImpl(
            GoogleIdTokenVerifier verifier,
            String allowedDomain
    ) {
        this.verifier = verifier;
        this.allowedDomain = allowedDomain == null ? "" : allowedDomain.trim();
    }

    @Override
    public GoogleUserResponse verifyGoogleToken(
            String token
    ) {

        if (token == null || token.isBlank()) {
            throw new BadCredentialsException(
                    "Google ID token is required."
            );
        }

        try {

            GoogleIdToken idToken =
                    verifier.verify(token);

            if (idToken == null || idToken.getPayload() == null) {
                throw new BadCredentialsException(
                        "Invalid Google ID token."
                );
            }

            GoogleIdToken.Payload payload =
                    idToken.getPayload();

            String googleId =
                    payload.getSubject();

            if (googleId == null || googleId.isBlank()) {
                throw new BadCredentialsException(
                        "Google ID token does not contain a subject identifier."
                );
            }

            String email =
                    payload.getEmail();

            if (email == null || email.isBlank()) {
                throw new BadCredentialsException(
                        "Google ID token does not contain an email address."
                );
            }

            if (!Boolean.TRUE.equals(payload.getEmailVerified())) {
                throw new BadCredentialsException(
                        "Google account email address is not verified."
                );
            }

            if (!allowedDomain.isEmpty()) {
                String hostedDomain = payload.getHostedDomain();
                if (hostedDomain == null
                        || !allowedDomain.equalsIgnoreCase(hostedDomain.trim())) {
                    throw new BadCredentialsException(
                            "Google account hosted domain is not authorized."
                    );
                }
            }

            String name =
                    (String) payload.get("name");

            String picture =
                    (String) payload.get("picture");

            return new GoogleUserResponse(
                    googleId,
                    email,
                    name,
                    picture
            );

        } catch (GeneralSecurityException | IOException exception) {

            throw new BadCredentialsException(
                    "Failed to verify Google ID token.",
                    exception
            );
        }
    }
}