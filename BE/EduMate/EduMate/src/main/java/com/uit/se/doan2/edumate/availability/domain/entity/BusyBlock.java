package com.uit.se.doan2.edumate.availability.domain.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@lombok.Getter
@Entity
@Table(name = "busy_block")
public class BusyBlock {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "owner_id", nullable = false, updatable = false)
    private Long ownerId;
    @Column(nullable = false, length = 160)
    private String title;
    @Column(nullable = false, length = 16)
    private String kind;
    @JdbcTypeCode(SqlTypes.SMALLINT)
    private Integer weekday;
    @Column(name = "local_date")
    private LocalDate localDate;
    @Column(name = "start_minute", nullable = false)
    private short startMinute;
    @Column(name = "end_minute", nullable = false)
    private short endMinute;
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "archived_at")
    private Instant archivedAt;
    @Column(name = "replan_one_off_create_version", updatable = false)
    private Long replanOneOffCreateVersion;

    protected BusyBlock() { }

    public void markOneOffCreated(long version) {
        if (!"ONE_OFF".equals(kind) || version < 1 || replanOneOffCreateVersion != null) {
            throw new IllegalStateException("Invalid one-off creation marker");
        }
        replanOneOffCreateVersion = version;
    }

    public BusyBlock(long owner, String title, String kind, Integer weekday, LocalDate localDate, int start, int end) {
        if (owner <= 0) {
            throw new IllegalArgumentException("Invalid owner");
        }
        ownerId = owner;
        update(title, kind, weekday, localDate, start, end);
    }

    public void update(String title, String kind, Integer weekday, LocalDate localDate, int start, int end) {
        if (archivedAt != null || !validTitle(title)
                || start < 0 || start >= end || end > 1440
                || !validSchedule(kind, weekday, localDate)) {
            throw new IllegalArgumentException("Invalid busy block");
        }
        this.title = title.trim();
        this.kind = kind;
        this.weekday = weekday;
        this.localDate = localDate;
        startMinute = (short) start;
        endMinute = (short) end;
        updatedAt = now();
    }

    private static boolean validTitle(String title) {
        return title != null && !title.isBlank() && title.trim().length() <= 160;
    }

    private static boolean validSchedule(String kind, Integer weekday, LocalDate date) {
        return "WEEKLY".equals(kind) && weekday != null && weekday >= 1 && weekday <= 7 && date == null
                || "ONE_OFF".equals(kind) && weekday == null && date != null;
    }

    public void archive() {
        if (archivedAt != null) {
            throw new IllegalStateException("Already archived");
        }
        archivedAt = now();
        updatedAt = archivedAt;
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
