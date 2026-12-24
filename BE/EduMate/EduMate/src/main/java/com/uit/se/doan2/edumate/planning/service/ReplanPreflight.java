package com.uit.se.doan2.edumate.planning.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;

import com.uit.se.doan2.edumate.planning.domain.PlanningRun.ReplanWarning;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine.Finding;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;

/** Conservative exhaustive search: unknown on timeout, never infer no capacity from the greedy planner. */
final class ReplanPreflight {
    enum Result { DEMAND, NO_DEMAND, NO_CAPACITY, UNKNOWN }

    private static final Set<String> ALLOCATION_CODES = Set.of("DUPLICATE_SESSION", "PROTECTED_CHANGED",
            "UNTRUSTED_SESSION_FLAGS", "DEADLINE", "DURATION_OR_ALIGNMENT", "DAY_OR_WEEK", "CUTOFF",
            "ZONE_TRANSITION", "UNAVAILABLE");
    private static final Set<String> TASK_CODES = Set.of("DUPLICATE_TASK", "INELIGIBLE_TASK", "DEMAND_EXCEEDED");

    private ReplanPreflight() { }

    static List<ReplanWarning> pinnedConflicts(PlanningSnapshot snapshot) {
        var violations = PlanningEngine.structuralViolations(snapshot, snapshot.protectedAllocations());
        var pins = snapshot.protectedAllocations().stream()
                .filter(a -> a.pinned() && !a.checkedIn() && a.start().isAfter(snapshot.cutoff())).toList();
        var warnings = new java.util.LinkedHashSet<ReplanWarning>();
        for (var finding : violations) {
            for (var pin : pins) {
                if (affectsPin(finding, pin)) {
                    warnings.add(new ReplanWarning(
                            finding.code(), pin.taskId(), pin.id(), pin.start().atZone(snapshot.zone()).toInstant(),
                            pin.end().atZone(snapshot.zone()).toInstant(), null));
                }
            }
        }
        return List.copyOf(warnings);
    }

    private static boolean affectsPin(Finding finding, Allocation pin) {
        String evidence = finding.evidence();
        String code = finding.code();
        if (ALLOCATION_CODES.contains(code)) {
            return evidence.equals(Long.toString(pin.id()));
        }
        if (TASK_CODES.contains(code)) {
            return evidence.equals(Long.toString(pin.taskId()));
        }
        return switch (code) {
            case "DAILY_CAP" -> evidence.equals(pin.start().toLocalDate().toString());
            case "BREAK_OR_OVERLAP" -> evidence.equals(Long.toString(pin.id()))
                    || Objects.equals(finding.relatedAllocationId(), pin.id());
            default -> false;
        };
    }

    static java.util.List<com.uit.se.doan2.edumate.planning.domain.PlanningRun.ReplanWarning> warnings(
            PlanningSnapshot snapshot, Result result) {
        var totals = new HashMap<Long, Integer>();
        snapshot.protectedAllocations().stream().filter(a -> a.end().isAfter(snapshot.cutoff()) && !a.checkedIn())
                .forEach(a -> totals.merge(a.taskId(),
                        Math.toIntExact(Duration.between(a.start(), a.end()).toMinutes()), Integer::sum));
        var warnings = new ArrayList<com.uit.se.doan2.edumate.planning.domain.PlanningRun.ReplanWarning>();
        for (var task : snapshot.tasks()) {
            int remaining = Math.max(0, task.remainingMinutes() - task.reservedOtherWeeksMinutes()
                    - totals.getOrDefault(task.id(), 0));
            if (remaining == 0) {
                continue;
            }
            String code = remaining < 30 ? "RESIDUAL_BELOW_MINIMUM"
                    : !task.deadline().isAfter(snapshot.cutoff()) ? "DEADLINE_PASSED" : "UNSCHEDULED_DEMAND";
            warnings.add(new com.uit.se.doan2.edumate.planning.domain.PlanningRun.ReplanWarning(
                    code, task.id(), null, null, null, remaining));
        }
        if (result == Result.NO_CAPACITY) {
            int total = warnings.stream().mapToInt(w -> w.unscheduledMinutes()).sum();
            warnings.add(new com.uit.se.doan2.edumate.planning.domain.PlanningRun.ReplanWarning(
                    "NO_AVAILABLE_SLOTS", null, null, null, null, total));
        }
        return List.copyOf(warnings);
    }

    static Result evaluate(PlanningSnapshot snapshot, BooleanSupplier timeLeft) {
        if (!timeLeft.getAsBoolean()) {
            return Result.UNKNOWN;
        }
        var protectedMinutes = new HashMap<Long, Integer>();
        for (var a : snapshot.protectedAllocations()) {
            if (a.end().isAfter(snapshot.cutoff()) && !a.checkedIn()) {
                protectedMinutes.merge(a.taskId(), Math.toIntExact(Duration.between(a.start(), a.end()).toMinutes()),
                        Integer::sum);
            }
        }
        var tasks = snapshot.tasks().stream().filter(t -> t.ownerId() == snapshot.ownerId())
                .filter(t -> t.remainingMinutes() - t.reservedOtherWeeksMinutes()
                - protectedMinutes.getOrDefault(t.id(), 0) >= 30 && t.deadline().isAfter(snapshot.cutoff())).toList();
        if (tasks.isEmpty()) {
            return timeLeft.getAsBoolean() ? Result.NO_DEMAND : Result.UNKNOWN;
        }
        return search(snapshot, timeLeft, tasks);
    }

    private static Result search(PlanningSnapshot snapshot, BooleanSupplier timeLeft,
            List<PlanningSnapshot.TaskDemand> tasks) {
        long id = unusedId(snapshot);
        var candidate = new ArrayList<>(snapshot.protectedAllocations());
        var exactResult = checkExactBusyOverrides(snapshot, timeLeft, id, candidate);
        if (exactResult != Result.NO_CAPACITY) {
            return exactResult;
        }
        var weekEnd = snapshot.weekStart().plusWeeks(1).atStartOfDay();
        LocalDateTime start = firstMinute(snapshot);
        for (var task : tasks) {
            var endLimit = task.deadline().isBefore(weekEnd) ? task.deadline() : weekEnd;
            for (var cursor = start; !cursor.plusMinutes(30).isAfter(endLimit); cursor = cursor.plusMinutes(1)) {
                if (!timeLeft.getAsBoolean()) {
                    return Result.UNKNOWN;
                }
                if (fits(snapshot, candidate, new Allocation(id, task.id(), cursor, cursor.plusMinutes(30),
                        false, false))) {
                    return timeLeft.getAsBoolean() ? Result.DEMAND : Result.UNKNOWN;
                }
            }
        }
        return timeLeft.getAsBoolean() ? Result.NO_CAPACITY : Result.UNKNOWN;
    }

    private static Result checkExactBusyOverrides(PlanningSnapshot snapshot, BooleanSupplier timeLeft, long id,
            List<Allocation> candidate) {
        // A retained busy override can be longer than 30 minutes and applies only to its exact interval.
        for (var original : snapshot.exactBusyOverrides()) {
            if (!timeLeft.getAsBoolean()) {
                return Result.UNKNOWN;
            }
            if (fits(snapshot, candidate,
                    new Allocation(id, original.taskId(), original.start(), original.end(), false, false))) {
                return timeLeft.getAsBoolean() ? Result.DEMAND : Result.UNKNOWN;
            }
        }
        return Result.NO_CAPACITY;
    }

    private static boolean fits(PlanningSnapshot snapshot, List<Allocation> candidate, Allocation allocation) {
        candidate.add(allocation);
        boolean feasible = PlanningEngine.structuralViolations(snapshot, candidate).isEmpty();
        candidate.removeLast();
        return feasible;
    }
    private static long unusedId(PlanningSnapshot snapshot) {
        long id = Long.MAX_VALUE;
        var used = snapshot.protectedAllocations().stream().map(Allocation::id)
                .collect(java.util.stream.Collectors.toSet());
        while (used.contains(id)) {
            id--;
        }
        return id;
    }

    private static LocalDateTime firstMinute(PlanningSnapshot snapshot) {
        LocalDateTime start = snapshot.cutoff().truncatedTo(ChronoUnit.MINUTES);
        if (start.isBefore(snapshot.cutoff())) {
            start = start.plusMinutes(1);
        }
        if (start.isBefore(snapshot.weekStart().atStartOfDay())) {
            start = snapshot.weekStart().atStartOfDay();
        }
        return start;
    }
}
