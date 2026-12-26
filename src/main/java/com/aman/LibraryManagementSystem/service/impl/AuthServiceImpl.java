package com.aman.LibraryManagementSystem.service.impl;

import com.aman.LibraryManagementSystem.dto.request.GoogleLoginRequest;
import com.aman.LibraryManagementSystem.dto.request.LoginRequest;
import com.aman.LibraryManagementSystem.dto.response.AuthResponse;
import com.aman.LibraryManagementSystem.dto.response.GoogleUserResponse;
import com.aman.LibraryManagementSystem.entity.User;
import com.aman.LibraryManagementSystem.repository.UserRepository;
import com.aman.LibraryManagementSystem.security.CustomUserDetails;
import com.aman.LibraryManagementSystem.security.JwtService;
import com.aman.LibraryManagementSystem.service.AuthService;
import com.aman.LibraryManagementSystem.service.GoogleAuthService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AuthServiceImpl implements AuthService {

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final GoogleAuthService googleAuthService;
    private final JwtService jwtService;
    private final TransactionTemplate transactionTemplate;

    public AuthServiceImpl(
            AuthenticationManager authenticationManager,
            UserRepository userRepository,
            GoogleAuthService googleAuthService,
            JwtService jwtService,
            TransactionTemplate transactionTemplate) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.googleAuthService = googleAuthService;
        this.jwtService = jwtService;
        if (transactionTemplate != null && transactionTemplate.getTransactionManager() != null) {
            TransactionTemplate readOnlyTemplate =
                    new TransactionTemplate(transactionTemplate.getTransactionManager());
            readOnlyTemplate.setReadOnly(true);
            this.transactionTemplate = readOnlyTemplate;
        } else {
            this.transactionTemplate = transactionTemplate;
        }
    }

    @Override
    public AuthResponse login(LoginRequest request) {

        Authentication authentication =
                authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(
                                request.getEmail(), request.getPassword()));

        Object principal = authentication.getPrincipal();
        User user;
        if (principal instanceof CustomUserDetails customUserDetails) {
            user = customUserDetails.getUser();
        } else if (principal instanceof UserDetails userDetails) {
            user =
                    userRepository
                            .findByEmail(userDetails.getUsername())
                            .orElseThrow(
                                    () ->
                                            new IllegalStateException(
                                                    "Authenticated user was not found."));
        } else {
            throw new IllegalStateException("Authenticated user was not found.");
        }

        String token = jwtService.generateToken(user);

        return buildAuthResponse(user, token);
    }

    @Override
    public AuthResponse googleLogin(GoogleLoginRequest request) {

        GoogleUserResponse googleUser = googleAuthService.verifyGoogleToken(request.getToken());

        User user =
                transactionTemplate.execute(
                        status -> findLinkedGoogleUser(googleUser.getGoogleId()));

        if (!user.isEnabled()) {
            throw new DisabledException("User account is disabled.");
        }

        String token = jwtService.generateToken(user);

        return buildAuthResponse(user, token);
    }

    private User findLinkedGoogleUser(String googleId) {
        return userRepository
                .findByGoogleId(googleId)
                .orElseThrow(
                        () ->
                                new AccessDeniedException(
                                        "Google account is not linked to an authorized user."));
    }

    private AuthResponse buildAuthResponse(User user, String token) {

        AuthResponse.UserResponse userResponse =
                new AuthResponse.UserResponse(
                        user.getId(), user.getName(), user.getEmail(), user.getRole());

        return new AuthResponse(token, userResponse);
    }
}
