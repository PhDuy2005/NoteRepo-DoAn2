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
@org.hibernate.annotations.Immutable
@Table(name = "manual_override_audit")
public class ManualOverrideAudit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "owner_id", nullable = false, updatable = false)
    private Long ownerId;
    @Column(name = "actor_id", nullable = false, updatable = false)
    private Long actorId;
    @Column(name = "busy_block_id", updatable = false)
    private Long busyBlockId;
    @Column(name = "allocation_id", updatable = false)
    private Long allocationId;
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
        if (createdAt == null) {
            createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        }
    }

    public static ManualOverrideAudit forSession(long owner, long allocationId, String details, Instant now) {
        if (owner <= 0 || allocationId <= 0 || details == null || details.isBlank() || now == null) {
            throw new IllegalArgumentException("Invalid session override audit");
        }
        var audit = new ManualOverrideAudit();
        audit.ownerId = owner;
        audit.actorId = owner;
        audit.allocationId = allocationId;
        audit.detailsJson = details;
        audit.action = "SESSION_BUSY_OVERRIDE";
        audit.createdAt = now.truncatedTo(ChronoUnit.MICROS);
        return audit;
    }

    public String action() {
        return action;
    }

    public String detailsJson() {
        return detailsJson;
    }
}
