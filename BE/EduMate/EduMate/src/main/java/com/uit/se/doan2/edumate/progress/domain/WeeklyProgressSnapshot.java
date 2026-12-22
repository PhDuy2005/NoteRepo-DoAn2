package com.uit.se.doan2.edumate.progress.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "weekly_progress_snapshot")
public class WeeklyProgressSnapshot {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_id", nullable = false)
    private Long ownerId;

    @Column(name = "plan_id", nullable = false)
    private Long planId;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "as_of", nullable = false)
    private Instant asOf;

    @Column(name = "ledger_version", nullable = false)
    private long ledgerVersion;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "snapshot_json", nullable = false, columnDefinition = "json")
    private String snapshotJson;

    protected WeeklyProgressSnapshot() {}

    public WeeklyProgressSnapshot(long ownerId, long planId, Instant asOf, long ledgerVersion, String snapshotJson) {
        this.ownerId = ownerId;
        this.planId = planId;
        this.asOf = asOf;
        this.ledgerVersion = ledgerVersion;
        this.snapshotJson = snapshotJson;
    }
}
