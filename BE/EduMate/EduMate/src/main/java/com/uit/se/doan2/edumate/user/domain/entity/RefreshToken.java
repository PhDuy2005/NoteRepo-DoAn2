package com.uit.se.doan2.edumate.user.domain.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "auth_refresh_token")
public class RefreshToken {
    @Id
    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "session_id", nullable = false, updatable = false, length = 36)
    private String sessionId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private long userId;

    @Column(name = "token_version", nullable = false, updatable = false)
    private long tokenVersion;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private boolean rotated;

    protected RefreshToken() { }

    public RefreshToken(String tokenHash, String sessionId, long userId, long tokenVersion, Instant expiresAt) {
        this.tokenHash = tokenHash;
        this.sessionId = sessionId;
        this.userId = userId;
        this.tokenVersion = tokenVersion;
        this.expiresAt = expiresAt;
    }

    public boolean belongsTo(String expectedSessionId, User user, Instant now) {
        return sessionId.equals(expectedSessionId) && user.getId() == userId && user.isEnabled()
                && user.getTokenVersion() == tokenVersion && expiresAt.isAfter(now);
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public boolean isRotated() {
        return rotated;
    }

    public void markRotated() {
        rotated = true;
    }
}
