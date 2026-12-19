package com.uit.se.doan2.edumate.security;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.refresh-token")
public record RefreshTokenProperties(Duration ttl, boolean secureCookie) {
    public RefreshTokenProperties {
        if (ttl == null || ttl.compareTo(Duration.ofMinutes(1)) < 0
                || ttl.compareTo(Duration.ofDays(30)) > 0) {
            throw new IllegalArgumentException("Refresh token lifetime must be between 1 minute and 30 days");
        }
    }
}
