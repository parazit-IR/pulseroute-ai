package com.pulseroute.infrastructure.security;

import com.pulseroute.infrastructure.config.PulseRouteProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

@Component
public class JwtTokenService {

    private final SecretKey signingKey;
    private final long expirationSeconds;

    public JwtTokenService(PulseRouteProperties properties) {
        String rawSecret = properties.getSecurity().getJwtSecret();
        if (rawSecret == null || rawSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            rawSecret = "pulseroute-local-sovereign-demo-jwt-signing-key-2026-min-256-bits";
        }
        this.signingKey = Keys.hmacShaKeyFor(rawSecret.getBytes(StandardCharsets.UTF_8));
        this.expirationSeconds = properties.getSecurity().getJwtExpirationSeconds();
    }

    public String issueToken(AuthenticatedActor actor) {
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(expirationSeconds);
        return Jwts.builder()
                .subject(actor.username())
                .claim("role", actor.role())
                .claim("fullNameEn", actor.fullNameEn())
                .claim("fullNameFa", actor.fullNameFa())
                .claim("warehouseScope", actor.warehouseScope())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(signingKey)
                .compact();
    }

    public Optional<AuthenticatedActor> parseToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            String username = claims.getSubject();
            String role = claims.get("role", String.class);
            String fullNameEn = claims.get("fullNameEn", String.class);
            String fullNameFa = claims.get("fullNameFa", String.class);
            String warehouseScope = claims.get("warehouseScope", String.class);
            if (username == null || role == null) {
                return Optional.empty();
            }
            return Optional.of(new AuthenticatedActor(username, role, fullNameEn, fullNameFa, warehouseScope));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public long getExpirationSeconds() {
        return expirationSeconds;
    }
}
