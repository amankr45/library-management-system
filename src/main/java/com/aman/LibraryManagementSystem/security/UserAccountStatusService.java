package com.aman.LibraryManagementSystem.security;

import com.aman.LibraryManagementSystem.repository.UserRepository;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import java.time.Duration;
import java.util.Locale;
import org.springframework.beans.factory.ObjectProvider;

public class UserAccountStatusService {

    private final ObjectProvider<UserRepository> userRepositoryProvider;
    private final Cache<String, Boolean> statusCache;

    public UserAccountStatusService(
            ObjectProvider<UserRepository> userRepositoryProvider,
            boolean cacheEnabled,
            Duration ttl,
            long maxSize) {
        this(userRepositoryProvider, cacheEnabled, ttl, maxSize, Ticker.systemTicker());
    }

    UserAccountStatusService(
            ObjectProvider<UserRepository> userRepositoryProvider,
            boolean cacheEnabled,
            Duration ttl,
            long maxSize,
            Ticker ticker) {
        this.userRepositoryProvider = userRepositoryProvider;
        if (cacheEnabled && ttl != null && !ttl.isZero() && !ttl.isNegative() && maxSize > 0) {
            this.statusCache =
                    Caffeine.newBuilder()
                            .expireAfterWrite(ttl)
                            .maximumSize(maxSize)
                            .ticker(ticker)
                            .build();
        } else {
            this.statusCache = null;
        }
    }

    public boolean isAccountEnabled(String email) {
        if (email == null || email.isBlank()) {
            return false;
        }

        UserRepository userRepository = userRepositoryProvider.getIfAvailable();
        if (userRepository == null) {
            return false;
        }

        String trimmedEmail = email.trim();
        if (statusCache == null) {
            return userRepository.existsByEmailAndEnabledTrue(trimmedEmail);
        }

        String cacheKey = normalizeEmail(trimmedEmail);
        Boolean enabled =
                statusCache.get(
                        cacheKey, key -> userRepository.existsByEmailAndEnabledTrue(trimmedEmail));
        return Boolean.TRUE.equals(enabled);
    }

    public void evictUser(String email) {
        if (statusCache != null && email != null && !email.isBlank()) {
            statusCache.invalidate(normalizeEmail(email));
        }
    }

    public void evictAll() {
        if (statusCache != null) {
            statusCache.invalidateAll();
        }
    }

    static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
