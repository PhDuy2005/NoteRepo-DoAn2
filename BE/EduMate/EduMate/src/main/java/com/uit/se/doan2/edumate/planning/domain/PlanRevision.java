package com.uit.se.doan2.edumate.planning.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@lombok.Getter
@Entity
@Table(name = "plan_revision")
public class PlanRevision {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_id", updatable = false)
    private Long ownerId;

    @Column(name = "plan_id", updatable = false)
    private Long planId;

    @Column(name = "revision_no", updatable = false)
    private int revisionNo;

    @Column(name = "state")
    private String state;

    @Column(name = "source", updatable = false)
    private String source;

    @Column(name = "base_active_revision_id", updatable = false)
    private Long baseActiveRevisionId;

    @Column(name = "manual_parent_revision_id", updatable = false)
    private Long manualParentRevisionId;

    public void setManualParentRevisionId(long revisionId) {
        if (revisionId <= 0 || !"MANUAL_DRAFT".equals(source)) {
            throw new IllegalArgumentException("Invalid manual parent");
        }
        manualParentRevisionId = revisionId;
    }

    @Column(name = "manual_changed_logical_session_id")
    private Long manualChangedLogicalSessionId;

    public void recordManualChangedLogicalSessionId(Long sessionId) {
        if (!"MANUAL_DRAFT".equals(source) || (sessionId != null && sessionId <= 0)) {
            throw new IllegalArgumentException("Invalid manual change");
        }
        manualChangedLogicalSessionId = sessionId;
    }

    @Column(name = "input_version", updatable = false)
    private long inputVersion;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "cutoff_at", updatable = false)
    private Instant cutoffAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "applied_at")
    private Instant appliedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "summary_json", updatable = false, columnDefinition = "json")
    private String summaryJson;

    @Column(name = "rules_version", nullable = false, updatable = false, length = 64)
    private String rulesVersion;

    @Column(name = "zone_id", nullable = false, updatable = false, length = 64)
    private String zoneId;

    protected PlanRevision() {}

    public static PlanRevision draft(
            long ownerId,
            long planId,
            int revisionNo,
            String source,
            Long baseActiveRevisionId,
            long inputVersion,
            Instant cutoffAt,
            Instant createdAt,
            String summaryJson,
            String rulesVersion,
            String zoneId) {
        validateIdentity(ownerId, planId, revisionNo, inputVersion);
        validateMetadata(source, cutoffAt, createdAt, rulesVersion, zoneId);
        PlanRevision revision = new PlanRevision();
        revision.ownerId = ownerId;
        revision.planId = planId;
        revision.revisionNo = revisionNo;
        revision.state = "DRAFT";
        revision.source = source;
        revision.baseActiveRevisionId = baseActiveRevisionId;
        revision.inputVersion = inputVersion;
        revision.cutoffAt = cutoffAt;
        revision.createdAt = createdAt;
        revision.summaryJson = summaryJson;
        revision.rulesVersion = rulesVersion;
        revision.zoneId = zoneId;
        return revision;
    }

    public void discard() {
        if (!"DRAFT".equals(state)) {
            throw new IllegalStateException("Not draft");
        }
        state = "DISCARDED";
    }

    public void apply(Instant now) {
        if (!"DRAFT".equals(state) || now == null) {
            throw new IllegalStateException("Not applicable draft");
        }
        state = "ACTIVE";
        appliedAt = now;
    }

    public void supersede() {
        if (!"ACTIVE".equals(state) && !"DRAFT".equals(state)) {
            throw new IllegalStateException("Not active or draft");
        }
        state = "SUPERSEDED";
    }

    private static void validateIdentity(
            long ownerId, long planId, int revisionNo, long inputVersion) {
        if (ownerId <= 0 || planId <= 0 || revisionNo <= 0 || inputVersion < 0) {
            throw new IllegalArgumentException("Invalid revision identity");
        }
    }

    private static void validateMetadata(
            String source,
            Instant cutoffAt,
            Instant createdAt,
            String rulesVersion,
            String zoneId) {
        if (cutoffAt == null
                || createdAt == null
                || rulesVersion == null
                || rulesVersion.isBlank()
                || zoneId == null
                || zoneId.isBlank()
                || !java.util.Set.of("GENERATE", "REPLAN", "MANUAL_DRAFT", "MANUAL_ACTIVE")
                        .contains(source)) {
            throw new IllegalArgumentException("Invalid revision metadata");
        }
        java.time.ZoneId.of(zoneId);
    }
}
