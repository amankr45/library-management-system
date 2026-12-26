package com.aman.LibraryManagementSystem.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.aman.LibraryManagementSystem.repository.RefreshTokenRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RefreshTokenCleanupSchedulerTest {

    @Mock private RefreshTokenRepository refreshTokenRepository;

    @Test
    void shouldDeleteExpiredAndOldRevokedTokensUsingConfiguredClockAndRetention() {
        Instant fixedNow = Instant.parse("2026-03-10T02:30:00Z");
        Clock fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC);
        long retentionMs = 86_400_000L;

        RefreshTokenCleanupScheduler scheduler =
                new RefreshTokenCleanupScheduler(refreshTokenRepository, fixedClock, retentionMs);

        Instant expectedRevokedBefore = fixedNow.minusMillis(retentionMs);
        when(refreshTokenRepository.deleteExpiredAndRevoked(fixedNow, expectedRevokedBefore))
                .thenReturn(7);

        int deleted = scheduler.cleanupExpiredAndRevokedTokens();

        assertThat(deleted).isEqualTo(7);
        verify(refreshTokenRepository).deleteExpiredAndRevoked(fixedNow, expectedRevokedBefore);
    }
}
