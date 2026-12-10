package com.uit.se.doan2.edumate.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

public class RequiredClaimsValidator implements OAuth2TokenValidator<Jwt> {
    private final JwtProperties properties;
    private final Clock clock;

    public RequiredClaimsValidator(JwtProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        try {
            if (!validIdentity(jwt) || !validTimes(jwt) || jwt.getAudience() == null
                    || !jwt.getAudience().contains(properties.audience())) {
                return invalid();
            }
            return OAuth2TokenValidatorResult.success();
        } catch (IllegalArgumentException | ClassCastException | ArithmeticException exception) {
            return invalid();
        }
    }

    private boolean validIdentity(Jwt jwt) {
        Object subject = jwt.getClaims().get("sub");
        Object identifier = jwt.getClaims().get("jti");
        if (!(subject instanceof String value) || !value.matches("[1-9][0-9]*")
                || Long.parseLong(value) <= 0 || !(identifier instanceof String tokenId)
                || !UUID.fromString(tokenId).toString().equals(tokenId)) {
            return false;
        }
        return validVersion(jwt.getClaims().get("ver"));
    }

    private boolean validVersion(Object version) {
        return (version instanceof Long || version instanceof Integer || version instanceof Short
                || version instanceof Byte) && ((Number) version).longValue() >= 0;
    }

    private boolean validTimes(Jwt jwt) {
        Instant issued = jwt.getIssuedAt();
        Instant expires = jwt.getExpiresAt();
        Instant now = clock.instant();
        return issued != null && expires != null && !issued.isAfter(now.plusSeconds(30))
                && expires.isAfter(issued)
                && Duration.between(issued, expires).compareTo(properties.accessTokenTtl()) <= 0
                && !expires.isBefore(now.minusSeconds(30))
                && (jwt.getNotBefore() == null || !jwt.getNotBefore().isAfter(now.plusSeconds(30)));
    }

    private OAuth2TokenValidatorResult invalid() {
        return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
    }
}
