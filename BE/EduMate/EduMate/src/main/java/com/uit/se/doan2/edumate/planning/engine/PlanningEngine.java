package com.uit.se.doan2.edumate.planning.engine;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Interval;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.TaskDemand;

/** Pure planning and validation; no allocation credits task effort. */
public final class PlanningEngine {
    public static final String RULES_VERSION = "W5-1";
    public static final Comparator<TaskDemand> PRIORITY = Comparator.comparing(TaskDemand::deadline)
            .thenComparing(Comparator.comparingInt(TaskDemand::importance).reversed())
            .thenComparingLong(TaskDemand::id);

    private PlanningEngine() { }

    public record Finding(String rule, String code, String evidence,
            @com.fasterxml.jackson.annotation.JsonIgnore Long relatedAllocationId) {
        public Finding(String rule, String code, String evidence) {
            this(rule, code, evidence, null);
        }
    }
    public record Result(String rulesVersion, List<Allocation> allocations, List<Finding> warnings,
            List<Finding> violations) {
        public Result {
            allocations = List.copyOf(allocations);
            warnings = List.copyOf(warnings);
            violations = List.copyOf(violations);
        }
        public boolean valid() {
            return violations.isEmpty();
        }
    }

    /** Produce a deterministic proposal and run exactly the public validator on it. */
    public static Result generate(PlanningSnapshot snapshot) {
        return generate(snapshot, ignored -> { });
    }

    public static Result generate(PlanningSnapshot snapshot, java.util.function.Consumer<Result> observer) {
        List<Allocation> base = new ArrayList<>(snapshot.protectedAllocations());
        List<Finding> errors = structural(snapshot, base);
        if (!errors.isEmpty()) {
            return new Result(snapshot.rulesVersion(), List.of(), List.of(), errors);
        }
        List<Allocation> proposal = PlanningFallback.baseline(snapshot);
        Result validated = validate(snapshot, proposal);
        observer.accept(validated);
        return validated.valid() ? validated
                : new Result(snapshot.rulesVersion(), List.of(), validated.warnings(), validated.violations());
    }

    /** Validate an exact candidate, including the fallback priority vector. */
    public static Result validate(PlanningSnapshot snapshot, List<Allocation> candidate) {
        return validate(snapshot, candidate, snapshot::allowsCandidateBusyOverride);
    }

    /** Once IDs are assigned, only the original allocation can use its BUSY waiver. */
    public static Result validatePersisted(PlanningSnapshot snapshot, List<Allocation> allocations) {
        return validate(snapshot, allocations, snapshot::allowsOriginalBusyOverride);
    }

    private static Result validate(PlanningSnapshot snapshot, List<Allocation> candidate,
            Predicate<Allocation> busyOverride) {
        List<Allocation> copy = List.copyOf(candidate);
        List<Finding> errors = structural(snapshot, copy, false, busyOverride, Set.of());
        if (errors.isEmpty()) {
            checkPriority(snapshot, copy, PlanningFallback.baseline(snapshot), errors);
        }
        return new Result(snapshot.rulesVersion(), copy, warnings(snapshot, copy), errors);
    }

    static List<Finding> structural(PlanningSnapshot s, List<Allocation> candidate) {
        return structural(s, candidate, false, s::allowsCandidateBusyOverride, Set.of());
    }

    /** Apply strict hard constraints to an isolated candidate without ranking it against fallback. */
    public static List<Finding> structuralViolations(PlanningSnapshot snapshot, List<Allocation> candidate) {
        return List.copyOf(structural(snapshot, candidate));
    }

    public static Result validateManual(PlanningSnapshot snapshot, List<Allocation> candidate,
            Set<Long> authorizedBusyOverrides) {
        return validateManual(snapshot, candidate, authorizedBusyOverrides, Set.of());
    }

    public static Result validateManual(PlanningSnapshot snapshot, List<Allocation> candidate,
            Set<Long> authorizedBusyOverrides, Set<Long> historicalEdits) {
        var warnings = new ArrayList<>(warnings(snapshot, candidate));
        SessionSpacing.check(candidate, a -> historical(snapshot, a), SessionSpacing.Mode.MANUAL_WARNING, warnings);
        return new Result(snapshot.rulesVersion(), candidate, warnings,
                structural(snapshot, candidate, true, a -> authorizedBusyOverrides.contains(a.id())
                        || snapshot.allowsOriginalBusyOverride(a), historicalEdits));
    }

    private static List<Finding> structural(PlanningSnapshot s, List<Allocation> candidate,
            boolean manual, Predicate<Allocation> busyOverride, Set<Long> historicalEdits) {
        List<Finding> errors = new ArrayList<>();
        Map<Long, TaskDemand> tasks = new HashMap<>();
        for (TaskDemand task : s.tasks()) {
            if (tasks.put(task.id(), task) != null) {
                add(errors, "SNAPSHOT", "DUPLICATE_TASK", task.id());
            }
        }
        Set<Long> ids = new HashSet<>();
        for (Allocation allocation : candidate) {
            if (!ids.add(allocation.id())) {
                add(errors, "SNAPSHOT", "DUPLICATE_SESSION", allocation.id());
            }
            checkCandidate(s, allocation, tasks.get(allocation.taskId()), errors,
                    manual, busyOverride, historicalEdits);
        }
        for (Allocation allocation : s.protectedAllocations()) {
            if (!candidate.contains(allocation)) {
                add(errors, "BR-PLAN-008", "PROTECTED_CHANGED", allocation.id());
            }
        }
        var mode = manual ? SessionSpacing.Mode.MANUAL_ERROR : SessionSpacing.Mode.STRICT;
        SessionSpacing.check(candidate, a -> historical(s, a), mode, errors);
        checkDaily(s, candidate, errors);
        checkDemand(s, candidate.stream().filter(a -> !historicalEdits.contains(a.id())).toList(), errors);
        return errors;
    }

    private static void checkCandidate(PlanningSnapshot s, Allocation allocation, TaskDemand task,
            List<Finding> errors, boolean manual, Predicate<Allocation> busyOverride, Set<Long> historicalEdits) {
        if (!manual) {
            checkTrustedFlags(s, allocation, errors);
        }
        if (!historical(s, allocation)) {
            checkAllocation(s, allocation, task, errors, busyOverride.test(allocation),
                    historicalEdits.contains(allocation.id()));
        }
    }

    private static void checkTrustedFlags(PlanningSnapshot s, Allocation allocation, List<Finding> errors) {
        if (!s.protectedAllocations().contains(allocation) && (allocation.pinned() || allocation.checkedIn())) {
            add(errors, "SNAPSHOT", "UNTRUSTED_SESSION_FLAGS", allocation.id());
        }
    }

    private static boolean historical(PlanningSnapshot s, Allocation a) {
        return s.protectedAllocations().contains(a) && (!a.start().isAfter(s.cutoff()) || a.checkedIn());
    }

    private static void checkAllocation(PlanningSnapshot s, Allocation a, TaskDemand task,
            List<Finding> errors, boolean authorizedBusyOverride, boolean historicalEdit) {
        if (task == null || task.ownerId() != s.ownerId()) {
            add(errors, "BR-USER", "INELIGIBLE_TASK", a.taskId());
        } else if (a.end().isAfter(task.deadline())) {
            add(errors, "BR-PLAN-004", "DEADLINE", a.id());
        }
        checkTime(s, a, errors, historicalEdit);
        if (!authorizedBusyOverride) {
            checkUnavailable(s, a, errors);
        }
    }

    private static void checkTime(PlanningSnapshot s, Allocation a, List<Finding> errors, boolean historicalEdit) {
        long minutes = Duration.between(a.start(), a.end()).toMinutes();
        if (!aligned(a.start()) || !aligned(a.end()) || minutes < 30 || minutes > 180) {
            add(errors, "BR-PLAN-003", "DURATION_OR_ALIGNMENT", a.id());
        }
        if (!withinWeekAndDay(s, a)) {
            add(errors, "TIME", "DAY_OR_WEEK", a.id());
        }
        if (a.start().isBefore(s.cutoff()) && !historicalEdit) {
            add(errors, "TIME", "CUTOFF", a.id());
        }
        if (!unambiguous(s, a.start(), a.end())) {
            add(errors, "TIME", "ZONE_TRANSITION", a.id());
        }
    }

    private static boolean withinWeekAndDay(PlanningSnapshot s, Allocation a) {
        LocalDate day = a.start().toLocalDate();
        return day.equals(a.end().minusNanos(1).toLocalDate())
                && !day.isBefore(s.weekStart()) && day.isBefore(s.weekStart().plusDays(7));
    }

    private static void checkUnavailable(PlanningSnapshot s, Allocation a, List<Finding> errors) {
        for (Interval interval : s.unavailable()) {
            if (a.start().isBefore(interval.end()) && interval.start().isBefore(a.end())) {
                add(errors, "BR-PLAN-001", "UNAVAILABLE", a.id());
            }
        }
    }

    private static boolean aligned(LocalDateTime time) {
        return time.getSecond() == 0 && time.getNano() == 0;
    }

    private static boolean unambiguous(PlanningSnapshot s, LocalDateTime start, LocalDateTime end) {
        var rules = s.zone().getRules();
        if (rules.getValidOffsets(start).size() != 1 || rules.getValidOffsets(end).size() != 1) {
            return false;
        }
        return Duration.between(start, end).equals(Duration.between(start.atZone(s.zone()).toInstant(),
                end.atZone(s.zone()).toInstant()));
    }

    private static void checkDaily(PlanningSnapshot s, List<Allocation> candidate, List<Finding> errors) {
        Map<LocalDate, Integer> historic = new HashMap<>();
        Map<LocalDate, Integer> added = new HashMap<>();
        for (Allocation a : candidate) {
            Map<LocalDate, Integer> bucket = historical(s, a) ? historic : added;
            bucket.merge(a.start().toLocalDate(), duration(a), Integer::sum);
        }
        added.forEach((day, minutes) -> {
            if (minutes + historic.getOrDefault(day, 0) > s.dailyCapMinutes()) {
                add(errors, "BR-PLAN-002", "DAILY_CAP", day);
            }
        });
    }

    private static void checkDemand(PlanningSnapshot s, List<Allocation> candidate, List<Finding> errors) {
        Map<Long, Integer> totals = totals(s, candidate);
        for (TaskDemand task : s.tasks()) {
            if (totals.getOrDefault(task.id(), 0) + task.reservedOtherWeeksMinutes() > task.remainingMinutes()) {
                add(errors, "BR-PLAN-005", "DEMAND_EXCEEDED", task.id());
            }
        }
    }

    static Map<Long, Integer> totals(PlanningSnapshot s, List<Allocation> allocations) {
        Map<Long, Integer> totals = new HashMap<>();
        for (Allocation allocation : allocations) {
            if (allocation.end().isAfter(s.cutoff()) && !allocation.checkedIn()) {
                totals.merge(allocation.taskId(), duration(allocation), Integer::sum);
            }
        }
        return totals;
    }

    static int duration(Allocation allocation) {
        return Math.toIntExact(Duration.between(allocation.start(), allocation.end()).toMinutes());
    }

    private static void checkPriority(PlanningSnapshot s, List<Allocation> candidate, List<Allocation> baseline,
            List<Finding> errors) {
        Map<Long, Integer> actual = totals(s, candidate);
        Map<Long, Integer> expected = totals(s, baseline);
        for (TaskDemand task : eligible(s)) {
            int comparison = Integer.compare(actual.getOrDefault(task.id(), 0), expected.getOrDefault(task.id(), 0));
            if (comparison < 0) {
                add(errors, "BR-PLAN-006", "PRIORITY_BELOW_FALLBACK", task.id());
            }
            if (comparison != 0) {
                break;
            }
        }
    }

    public static List<TaskDemand> eligible(PlanningSnapshot s) {
        return s.tasks().stream().filter(task -> task.ownerId() == s.ownerId())
                .filter(task -> task.remainingMinutes() > task.reservedOtherWeeksMinutes()).sorted(PRIORITY).toList();
    }

    public static int comparePriority(PlanningSnapshot snapshot, Result first, Result second) {
        var left = totals(snapshot, first.allocations());
        var right = totals(snapshot, second.allocations());
        for (var task : eligible(snapshot)) {
            int comparison = Integer.compare(left.getOrDefault(task.id(), 0), right.getOrDefault(task.id(), 0));
            if (comparison != 0) {
                return comparison;
            }
        }
        return 0;
    }

    private static List<Finding> warnings(PlanningSnapshot s, List<Allocation> allocations) {
        List<Finding> warnings = new ArrayList<>();
        Map<Long, Integer> totals = totals(s, allocations);
        List<TaskDemand> eligible = eligible(s);
        if (eligible.isEmpty()) {
            add(warnings, "PLANNING", "NO_ELIGIBLE_TASKS", s.ownerId());
        } else if (allocations.size() == s.protectedAllocations().size()) {
            add(warnings, "PLANNING", "NO_CAPACITY", s.ownerId());
        }
        for (TaskDemand task : eligible) {
            int remaining = task.remainingMinutes() - task.reservedOtherWeeksMinutes()
                    - totals.getOrDefault(task.id(), 0);
            if (remaining > 0 && remaining < 30) {
                add(warnings, "BR-PLAN-003", "RESIDUAL_BELOW_MINIMUM", task.id());
            } else if (remaining >= 30) {
                add(warnings, "PLANNING", "UNSCHEDULED_DEMAND", task.id());
            }
        }
        return warnings;
    }

    private static void add(List<Finding> findings, String rule, String code, Object evidence) {
        findings.add(new Finding(rule, code, String.valueOf(evidence)));
    }
}


