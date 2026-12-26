package com.aman.LibraryManagementSystem.security;

import com.aman.LibraryManagementSystem.entity.User;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private final JwtEncoder jwtEncoder;

    @Value("${jwt.expiration:900000}")
    private long jwtExpiration;

    @Value("${jwt.issuer:library-management-system}")
    private String jwtIssuer;

    @Value("${jwt.audience:library-management-api}")
    private String jwtAudience;

    public JwtService(JwtEncoder jwtEncoder) {
        this.jwtEncoder = jwtEncoder;
    }

    public long getExpirationSeconds() {
        return jwtExpiration / 1000L;
    }

    public String generateToken(User user) {

        Instant now = Instant.now();

        JwtClaimsSet claims =
                JwtClaimsSet.builder()
                        .id(UUID.randomUUID().toString())
                        .issuer(jwtIssuer)
                        .audience(List.of(jwtAudience))
                        .subject(user.getEmail())
                        .claim("userId", user.getId())
                        .claim("name", user.getName())
                        .claim("role", user.getRole().name())
                        .issuedAt(now)
                        .expiresAt(now.plusMillis(jwtExpiration))
                        .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();

        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
