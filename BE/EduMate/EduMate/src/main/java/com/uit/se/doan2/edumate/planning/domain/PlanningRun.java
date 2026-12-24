package com.uit.se.doan2.edumate.planning.domain;

import java.time.Instant;
import java.time.LocalDate;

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
@Table(name = "planning_run")
public class PlanningRun {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private Long ownerId;

    @Column(name = "week_start", nullable = false, updatable = false)
    private LocalDate weekStart;

    @Column(name = "idempotency_key", nullable = false, updatable = false, length = 128)
    private String idempotencyKey;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(nullable = false, length = 16, updatable = false)
    private String mode = "GENERATE";

    @Column(name = "accepted_base_revision_id", updatable = false)
    private Long acceptedBaseRevisionId;

    @Column(name = "accepted_input_version", updatable = false)
    private Long acceptedInputVersion;

    @Column(name = "replan_outcome")
    private String replanOutcome;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "replan_warnings_json")
    private java.util.List<ReplanWarning> replanWarnings;

    public record ReplanWarning(String code, Long taskId, Long logicalSessionId,
            Instant startAt, Instant endAt, Integer unscheduledMinutes) {}

    @Column(name = "claim_token", length = 36)
    private String claimToken;

    @Column(name = "trace_correlation_id", updatable = false, length = 36)
    private String traceCorrelationId;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "lease_until")
    private Instant leaseUntil;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "deadline_at", nullable = false)
    private Instant deadlineAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "policy_json", updatable = false)
    private PlanningRunPolicy policy;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "claimed_at")
    private Instant claimedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "terminal_json")
    private PlanningRunTerminal terminal;

    @Column(name = "progress_seq")
    private Long progressSeq;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "progress_json")
    private PlanningRunProgress progress;

    @Column(name = "revision_id")
    private Long revisionId;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PlanningRun() {}

    public static PlanningRun queued(long owner, LocalDate week, String key, PlanningRunPolicy policy) {
        var run = queued(owner, week, key, policy.acceptedAt(), policy.executionDeadline());
        run.policy = policy;
        return run;
    }

    public static PlanningRun queued(long owner, LocalDate week, String key, PlanningRunPolicy policy,
            String mode, Long base, Long inputVersion) {
        var run = queued(owner, week, key, policy);
        run.mode = mode;
        run.acceptedBaseRevisionId = base;
        run.acceptedInputVersion = inputVersion;
        return run;
    }

    public void recordReplanResult(String outcome, java.util.List<ReplanWarning> warnings) {
        this.replanOutcome = outcome;
        this.replanWarnings = java.util.List.copyOf(warnings);
    }

    private static boolean invalidKey(String key) {
        return key == null || key.isBlank() || key.length() > 128;
    }

    private static boolean invalidDeadline(Instant now, Instant deadline) {
        return now == null || deadline == null || !deadline.isAfter(now);
    }

    public static PlanningRun queued(
            long owner, LocalDate week, String key, Instant now, Instant deadline) {
        if (owner <= 0 || week == null || invalidKey(key) || invalidDeadline(now, deadline)) {
            throw new IllegalArgumentException("Invalid planning run");
        }
        var run = new PlanningRun();
        run.ownerId = owner;
        run.weekStart = week;
        run.idempotencyKey = key;
        run.traceCorrelationId = java.util.UUID.randomUUID().toString();
        run.status = "QUEUED";
        run.createdAt = now;
        run.updatedAt = now;
        run.deadlineAt = deadline;
        return run;
    }
}
