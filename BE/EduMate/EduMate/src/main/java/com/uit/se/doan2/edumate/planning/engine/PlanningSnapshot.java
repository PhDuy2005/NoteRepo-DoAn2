package com.uit.se.doan2.edumate.planning.engine;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

/** Immutable inputs; all local timestamps use zone, and unavailable includes sleep. */
public record PlanningSnapshot(long ownerId, LocalDate weekStart, LocalDateTime cutoff, ZoneId zone,
        String rulesVersion, int dailyCapMinutes, int preferredDurationMinutes, String preferredPeriod,
        List<Interval> unavailable, List<TaskDemand> tasks, List<Allocation> protectedAllocations,
        Map<Long, Long> preservedOverrideOrigins, List<Allocation> exactBusyOverrides) {
    public PlanningSnapshot(long ownerId, LocalDate weekStart, LocalDateTime cutoff, ZoneId zone,
            String rulesVersion, int dailyCapMinutes, int preferredDurationMinutes, String preferredPeriod,
            List<Interval> unavailable, List<TaskDemand> tasks, List<Allocation> protectedAllocations,
            Map<Long, Long> preservedOverrideOrigins) {
        this(ownerId, weekStart, cutoff, zone, rulesVersion, dailyCapMinutes, preferredDurationMinutes,
                preferredPeriod, unavailable, tasks, protectedAllocations, preservedOverrideOrigins, List.of());
    }
    public PlanningSnapshot(long ownerId, LocalDate weekStart, LocalDateTime cutoff, ZoneId zone,
            String rulesVersion, int dailyCapMinutes, int preferredDurationMinutes, String preferredPeriod,
            List<Interval> unavailable, List<TaskDemand> tasks, List<Allocation> protectedAllocations) {
        this(ownerId, weekStart, cutoff, zone, rulesVersion, dailyCapMinutes, preferredDurationMinutes,
                preferredPeriod, unavailable, tasks, protectedAllocations, Map.of());
    }

    public PlanningSnapshot {
        java.util.Objects.requireNonNull(weekStart);
        java.util.Objects.requireNonNull(cutoff);
        java.util.Objects.requireNonNull(zone);
        java.util.Objects.requireNonNull(rulesVersion);
        java.util.Objects.requireNonNull(preferredPeriod);
        unavailable = List.copyOf(unavailable);
        tasks = List.copyOf(tasks);
        protectedAllocations = List.copyOf(protectedAllocations);
        preservedOverrideOrigins = Map.copyOf(preservedOverrideOrigins);
        exactBusyOverrides = List.copyOf(exactBusyOverrides);
        if (ownerId <= 0 || weekStart.getDayOfWeek() != java.time.DayOfWeek.MONDAY
                || dailyCapMinutes <= 0 || preferredDurationMinutes <= 0 || rulesVersion.isBlank()) {
            throw new IllegalArgumentException("Invalid snapshot metadata");
        }
    }

    boolean allowsOriginalBusyOverride(Allocation allocation) {
        return allowsProtectedBusyOverride(allocation) || exactBusyOverrides.contains(allocation);
    }

    private boolean allowsProtectedBusyOverride(Allocation allocation) {
        return preservedOverrideOrigins.containsKey(allocation.id()) && protectedAllocations.contains(allocation);
    }

    /** Editable provider IDs are temporary until the server matches the candidate to the base. */
    boolean allowsCandidateBusyOverride(Allocation allocation) {
        return allowsProtectedBusyOverride(allocation)
                || exactBusyOverrides.stream().anyMatch(original -> original.taskId() == allocation.taskId()
                && original.start().equals(allocation.start()) && original.end().equals(allocation.end())
                && original.pinned() == allocation.pinned() && !allocation.checkedIn());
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
