package com.aman.LibraryManagementSystem.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.aman.LibraryManagementSystem.TestcontainersConfiguration;
import com.aman.LibraryManagementSystem.entity.RefreshToken;
import com.aman.LibraryManagementSystem.entity.User;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.security.RefreshTokenHasher;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class RefreshTokenRepositoryTest {

    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @Autowired private UserRepository userRepository;

    @Test
    void shouldPersistFindRevokeFamilyAndCleanupRefreshTokens() {
        User user =
                userRepository.save(
                        new User(
                                "Desk Staff",
                                "desk.staff@library.org",
                                "encoded-password",
                                Role.LIBRARIAN));

        Instant now = Instant.parse("2026-03-10T12:00:00Z");
        String familyId = "11111111-1111-1111-1111-111111111111";
        String otherFamilyId = "22222222-2222-2222-2222-222222222222";

        String hash1 = RefreshTokenHasher.sha256Hex("raw-token-1");
        String hash2 = RefreshTokenHasher.sha256Hex("raw-token-2");
        String expiredHash = RefreshTokenHasher.sha256Hex("raw-token-expired");

        RefreshToken activeInFamily =
                refreshTokenRepository.save(
                        new RefreshToken(
                                hash1,
                                user,
                                familyId,
                                now.minusSeconds(60),
                                now.plusSeconds(3600)));
        RefreshToken activeInOtherFamily =
                refreshTokenRepository.save(
                        new RefreshToken(
                                hash2,
                                user,
                                otherFamilyId,
                                now.minusSeconds(60),
                                now.plusSeconds(3600)));
        refreshTokenRepository.save(
                new RefreshToken(
                        expiredHash,
                        user,
                        otherFamilyId,
                        now.minusSeconds(7200),
                        now.minusSeconds(60)));

        Optional<RefreshToken> found = refreshTokenRepository.findByTokenHash(hash1);
        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(activeInFamily.getId());
        assertThat(found.get().getFamilyId()).isEqualTo(familyId);

        int revoked = refreshTokenRepository.revokeFamily(familyId, now.minusSeconds(7200));
        assertThat(revoked).isEqualTo(1);

        List<RefreshToken> familyTokens = refreshTokenRepository.findByFamilyId(familyId);
        assertThat(familyTokens).hasSize(1);
        assertThat(familyTokens.get(0).isRevoked()).isTrue();

        // Other family remains active
        RefreshToken other = refreshTokenRepository.findByTokenHash(hash2).orElseThrow();
        assertThat(other.getId()).isEqualTo(activeInOtherFamily.getId());
        assertThat(other.isRevoked()).isFalse();

        // Cleanup removes expired token and old revoked token, leaving active token intact
        int deleted = refreshTokenRepository.deleteExpiredAndRevoked(now, now.minusSeconds(3600));
        assertThat(deleted).isEqualTo(2);
        assertThat(refreshTokenRepository.findByTokenHash(hash1)).isEmpty();
        assertThat(refreshTokenRepository.findByTokenHash(expiredHash)).isEmpty();
        assertThat(refreshTokenRepository.findByTokenHash(hash2)).isPresent();
    }
}
