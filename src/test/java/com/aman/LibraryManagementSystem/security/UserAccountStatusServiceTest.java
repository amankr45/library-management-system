package com.aman.LibraryManagementSystem.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.aman.LibraryManagementSystem.repository.UserRepository;
import com.github.benmanes.caffeine.cache.Ticker;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class UserAccountStatusServiceTest {

    private UserRepository userRepository;
    private ObjectProvider<UserRepository> userRepositoryProvider;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        userRepositoryProvider = mock(ObjectProvider.class);
        when(userRepositoryProvider.getIfAvailable()).thenReturn(userRepository);
    }

    @Test
    void shouldCacheEnabledStatusAndNormalizeEmailKey() {
        when(userRepository.existsByEmailAndEnabledTrue("librarian@library.test")).thenReturn(true);

        UserAccountStatusService service =
                new UserAccountStatusService(
                        userRepositoryProvider, true, Duration.ofSeconds(30), 100);

        assertThat(service.isAccountEnabled("librarian@library.test")).isTrue();
        assertThat(service.isAccountEnabled("LIBRARIAN@LIBRARY.TEST")).isTrue();
        assertThat(service.isAccountEnabled("  librarian@library.test  ")).isTrue();

        verify(userRepository, times(1)).existsByEmailAndEnabledTrue("librarian@library.test");
    }

    @Test
    void shouldRefreshAccountStatusAfterTtlExpires() {
        AtomicLong nanos = new AtomicLong(0L);
        Ticker fakeTicker = nanos::get;

        when(userRepository.existsByEmailAndEnabledTrue("librarian@library.test"))
                .thenReturn(true, false);

        UserAccountStatusService service =
                new UserAccountStatusService(
                        userRepositoryProvider, true, Duration.ofSeconds(30), 100, fakeTicker);

        assertThat(service.isAccountEnabled("librarian@library.test")).isTrue();

        nanos.addAndGet(Duration.ofSeconds(29).toNanos());
        assertThat(service.isAccountEnabled("librarian@library.test")).isTrue();
        verify(userRepository, times(1)).existsByEmailAndEnabledTrue("librarian@library.test");

        nanos.addAndGet(Duration.ofSeconds(2).toNanos());
        assertThat(service.isAccountEnabled("librarian@library.test")).isFalse();
        verify(userRepository, times(2)).existsByEmailAndEnabledTrue("librarian@library.test");
    }

    @Test
    void shouldInvalidateSingleUserAndAllUsersExplicitly() {
        when(userRepository.existsByEmailAndEnabledTrue("librarian@library.test"))
                .thenReturn(true, false);
        when(userRepository.existsByEmailAndEnabledTrue("admin@library.test"))
                .thenReturn(true, false);

        UserAccountStatusService service =
                new UserAccountStatusService(
                        userRepositoryProvider, true, Duration.ofSeconds(60), 100);

        assertThat(service.isAccountEnabled("librarian@library.test")).isTrue();
        assertThat(service.isAccountEnabled("admin@library.test")).isTrue();

        service.evictUser("  LIBRARIAN@LIBRARY.TEST ");

        assertThat(service.isAccountEnabled("librarian@library.test")).isFalse();
        assertThat(service.isAccountEnabled("admin@library.test")).isTrue();
        verify(userRepository, times(2)).existsByEmailAndEnabledTrue("librarian@library.test");
        verify(userRepository, times(1)).existsByEmailAndEnabledTrue("admin@library.test");

        service.evictAll();
        assertThat(service.isAccountEnabled("admin@library.test")).isFalse();
        verify(userRepository, times(2)).existsByEmailAndEnabledTrue("admin@library.test");
    }

    @Test
    void shouldBypassCacheWhenDisabled() {
        when(userRepository.existsByEmailAndEnabledTrue("librarian@library.test"))
                .thenReturn(true, false);

        UserAccountStatusService service =
                new UserAccountStatusService(
                        userRepositoryProvider, false, Duration.ofSeconds(30), 100);

        assertThat(service.isAccountEnabled("librarian@library.test")).isTrue();
        assertThat(service.isAccountEnabled("librarian@library.test")).isFalse();

        verify(userRepository, times(2)).existsByEmailAndEnabledTrue("librarian@library.test");
    }

    @Test
    void shouldReturnFalseWithoutQueryingRepositoryWhenEmailIsBlank() {
        UserAccountStatusService service =
                new UserAccountStatusService(
                        userRepositoryProvider, true, Duration.ofSeconds(30), 100);

        assertThat(service.isAccountEnabled(null)).isFalse();
        assertThat(service.isAccountEnabled("   ")).isFalse();

        verify(userRepository, never()).existsByEmailAndEnabledTrue(anyString());
    }
}
