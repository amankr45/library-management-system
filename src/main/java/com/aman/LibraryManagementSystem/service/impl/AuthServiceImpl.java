package com.aman.LibraryManagementSystem.service.impl;

import com.aman.LibraryManagementSystem.dto.request.GoogleLoginRequest;
import com.aman.LibraryManagementSystem.dto.request.LoginRequest;
import com.aman.LibraryManagementSystem.dto.request.LogoutRequest;
import com.aman.LibraryManagementSystem.dto.request.RefreshTokenRequest;
import com.aman.LibraryManagementSystem.dto.response.AuthResponse;
import com.aman.LibraryManagementSystem.dto.response.GoogleUserResponse;
import com.aman.LibraryManagementSystem.entity.RefreshToken;
import com.aman.LibraryManagementSystem.entity.User;
import com.aman.LibraryManagementSystem.repository.RefreshTokenRepository;
import com.aman.LibraryManagementSystem.repository.UserRepository;
import com.aman.LibraryManagementSystem.security.JwtService;
import com.aman.LibraryManagementSystem.security.RefreshTokenHasher;
import com.aman.LibraryManagementSystem.service.AuthService;
import com.aman.LibraryManagementSystem.service.GoogleAuthService;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AuthServiceImpl implements AuthService {

    private static final Logger LOG = LoggerFactory.getLogger(AuthServiceImpl.class);
    private static final long DEFAULT_REFRESH_EXPIRATION_MS = 604_800_000L;

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final GoogleAuthService googleAuthService;
    private final JwtService jwtService;
    private final TransactionTemplate readOnlyTransactionTemplate;
    private final TransactionTemplate writeTransactionTemplate;
    private final Clock clock;
    private final long refreshTokenExpirationMs;

    @Autowired
    public AuthServiceImpl(
            AuthenticationManager authenticationManager,
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            GoogleAuthService googleAuthService,
            JwtService jwtService,
            TransactionTemplate transactionTemplate,
            Clock clock,
            @Value("${jwt.refresh-expiration:604800000}") long refreshTokenExpirationMs) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.googleAuthService = googleAuthService;
        this.jwtService = jwtService;
        this.clock = clock != null ? clock : Clock.systemUTC();
        this.refreshTokenExpirationMs =
                refreshTokenExpirationMs > 0
                        ? refreshTokenExpirationMs
                        : DEFAULT_REFRESH_EXPIRATION_MS;
        if (transactionTemplate != null && transactionTemplate.getTransactionManager() != null) {
            TransactionTemplate readOnlyTemplate =
                    new TransactionTemplate(transactionTemplate.getTransactionManager());
            readOnlyTemplate.setReadOnly(true);
            this.readOnlyTransactionTemplate = readOnlyTemplate;

            TransactionTemplate readWriteTemplate =
                    new TransactionTemplate(transactionTemplate.getTransactionManager());
            readWriteTemplate.setReadOnly(false);
            this.writeTransactionTemplate = readWriteTemplate;
        } else {
            this.readOnlyTransactionTemplate = transactionTemplate;
            this.writeTransactionTemplate = transactionTemplate;
        }
    }

    @Override
    public AuthResponse login(LoginRequest request) {

        Authentication authentication =
                authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(
                                request.getEmail(), request.getPassword()));

        UserDetails userDetails = (UserDetails) authentication.getPrincipal();

        User user =
                userRepository
                        .findByEmail(userDetails.getUsername())
                        .orElseThrow(
                                () ->
                                        new IllegalStateException(
                                                "Authenticated user was not found."));

        String token = jwtService.generateToken(user);
        String refreshToken =
                writeTransactionTemplate.execute(status -> issueNewRefreshToken(user));

        return buildAuthResponse(user, token, refreshToken);
    }

    @Override
    public AuthResponse googleLogin(GoogleLoginRequest request) {

        GoogleUserResponse googleUser = googleAuthService.verifyGoogleToken(request.getToken());

        User user =
                readOnlyTransactionTemplate.execute(
                        status -> findLinkedGoogleUser(googleUser.getGoogleId()));

        if (!user.isEnabled()) {
            throw new DisabledException("User account is disabled.");
        }

        String token = jwtService.generateToken(user);
        String refreshToken =
                writeTransactionTemplate.execute(status -> issueNewRefreshToken(user));

        return buildAuthResponse(user, token, refreshToken);
    }

    @Override
    public AuthResponse refresh(RefreshTokenRequest request) {
        String tokenHash = RefreshTokenHasher.sha256Hex(request.getRefreshToken());

        RotationOutcome outcome =
                writeTransactionTemplate.execute(status -> rotateRefreshToken(tokenHash));

        if (outcome == null || !outcome.isSuccess()) {
            String message = outcome != null ? outcome.errorMessage() : "Invalid refresh token.";
            throw new BadCredentialsException(message);
        }

        String accessToken = jwtService.generateToken(outcome.user());
        return buildAuthResponse(outcome.user(), accessToken, outcome.rawRefreshToken());
    }

    @Override
    public void logout(LogoutRequest request) {
        String tokenHash = RefreshTokenHasher.sha256Hex(request.getRefreshToken());
        Instant now = Instant.now(clock);

        writeTransactionTemplate.execute(
                status -> {
                    Optional<RefreshToken> tokenOpt =
                            refreshTokenRepository.findByTokenHash(tokenHash);
                    tokenOpt.ifPresent(
                            token -> {
                                int revoked =
                                        refreshTokenRepository.revokeFamily(
                                                token.getFamilyId(), now);
                                LOG.debug(
                                        "Revoked {} refresh token(s) for family {} on logout",
                                        revoked,
                                        token.getFamilyId());
                            });
                    return null;
                });
    }

    private String issueNewRefreshToken(User user) {
        Instant now = Instant.now(clock);
        String rawRefreshToken = RefreshTokenHasher.generateOpaqueToken();
        String tokenHash = RefreshTokenHasher.sha256Hex(rawRefreshToken);
        String familyId = UUID.randomUUID().toString();

        RefreshToken refreshToken =
                new RefreshToken(
                        tokenHash, user, familyId, now, now.plusMillis(refreshTokenExpirationMs));
        refreshTokenRepository.save(refreshToken);

        return rawRefreshToken;
    }

    private RotationOutcome rotateRefreshToken(String tokenHash) {
        Optional<RefreshToken> tokenOpt =
                refreshTokenRepository.findByTokenHashForUpdate(tokenHash);
        if (tokenOpt.isEmpty()) {
            return RotationOutcome.failure("Invalid refresh token.");
        }

        RefreshToken existingToken = tokenOpt.get();
        Instant now = Instant.now(clock);

        if (existingToken.isRevoked()) {
            int revokedCount =
                    refreshTokenRepository.revokeFamily(existingToken.getFamilyId(), now);
            LOG.warn(
                    "Detected reuse of revoked refresh token in family {}; revoked {} active"
                            + " token(s)",
                    existingToken.getFamilyId(),
                    revokedCount);
            return RotationOutcome.failure("Refresh token has been revoked.");
        }

        if (existingToken.isExpired(now)) {
            existingToken.revoke(now);
            refreshTokenRepository.save(existingToken);
            return RotationOutcome.failure("Refresh token has expired.");
        }

        User user = existingToken.getUser();
        if (user == null || !user.isEnabled()) {
            refreshTokenRepository.revokeFamily(existingToken.getFamilyId(), now);
            return RotationOutcome.failure("User account is disabled.");
        }

        // Eagerly initialize user properties before exiting the transaction
        user.getId();
        user.getName();
        user.getEmail();
        user.getRole();

        String newRawRefreshToken = RefreshTokenHasher.generateOpaqueToken();
        String newTokenHash = RefreshTokenHasher.sha256Hex(newRawRefreshToken);

        existingToken.revoke(now, newTokenHash);
        refreshTokenRepository.save(existingToken);

        RefreshToken rotatedToken =
                new RefreshToken(
                        newTokenHash,
                        user,
                        existingToken.getFamilyId(),
                        now,
                        now.plusMillis(refreshTokenExpirationMs));
        refreshTokenRepository.save(rotatedToken);

        return RotationOutcome.success(user, newRawRefreshToken);
    }

    private User findLinkedGoogleUser(String googleId) {
        return userRepository
                .findByGoogleId(googleId)
                .orElseThrow(
                        () ->
                                new AccessDeniedException(
                                        "Google account is not linked to an authorized user."));
    }

    private AuthResponse buildAuthResponse(User user, String token, String refreshToken) {

        AuthResponse.UserResponse userResponse =
                new AuthResponse.UserResponse(
                        user.getId(), user.getName(), user.getEmail(), user.getRole());

        return new AuthResponse(
                token, refreshToken, jwtService.getExpirationSeconds(), userResponse);
    }

    private record RotationOutcome(User user, String rawRefreshToken, String errorMessage) {

        static RotationOutcome success(User user, String rawRefreshToken) {
            return new RotationOutcome(user, rawRefreshToken, null);
        }

        static RotationOutcome failure(String errorMessage) {
            return new RotationOutcome(null, null, errorMessage);
        }

        boolean isSuccess() {
            return errorMessage == null;
        }
    }
}
