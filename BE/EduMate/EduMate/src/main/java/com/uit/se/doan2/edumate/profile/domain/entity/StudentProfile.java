package com.uit.se.doan2.edumate.profile.domain.entity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.uit.se.doan2.edumate.profile.domain.ProfileValues;

@lombok.Getter
@Entity
@Table(name = "student_profile")
public class StudentProfile {
    @Id
    @Column(name = "user_id")
    private Long userId;
    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;
    @Column(name = "student_code", length = 32)
    private String studentCode;
    @Column(length = 120)
    private String major;
    @Column(length = 1000)
    private String notes;
    @Column(name = "zone_id", nullable = false, length = 64)
    private String timezone;
    @Column(name = "target_session_minutes", nullable = false)
    private short targetSessionMinutes;
    @Column(name = "max_daily_minutes", nullable = false)
    private short maxDailyMinutes;
    @Column(name = "preferred_period", nullable = false, length = 16)
    private String preferredPeriod;
    @Column(name = "sleep_start_minute", nullable = false)
    private short sleepStartMinute;
    @Column(name = "wake_minute", nullable = false)
    private short wakeMinute;
    @Column(name = "input_version", nullable = false)
    private long inputVersion;
    @Column(name = "ledger_version", nullable = false)
    private long ledgerVersion;
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StudentProfile() { }

    public StudentProfile(long owner, ProfileValues profile) {
        if (owner <= 0) {
            throw new IllegalArgumentException("Invalid owner");
        }
        userId = owner;
        applyValues(profile);
    }

    public void update(ProfileValues profile) {
        long nextVersion = Math.incrementExact(inputVersion);
        applyValues(profile);
        inputVersion = nextVersion;
        updatedAt = now();
    }

    public void bumpInputVersion() {
        inputVersion = Math.incrementExact(inputVersion);
        updatedAt = now();
    }

    public void recordProgress() {
        ledgerVersion = Math.incrementExact(ledgerVersion);
        bumpInputVersion();
    }

    private void applyValues(ProfileValues profile) {
        java.util.Objects.requireNonNull(profile, "profile");
        fullName = profile.fullName();
        studentCode = profile.studentCode();
        major = profile.major();
        notes = profile.notes();
        timezone = profile.timezone();
        targetSessionMinutes = (short) profile.targetSessionMinutes();
        maxDailyMinutes = (short) profile.maxDailyMinutes();
        preferredPeriod = profile.preferredPeriod();
        sleepStartMinute = (short) profile.sleepStartMinute();
        wakeMinute = (short) profile.wakeMinute();
    }

    @PrePersist
    void onCreate() {
        createdAt = now();
        updatedAt = createdAt;
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

}
