package com.uit.se.doan2.edumate.planning.engine;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/** Immutable inputs; all local timestamps use zone, and unavailable includes sleep. */
public record PlanningSnapshot(long ownerId, LocalDate weekStart, LocalDateTime cutoff, ZoneId zone,
        String rulesVersion, int dailyCapMinutes, int preferredDurationMinutes, String preferredPeriod,
        List<Interval> unavailable, List<TaskDemand> tasks, List<Allocation> protectedAllocations) {
    public PlanningSnapshot {
        java.util.Objects.requireNonNull(weekStart);
        java.util.Objects.requireNonNull(cutoff);
        java.util.Objects.requireNonNull(zone);
        java.util.Objects.requireNonNull(rulesVersion);
        java.util.Objects.requireNonNull(preferredPeriod);
        unavailable = List.copyOf(unavailable);
        tasks = List.copyOf(tasks);
        protectedAllocations = List.copyOf(protectedAllocations);
        if (ownerId <= 0 || weekStart.getDayOfWeek() != java.time.DayOfWeek.MONDAY
                || dailyCapMinutes <= 0 || preferredDurationMinutes <= 0 || rulesVersion.isBlank()) {
            throw new IllegalArgumentException("Invalid snapshot metadata");
        }
    }
    public record Interval(LocalDateTime start, LocalDateTime end) {
        public Interval {
            java.util.Objects.requireNonNull(start);
            java.util.Objects.requireNonNull(end);
            if (!start.isBefore(end)) {
                throw new IllegalArgumentException("Invalid interval");
            }
        }
    }
    public record TaskDemand(long id, long ownerId, LocalDateTime deadline, int importance,
            int remainingMinutes, int reservedOtherWeeksMinutes) {
        public TaskDemand {
            java.util.Objects.requireNonNull(deadline);
            if (id <= 0 || ownerId <= 0 || remainingMinutes < 0 || reservedOtherWeeksMinutes < 0) {
                throw new IllegalArgumentException("Invalid demand");
            }
        }
    }
    public record Allocation(long id, long taskId, LocalDateTime start, LocalDateTime end,
            boolean pinned, boolean checkedIn) {
        public Allocation {
            java.util.Objects.requireNonNull(start);
            java.util.Objects.requireNonNull(end);
            if (id <= 0 || taskId <= 0 || !start.isBefore(end)) {
                throw new IllegalArgumentException("Invalid allocation");
            }
        }
    }
}
