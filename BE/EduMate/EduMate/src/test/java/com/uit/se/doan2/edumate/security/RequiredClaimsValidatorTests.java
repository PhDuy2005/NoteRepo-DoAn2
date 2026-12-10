package com.uit.se.doan2.edumate.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jwt.Jwt;

class RequiredClaimsValidatorTests {
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final String AUDIENCE = "unit-api";
    private static final String SUBJECT = "sub";
    private static final String VERSION = "ver";
    private static final String EXPIRY = "exp";
    private static final String ISSUED_AT = "iat";
    private static final String AUDIENCE_CLAIM = "aud";
    private static final String TOKEN_ID = "jti";
    private final RequiredClaimsValidator validator = new RequiredClaimsValidator(
            new JwtProperties(Base64.getEncoder().encodeToString(new byte[32]), "unit", AUDIENCE,
                    Duration.ofMinutes(15)), Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void expiryAllowsExactlyThirtySecondsOfClockSkew() {
        Map<String, Object> claims = validClaims();
        claims.put(ISSUED_AT, NOW.minusSeconds(900));
        claims.put(EXPIRY, NOW.minusSeconds(30));
        assertThat(validator.validate(token(claims)).hasErrors()).isFalse();
        claims.put(EXPIRY, NOW.minusSeconds(31));
        assertThat(validator.validate(token(claims)).hasErrors()).isTrue();
    }

    @Test
    void futureIssuedAtAllowsExactlyThirtySecondsOfClockSkew() {
        Map<String, Object> claims = validClaims();
        claims.put(ISSUED_AT, NOW.plusSeconds(30));
        assertThat(validator.validate(token(claims)).hasErrors()).isFalse();
        claims.put(ISSUED_AT, NOW.plusSeconds(31));
        assertThat(validator.validate(token(claims)).hasErrors()).isTrue();
    }

    @Test
    void futureNotBeforeAllowsExactlyThirtySecondsOfClockSkew() {
        Map<String, Object> claims = validClaims();
        claims.put("nbf", NOW.plusSeconds(30));
        assertThat(validator.validate(token(claims)).hasErrors()).isFalse();
        claims.put("nbf", NOW.plusSeconds(31));
        assertThat(validator.validate(token(claims)).hasErrors()).isTrue();
    }

    @Test
    void tokenCannotOutliveConfiguredLifetime() {
        Map<String, Object> claims = validClaims();
        assertThat(validator.validate(token(claims)).hasErrors()).isFalse();
        claims.put(EXPIRY, NOW.plusSeconds(901));
        assertThat(validator.validate(token(claims)).hasErrors()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {SUBJECT, TOKEN_ID, ISSUED_AT, EXPIRY, "ver", AUDIENCE_CLAIM})
    void requiredClaimsCannotBeOmitted(String name) {
        Map<String, Object> claims = validClaims();
        claims.remove(name);
        assertThat(validator.validate(token(claims)).hasErrors()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "01", "+1", " 1", "9223372036854775808", "not-an-id"})
    void subjectMustBeCanonicalPositiveLong(String subject) {
        Map<String, Object> claims = validClaims();
        claims.put(SUBJECT, subject);
        assertThat(validator.validate(token(claims)).hasErrors()).isTrue();
    }

    @Test
    void tokenVersionRequiresIntegralNonnegativeValue() {
        Map<String, Object> claims = validClaims();
        for (Object invalid : List.of(-1L, 0.5, "0", true)) {
            claims.put(VERSION, invalid);
            assertThat(validator.validate(token(claims)).hasErrors()).as("version %s", invalid).isTrue();
        }
        claims.put(VERSION, Long.MAX_VALUE);
        assertThat(validator.validate(token(claims)).hasErrors()).isFalse();
    }

    @Test
    void audienceAndIdentifierAreValidated() {
        Map<String, Object> claims = validClaims();
        claims.put(AUDIENCE_CLAIM, List.of("another-api"));
        assertThat(validator.validate(token(claims)).hasErrors()).isTrue();
        claims.put(AUDIENCE_CLAIM, List.of(AUDIENCE));
        claims.put(TOKEN_ID, "1-1-1-1-1");
        assertThat(validator.validate(token(claims)).hasErrors()).isTrue();
    }

    @Test
    void identityClaimsRejectUnexpectedTypesWithStableTokenError() {
        Map<String, Object> claims = validClaims();
        claims.put(SUBJECT, List.of("1"));
        assertThat(validator.validate(token(claims)).getErrors())
                .extracting(error -> error.getErrorCode()).containsExactly("invalid_token");
        claims.put(SUBJECT, "1");
        claims.put(TOKEN_ID, 7L);
        assertThat(validator.validate(token(claims)).hasErrors()).isTrue();
    }

    private Map<String, Object> validClaims() {
        Map<String, Object> claims = new HashMap<>();
        claims.put(SUBJECT, "1");
        claims.put(AUDIENCE_CLAIM, List.of(AUDIENCE));
        claims.put(TOKEN_ID, UUID.randomUUID().toString());
        claims.put(ISSUED_AT, NOW);
        claims.put(EXPIRY, NOW.plusSeconds(900));
        claims.put(VERSION, 0L);
        return claims;
    }

    private Jwt token(Map<String, Object> claims) {
        return Jwt.withTokenValue("unit-token").header("alg", "HS256")
                .claims(values -> values.putAll(claims)).build();
    }
}
