package com.uit.se.doan2.edumate.profile;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "student_profile")
public class StudentProfile {
    @Id
    @Column(name = "user_id")
    Long userId;
    @Column(name = "full_name", nullable = false, length = 120)
    String fullName;
    @Column(name = "student_code", length = 32)
    String studentCode;
    @Column(length = 120)
    String major;
    @Column(length = 1000)
    String notes;
    @Column(name = "zone_id", nullable = false, length = 64)
    String timezone;
    @Column(name = "target_session_minutes", nullable = false)
    short targetSessionMinutes;
    @Column(name = "max_daily_minutes", nullable = false)
    short maxDailyMinutes;
    @Column(name = "preferred_period", nullable = false, length = 16)
    String preferredPeriod;
    @Column(name = "input_version", nullable = false)
    long inputVersion;
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "created_at", nullable = false, updatable = false)
    Instant createdAt;
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "updated_at", nullable = false)
    Instant updatedAt;

    protected StudentProfile() { }

    StudentProfile(long owner, ProfileValues profile) {
        userId = owner;
        applyValues(profile);
    }

    void update(ProfileValues profile) {
        applyValues(profile);
        inputVersion = Math.incrementExact(inputVersion);
        updatedAt = now();
    }

    private void applyValues(ProfileValues profile) {
        fullName = profile.fullName();
        studentCode = profile.studentCode();
        major = profile.major();
        notes = profile.notes();
        timezone = profile.timezone();
        targetSessionMinutes = (short) profile.targetSessionMinutes();
        maxDailyMinutes = (short) profile.maxDailyMinutes();
        preferredPeriod = profile.preferredPeriod();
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
