package com.uit.se.doan2.edumate.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class JwtPropertiesTests {
    private static final String ISSUER = "unit-issuer";
    private static final String AUDIENCE = "unit-audience";
    private static final Duration TTL = Duration.ofMinutes(15);

    @Test
    void validConfigurationNeverSerializesSigningKey() {
        String key = signingKey(32);
        JwtProperties properties = new JwtProperties(key, ISSUER, AUDIENCE, TTL);
        assertThat(properties.secretBase64()).isEqualTo(key);
        assertThat(properties.toString()).contains("REDACTED").doesNotContain(key);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not-base64!", "YQ=="})
    void rejectsMissingMalformedAndShortKeysWithoutEchoingSecret(String secret) {
        assertThatThrownBy(() -> new JwtProperties(secret, ISSUER, AUDIENCE, TTL))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("JWT signing key must be valid base64 with at least 32 bytes");
    }

    @Test
    void requiresNonblankIssuerAudienceAndKey() {
        String key = signingKey(32);
        assertThatThrownBy(() -> new JwtProperties(null, ISSUER, AUDIENCE, TTL))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtProperties(key, " ", AUDIENCE, TTL))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtProperties(key, ISSUER, " ", TTL))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void permitsWholeSecondTtlUpToThirtyMinutes() {
        String key = signingKey(32);
        assertThat(new JwtProperties(key, ISSUER, AUDIENCE, Duration.ofSeconds(1)).accessTokenTtl())
                .isEqualTo(Duration.ofSeconds(1));
        assertThat(new JwtProperties(key, ISSUER, AUDIENCE, Duration.ofMinutes(30)).accessTokenTtl())
                .isEqualTo(Duration.ofMinutes(30));
        for (Duration invalid : List.of(Duration.ZERO, Duration.ofSeconds(-1), Duration.ofMinutes(31),
                Duration.ofMillis(1500))) {
            assertThatThrownBy(() -> new JwtProperties(key, ISSUER, AUDIENCE, invalid))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> new JwtProperties(key, ISSUER, AUDIENCE, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"*", "https://*.example.test", "https://example.test/path", "ftp://example.test",
        "https://user@example.test", "https://example.test?query=value", "https://example.test#fragment",
        "https://example.test:70000", "not an origin"})
    void corsRejectsNonexactOrMalformedOrigins(String origin) {
        assertThatThrownBy(() -> new CorsProperties(List.of(origin)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void corsDefaultsClosedAndAcceptsExactHttpOrigins() {
        assertThat(new CorsProperties(null).allowedOrigins()).isEmpty();
        assertThat(new CorsProperties(List.of("")).allowedOrigins()).isEmpty();
        List<String> origins = List.of("https://example.test", "http://localhost:3000");
        assertThat(new CorsProperties(origins).allowedOrigins()).containsExactlyElementsOf(origins);
    }

    private String signingKey(int bytes) {
        byte[] key = new byte[bytes];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }
}
