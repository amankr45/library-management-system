package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.repository.RefreshTokenRepository;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefreshTokenCleanupScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(RefreshTokenCleanupScheduler.class);

    private final RefreshTokenRepository refreshTokenRepository;
    private final Clock clock;
    private final long revokedRetentionMs;

    public RefreshTokenCleanupScheduler(
            RefreshTokenRepository refreshTokenRepository,
            Clock clock,
            @Value("${jwt.refresh-cleanup.revoked-retention-ms:86400000}")
                    long revokedRetentionMs) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.clock = clock;
        this.revokedRetentionMs = Math.max(0L, revokedRetentionMs);
    }

    @Scheduled(cron = "${jwt.refresh-cleanup.cron:0 30 2 * * *}")
    @Transactional
    public int cleanupExpiredAndRevokedTokens() {
        Instant now = Instant.now(clock);
        Instant revokedBefore = now.minusMillis(revokedRetentionMs);
        int deletedCount = refreshTokenRepository.deleteExpiredAndRevoked(now, revokedBefore);

        LOG.info("Deleted {} expired/revoked refresh token(s) as of {}", deletedCount, now);
        return deletedCount;
    }
}
