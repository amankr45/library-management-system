package com.aman.LibraryManagementSystem.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.aman.LibraryManagementSystem.dto.request.GoogleLoginRequest;
import com.aman.LibraryManagementSystem.dto.response.AuthResponse;
import com.aman.LibraryManagementSystem.dto.response.GoogleUserResponse;
import com.aman.LibraryManagementSystem.entity.User;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.repository.UserRepository;
import com.aman.LibraryManagementSystem.security.JwtService;
import com.zaxxer.hikari.HikariDataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@SpringBootTest
@ActiveProfiles("h2")
class AuthServiceImplGoogleLoginTransactionTest {

    @Autowired private AuthService authService;

    @Autowired private DataSource dataSource;

    @Autowired private BookRepository bookRepository;

    @MockitoBean private GoogleAuthService googleAuthService;

    @MockitoSpyBean private UserRepository userRepository;

    @MockitoSpyBean private JwtService jwtService;

    @AfterEach
    void tearDown() {
        userRepository.deleteAll();
    }

    @Test
    void shouldVerifyGoogleTokenOutsideTransactionAndLookupUserInsideReadOnlyTransaction() {
        User existingUser =
                userRepository.save(
                        new User(
                                "Existing Librarian",
                                "librarian@example.com",
                                "encoded-password",
                                Role.LIBRARIAN,
                                "google-sub-1"));

        AtomicReference<Boolean> txActiveDuringVerify = new AtomicReference<>();
        AtomicReference<Boolean> txActiveDuringFindByGoogleId = new AtomicReference<>();
        AtomicReference<Boolean> txReadOnlyDuringFindByGoogleId = new AtomicReference<>();
        AtomicReference<Boolean> txActiveDuringJwtGeneration = new AtomicReference<>();

        when(googleAuthService.verifyGoogleToken("valid-google-token"))
                .thenAnswer(
                        invocation -> {
                            txActiveDuringVerify.set(
                                    TransactionSynchronizationManager.isActualTransactionActive());
                            return new GoogleUserResponse(
                                    "google-sub-1",
                                    existingUser.getEmail(),
                                    existingUser.getName());
                        });

        doAnswer(
                        invocation -> {
                            txActiveDuringFindByGoogleId.set(
                                    TransactionSynchronizationManager.isActualTransactionActive());
                            txReadOnlyDuringFindByGoogleId.set(
                                    TransactionSynchronizationManager
                                            .isCurrentTransactionReadOnly());
                            return Optional.of(existingUser);
                        })
                .when(userRepository)
                .findByGoogleId("google-sub-1");

        doAnswer(
                        invocation -> {
                            txActiveDuringJwtGeneration.set(
                                    TransactionSynchronizationManager.isActualTransactionActive());
                            return invocation.callRealMethod();
                        })
                .when(jwtService)
                .generateToken(any(User.class));

        GoogleLoginRequest request = new GoogleLoginRequest();
        request.setToken("valid-google-token");

        AuthResponse response = authService.googleLogin(request);

        assertThat(txActiveDuringVerify.get())
                .as("verifyGoogleToken must run outside any database transaction")
                .isFalse();
        assertThat(txActiveDuringFindByGoogleId.get())
                .as("userRepository.findByGoogleId must run inside a database transaction")
                .isTrue();
        assertThat(txReadOnlyDuringFindByGoogleId.get())
                .as("userRepository.findByGoogleId must run inside a read-only transaction")
                .isTrue();
        assertThat(txActiveDuringJwtGeneration.get())
                .as("jwtService.generateToken must run outside any database transaction")
                .isFalse();

        assertThat(response).isNotNull();
        assertThat(response.getToken()).isNotBlank();
        assertThat(response.getUser()).isNotNull();
        assertThat(response.getUser().getId()).isEqualTo(existingUser.getId());
        assertThat(response.getUser().getEmail()).isEqualTo(existingUser.getEmail());
        assertThat(response.getUser().getName()).isEqualTo(existingUser.getName());
        assertThat(response.getUser().getRole()).isEqualTo(Role.LIBRARIAN);
    }

    @Test
    void shouldRejectUnlinkedGoogleAccountInsideTransactionWithoutAutoProvisioning() {
        AtomicReference<Boolean> txActiveDuringVerify = new AtomicReference<>();
        AtomicReference<Boolean> txActiveDuringFindByGoogleId = new AtomicReference<>();
        AtomicReference<Boolean> txReadOnlyDuringFindByGoogleId = new AtomicReference<>();

        when(googleAuthService.verifyGoogleToken("unlinked-user-token"))
                .thenAnswer(
                        invocation -> {
                            txActiveDuringVerify.set(
                                    TransactionSynchronizationManager.isActualTransactionActive());
                            return new GoogleUserResponse(
                                    "google-sub-unlinked",
                                    "external-user@example.com",
                                    "External User");
                        });

        doAnswer(
                        invocation -> {
                            txActiveDuringFindByGoogleId.set(
                                    TransactionSynchronizationManager.isActualTransactionActive());
                            txReadOnlyDuringFindByGoogleId.set(
                                    TransactionSynchronizationManager
                                            .isCurrentTransactionReadOnly());
                            return Optional.empty();
                        })
                .when(userRepository)
                .findByGoogleId("google-sub-unlinked");

        GoogleLoginRequest request = new GoogleLoginRequest();
        request.setToken("unlinked-user-token");

        assertThatThrownBy(() -> authService.googleLogin(request))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("Google account is not linked to an authorized user.");

        assertThat(txActiveDuringVerify.get())
                .as("verifyGoogleToken must run outside any database transaction")
                .isFalse();
        assertThat(txActiveDuringFindByGoogleId.get())
                .as("userRepository.findByGoogleId must run inside a database transaction")
                .isTrue();
        assertThat(txReadOnlyDuringFindByGoogleId.get())
                .as("userRepository.findByGoogleId must run inside a read-only transaction")
                .isTrue();

        verify(userRepository, never()).save(any(User.class));
        verifyNoInteractions(jwtService);
    }

    @Test
    void shouldRejectInvalidAndBlankTokensWithoutAcquiringDatabaseConnection() {
        HikariDataSource hikariDataSource = (HikariDataSource) dataSource;

        when(googleAuthService.verifyGoogleToken("   "))
                .thenAnswer(
                        invocation -> {
                            assertThat(
                                            TransactionSynchronizationManager
                                                    .isActualTransactionActive())
                                    .isFalse();
                            assertThat(
                                            hikariDataSource
                                                    .getHikariPoolMXBean()
                                                    .getActiveConnections())
                                    .isZero();
                            throw new BadCredentialsException("Google ID token is required.");
                        });

        when(googleAuthService.verifyGoogleToken("invalid-token"))
                .thenAnswer(
                        invocation -> {
                            assertThat(
                                            TransactionSynchronizationManager
                                                    .isActualTransactionActive())
                                    .isFalse();
                            assertThat(
                                            hikariDataSource
                                                    .getHikariPoolMXBean()
                                                    .getActiveConnections())
                                    .isZero();
                            throw new BadCredentialsException("Invalid Google ID token.");
                        });

        GoogleLoginRequest blankRequest = new GoogleLoginRequest();
        blankRequest.setToken("   ");

        assertThatThrownBy(() -> authService.googleLogin(blankRequest))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Google ID token is required.");

        GoogleLoginRequest invalidRequest = new GoogleLoginRequest();
        invalidRequest.setToken("invalid-token");

        assertThatThrownBy(() -> authService.googleLogin(invalidRequest))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Invalid Google ID token.");

        verifyNoInteractions(userRepository);
        verifyNoInteractions(jwtService);
        assertThat(hikariDataSource.getHikariPoolMXBean().getActiveConnections()).isZero();
    }

    @Test
    void shouldThrowDisabledExceptionForDisabledUserWithoutModifyingDatabaseState() {
        User disabledUser =
                new User(
                        "Disabled User",
                        "disabled@example.com",
                        "encoded-password",
                        Role.LIBRARIAN,
                        "google-sub-disabled");
        disabledUser.setEnabled(false);
        userRepository.save(disabledUser);
        clearInvocations(userRepository);

        when(googleAuthService.verifyGoogleToken("disabled-user-token"))
                .thenReturn(
                        new GoogleUserResponse(
                                "google-sub-disabled",
                                disabledUser.getEmail(),
                                disabledUser.getName()));

        GoogleLoginRequest request = new GoogleLoginRequest();
        request.setToken("disabled-user-token");

        assertThatThrownBy(() -> authService.googleLogin(request))
                .isInstanceOf(DisabledException.class)
                .hasMessage("User account is disabled.");

        verify(userRepository, never()).save(any(User.class));
        verifyNoInteractions(jwtService);

        User reloaded = userRepository.findByGoogleId("google-sub-disabled").orElseThrow();
        assertThat(reloaded.isEnabled()).isFalse();
        assertThat(reloaded.getName()).isEqualTo("Disabled User");
    }

    @Test
    void shouldNotBlockUnrelatedDatabaseQueriesDuringConcurrentSlowGoogleLogins() throws Exception {
        HikariDataSource hikariDataSource = (HikariDataSource) dataSource;
        assertThat(hikariDataSource.getMaximumPoolSize()).isEqualTo(10);

        User existingUser =
                userRepository.save(
                        new User(
                                "Concurrent User",
                                "concurrent@example.com",
                                "encoded-password",
                                Role.LIBRARIAN,
                                "google-sub-concurrent"));

        // Warm up connection pool and query path before measuring latency
        bookRepository.count();

        int concurrentLogins = 15;
        long simulatedVerifyDelayMs = 500L;
        CountDownLatch poolSizeEnteredLatch = new CountDownLatch(10);
        AtomicInteger enteredCount = new AtomicInteger(0);
        AtomicBoolean anyTransactionActiveDuringVerify = new AtomicBoolean(false);

        when(googleAuthService.verifyGoogleToken("slow-token"))
                .thenAnswer(
                        invocation -> {
                            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                                anyTransactionActiveDuringVerify.set(true);
                            }
                            enteredCount.incrementAndGet();
                            poolSizeEnteredLatch.countDown();
                            Thread.sleep(simulatedVerifyDelayMs);
                            return new GoogleUserResponse(
                                    "google-sub-concurrent",
                                    existingUser.getEmail(),
                                    existingUser.getName());
                        });

        ExecutorService loginExecutor = Executors.newFixedThreadPool(concurrentLogins);
        ExecutorService unrelatedQueryExecutor = Executors.newSingleThreadExecutor();

        try {
            List<Future<AuthResponse>> loginFutures = new ArrayList<>();
            for (int i = 0; i < concurrentLogins; i++) {
                loginFutures.add(
                        loginExecutor.submit(
                                () -> {
                                    GoogleLoginRequest request = new GoogleLoginRequest();
                                    request.setToken("slow-token");
                                    return authService.googleLogin(request);
                                }));
            }

            assertThat(poolSizeEnteredLatch.await(5, TimeUnit.SECONDS))
                    .as("At least 10 concurrent googleLogin calls should enter verifyGoogleToken")
                    .isTrue();

            // Allow remaining threads to either enter verifyGoogleToken (post-fix) or queue on
            // HikariCP (baseline)
            Thread.sleep(50L);

            int activeConnectionsDuringVerify =
                    hikariDataSource.getHikariPoolMXBean().getActiveConnections();

            long unrelatedQueryElapsedMs =
                    unrelatedQueryExecutor
                            .submit(
                                    () -> {
                                        long startNanos = System.nanoTime();
                                        bookRepository.count();
                                        return TimeUnit.NANOSECONDS.toMillis(
                                                System.nanoTime() - startNanos);
                                    })
                            .get(5, TimeUnit.SECONDS);

            for (Future<AuthResponse> future : loginFutures) {
                AuthResponse response = future.get(10, TimeUnit.SECONDS);
                assertThat(response).isNotNull();
                assertThat(response.getToken()).isNotBlank();
            }

            assertThat(anyTransactionActiveDuringVerify.get())
                    .as("No transaction should be active while verifyGoogleToken executes")
                    .isFalse();
            assertThat(activeConnectionsDuringVerify)
                    .as("Zero HikariCP connections should be held while verifyGoogleToken sleeps")
                    .isZero();
            assertThat(unrelatedQueryElapsedMs)
                    .as(
                            "Unrelated DB query should complete in < 50 ms during concurrent slow Google logins")
                    .isLessThan(50L);
        } finally {
            loginExecutor.shutdownNow();
            unrelatedQueryExecutor.shutdownNow();
        }
    }
}
