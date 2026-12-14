package com.uit.se.doan2.edumate.availability.domain.entity;

import java.time.Instant;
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

@Entity
@Table(name = "manual_override_audit")
public class ManualOverrideAudit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "owner_id", nullable = false, updatable = false)
    private Long ownerId;
    @Column(name = "actor_id", nullable = false, updatable = false)
    private Long actorId;
    @Column(name = "busy_block_id", nullable = false, updatable = false)
    private Long busyBlockId;
    @Column(nullable = false, updatable = false, length = 32)
    private String action;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "details_json", nullable = false, updatable = false, columnDefinition = "json")
    private String detailsJson;
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ManualOverrideAudit() { }

    public ManualOverrideAudit(long owner, long actor, long blockId, String detailsJson) {
        if (owner <= 0 || owner != actor || blockId <= 0 || detailsJson == null || detailsJson.isBlank()) {
            throw new IllegalArgumentException("Invalid audit");
        }
        ownerId = owner;
        actorId = actor;
        busyBlockId = blockId;
        action = "BUSY_BLOCK_OVERLAP";
        this.detailsJson = detailsJson;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
