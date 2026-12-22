package com.uit.se.doan2.edumate.task.domain;

import java.time.Instant;
import java.util.Set;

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
@Table(name = "academic_task")
public class AcademicTask {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private Long ownerId;

    @Column(name = "course_id", nullable = false)
    private Long courseId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 16)
    private String type;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "deadline_at", nullable = false)
    private Instant deadlineAt;

    @Column(name = "estimated_minutes", nullable = false)
    private int estimatedMinutes;

    @Column(name = "remaining_minutes", nullable = false)
    private int remainingMinutes;

    @Column(name = "importance_tenths", nullable = false)
    private byte importanceTenths;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "completed_at")
    private Instant completedAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "archived_at")
    private Instant archivedAt;

    protected AcademicTask() {}

    public AcademicTask(
            long ownerId,
            long courseId,
            String title,
            String type,
            Instant deadlineAt,
            int estimatedMinutes,
            byte importanceTenths) {
        this.ownerId = ownerId;
        update(courseId, title, type, deadlineAt, estimatedMinutes, importanceTenths);
    }

    public void update(
            long courseId,
            String title,
            String type,
            Instant deadlineAt,
            int estimatedMinutes,
            byte importanceTenths) {
        validateIdentity(courseId, title, type);
        validateEffort(deadlineAt, estimatedMinutes, importanceTenths);
        if (archivedAt != null || completedAt != null) {
            throw new IllegalArgumentException("Invalid task state");
        }
        if (this.estimatedMinutes != 0
                && this.estimatedMinutes != estimatedMinutes
                && remainingMinutes != this.estimatedMinutes) {
            throw new IllegalStateException("Estimate cannot change after credit");
        }
        if (this.estimatedMinutes != estimatedMinutes) {
            remainingMinutes = estimatedMinutes;
        }
        this.courseId = courseId;
        this.title = title;
        this.type = type;
        this.deadlineAt = deadlineAt;
        this.estimatedMinutes = estimatedMinutes;
        this.importanceTenths = importanceTenths;
    }

    private void validateIdentity(long courseId, String title, String type) {
        if (invalidOwnerOrCourse(courseId)
                || title == null
                || title.isBlank()
                || title.length() > 200
                || type == null
                || !Set.of("ASSIGNMENT", "PROJECT", "EXAM_PREP", "OTHER").contains(type)) {
            throw new IllegalArgumentException("Invalid task identity");
        }
    }

    private boolean invalidOwnerOrCourse(long courseId) {
        return ownerId == null || ownerId <= 0 || courseId <= 0;
    }

    private void validateEffort(Instant deadlineAt, int estimatedMinutes, byte importanceTenths) {
        if (deadlineAt == null
                || estimatedMinutes <= 0
                || importanceTenths < 10
                || importanceTenths > 50) {
            throw new IllegalArgumentException("Invalid task effort");
        }
    }

    public void complete(Instant now) {
        if (archivedAt != null || completedAt != null || now == null) {
            throw new IllegalStateException();
        }
        remainingMinutes = 0;
        completedAt = now;
    }

    /** Credits only outstanding effort, while preserving actual minutes in the ledger. */
    public int creditProgress(int actualMinutes, Instant now) {
        if (actualMinutes < 0 || now == null) {
            throw new IllegalStateException("Invalid task state or progress");
        }
        int credited = Math.min(actualMinutes, remainingMinutes);
        remainingMinutes -= credited;
        if (remainingMinutes == 0 && completedAt == null) {
            completedAt = now;
        }
        return credited;
    }

    public void archive(Instant now) {
        if (archivedAt != null || now == null) {
            throw new IllegalStateException();
        }
        archivedAt = now;
    }

    public String status(Instant now) {
        if (completedAt != null) {
            return "COMPLETED";
        }
        if (deadlineAt.isBefore(now)) {
            return "OVERDUE";
        }
        return remainingMinutes < estimatedMinutes ? "IN_PROGRESS" : "PENDING";
    }
}
