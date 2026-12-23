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
@Table(name = "weekly_study_plan")
public class WeeklyStudyPlan {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_id")
    private Long ownerId;

    @Column(name = "week_start")
    private LocalDate weekStart;

    @Column(name = "active_revision_id")
    private Long activeRevisionId;

    @Column(name = "draft_revision_id")
    private Long draftRevisionId;

    @Column(name = "next_revision_no")
    private int nextRevisionNo;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "created_at")
    private Instant createdAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "updated_at")
    private Instant updatedAt;

    protected WeeklyStudyPlan() {}

    public WeeklyStudyPlan(long ownerId, LocalDate weekStart, Instant now) {
        if (ownerId <= 0
                || weekStart == null
                || weekStart.getDayOfWeek() != java.time.DayOfWeek.MONDAY
                || now == null) {
            throw new IllegalArgumentException("Invalid weekly plan");
        }
        this.ownerId = ownerId;
        this.weekStart = weekStart;
        this.nextRevisionNo = 1;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void publishDraft(long revisionId, Instant now) {
        if (revisionId <= 0 || now == null) {
            throw new IllegalArgumentException("Invalid draft");
        }
        draftRevisionId = revisionId;
        updatedAt = now;
    }

    public void applyDraft(long revisionId, Instant now) {
        if (revisionId <= 0
                || now == null
                || !java.util.Objects.equals(draftRevisionId, revisionId)) {
            throw new IllegalStateException("Draft is no longer current");
        }
        activeRevisionId = revisionId;
        draftRevisionId = null;
        updatedAt = now;
    }

    public void replaceActive(long revisionId, Instant now) {
        if (activeRevisionId == null || revisionId <= 0 || now == null) {
            throw new IllegalStateException("Missing active revision or replacement");
        }
        activeRevisionId = revisionId;
        updatedAt = now;
    }

    public void clearDraft(long revisionId, Instant now) {
        if (now == null || !java.util.Objects.equals(draftRevisionId, revisionId)) {
            throw new IllegalStateException("Draft is no longer current");
        }
        draftRevisionId = null;
        updatedAt = now;
    }

    public int reserveRevisionNumber(Instant now) {
        if (now == null) {
            throw new IllegalArgumentException("Missing timestamp");
        }
        updatedAt = now;
        return nextRevisionNo++;
    }
}
