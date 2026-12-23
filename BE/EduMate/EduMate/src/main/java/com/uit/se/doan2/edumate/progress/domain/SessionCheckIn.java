package com.uit.se.doan2.edumate.progress.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@lombok.Getter
@Entity
@Immutable
@Table(name = "session_check_in")
public class SessionCheckIn {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_id", nullable = false)
    private Long ownerId;

    @Column(name = "plan_id", nullable = false)
    private Long planId;

    @Column(name = "logical_session_id", nullable = false)
    private Long logicalSessionId;

    @Column(name = "executed_allocation_id", nullable = false)
    private Long executedAllocationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private SessionOutcome outcome;

    @Column(name = "actual_minutes", nullable = false)
    private int actualMinutes;

    @Column(name = "credited_minutes", nullable = false)
    private int creditedMinutes;

    @Column(name = "remaining_before", nullable = false)
    private int remainingBefore;

    @Column(name = "remaining_after", nullable = false)
    private int remainingAfter;

    @Column(length = 500)
    private String note;

    @Column(name = "reported_remaining_minutes")
    private Integer reportedRemainingMinutes;

    @Column(name = "input_version", nullable = false)
    private long inputVersion;

    @Column(name = "ledger_version", nullable = false)
    private long ledgerVersion;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    protected SessionCheckIn() {}

    public SessionCheckIn(com.uit.se.doan2.edumate.planning.domain.PlanSession executed,
            SessionOutcome outcome, int actualMinutes, int creditedMinutes, int remainingBefore,
            Integer reportedRemainingMinutes, String note, long inputVersion,
            long ledgerVersion, Instant recordedAt) {
        if (actualMinutes < creditedMinutes || creditedMinutes < 0 || remainingBefore < creditedMinutes
                || inputVersion < 0 || ledgerVersion < 1 || recordedAt == null) {
            throw new IllegalArgumentException("Invalid progress ledger entry");
        }
        this.ownerId = executed.getOwnerId();
        this.planId = executed.getPlanId();
        this.logicalSessionId = executed.getLogicalSessionId();
        this.executedAllocationId = executed.getId();
        this.outcome = java.util.Objects.requireNonNull(outcome);
        this.actualMinutes = actualMinutes;
        this.creditedMinutes = creditedMinutes;
        this.remainingBefore = remainingBefore;
        this.remainingAfter = remainingBefore - creditedMinutes;
        this.reportedRemainingMinutes = reportedRemainingMinutes;
        this.note = note;
        this.inputVersion = inputVersion;
        this.ledgerVersion = ledgerVersion;
        this.recordedAt = recordedAt;
    }
}
