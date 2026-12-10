package com.uit.se.doan2.edumate.security;

import java.time.Duration;
import java.util.Base64;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.jwt")
public record JwtProperties(String secretBase64, String issuer, String audience, Duration accessTokenTtl) {
    public JwtProperties {
        if (secretBase64 == null || issuer == null || issuer.isBlank() || audience == null || audience.isBlank()) {
            throw new IllegalArgumentException("JWT configuration is required");
        }
        try {
            if (Base64.getDecoder().decode(secretBase64).length < 32) {
                throw new IllegalArgumentException("JWT signing key must contain at least 32 bytes");
            }
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("JWT signing key must be valid base64 with at least 32 bytes");
        }
        if (accessTokenTtl == null || accessTokenTtl.isNegative() || accessTokenTtl.isZero()
                || accessTokenTtl.compareTo(Duration.ofMinutes(30)) > 0
                || accessTokenTtl.getNano() != 0) {
            throw new IllegalArgumentException("JWT TTL must be a positive whole number of seconds up to 30 minutes");
        }
    }

    @Override
    public String toString() {
        return "JwtProperties[REDACTED]";
    }
}
