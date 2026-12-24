package com.uit.se.doan2.edumate.planning.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;

/** Conservative exhaustive search: unknown on timeout, never infer no capacity from the greedy planner. */
final class ReplanPreflight {
    enum Result { DEMAND, NO_DEMAND, NO_CAPACITY, UNKNOWN }

    private ReplanPreflight() { }

    static java.util.List<com.uit.se.doan2.edumate.planning.domain.PlanningRun.ReplanWarning> pinnedConflicts(
            PlanningSnapshot snapshot) {
        var validation = PlanningEngine.validate(snapshot, snapshot.protectedAllocations());
        var pins = snapshot.protectedAllocations().stream()
                .filter(a -> a.pinned() && a.start().isAfter(snapshot.cutoff())).toList();
        var warnings = new ArrayList<com.uit.se.doan2.edumate.planning.domain.PlanningRun.ReplanWarning>();
        for (var finding : validation.violations()) {
            for (var pin : pins) {
                boolean direct = finding.evidence().equals(Long.toString(pin.id()));
                boolean daily = "DAILY_CAP".equals(finding.code())
                        && finding.evidence().equals(pin.start().toLocalDate().toString());
                boolean demand = "DEMAND_EXCEEDED".equals(finding.code())
                        && finding.evidence().equals(Long.toString(pin.taskId()));
                boolean spacing = "BREAK_OR_OVERLAP".equals(finding.code())
                        && snapshot.protectedAllocations().stream().anyMatch(other ->
                                finding.evidence().equals(Long.toString(other.id())) && other.id() != pin.id()
                                && pin.start().isBefore(other.end().plusMinutes(15))
                                && other.start().isBefore(pin.end().plusMinutes(15)));
                if (direct || daily || demand || spacing) {
                    warnings.add(new com.uit.se.doan2.edumate.planning.domain.PlanningRun.ReplanWarning(
                            finding.code(), pin.taskId(), pin.id(), pin.start().atZone(snapshot.zone()).toInstant(),
                            pin.end().atZone(snapshot.zone()).toInstant(), null));
                }
            }
        }
        return List.copyOf(warnings);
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
        var protectedMinutes = new HashMap<Long, Integer>();
        for (var a : snapshot.protectedAllocations()) {
            if (a.end().isAfter(snapshot.cutoff()) && !a.checkedIn()) {
                protectedMinutes.merge(a.taskId(), Math.toIntExact(Duration.between(a.start(), a.end()).toMinutes()),
                        Integer::sum);
            }
        }
        var tasks = snapshot.tasks().stream().filter(t -> t.remainingMinutes() - t.reservedOtherWeeksMinutes()
                - protectedMinutes.getOrDefault(t.id(), 0) >= 30 && t.deadline().isAfter(snapshot.cutoff())).toList();
        if (tasks.isEmpty()) {
            return Result.NO_DEMAND;
        }
        long id = unusedId(snapshot);
        var weekEnd = snapshot.weekStart().plusWeeks(1).atStartOfDay();
        LocalDateTime start = firstMinute(snapshot);
        return search(snapshot, timeLeft, tasks, id, weekEnd, start);
    }

    private static Result search(PlanningSnapshot snapshot, BooleanSupplier timeLeft,
            List<PlanningSnapshot.TaskDemand> tasks, long id, LocalDateTime weekEnd, LocalDateTime start) {
        for (var task : tasks) {
            var endLimit = task.deadline().isBefore(weekEnd) ? task.deadline() : weekEnd;
            for (var cursor = start; !cursor.plusMinutes(30).isAfter(endLimit); cursor = cursor.plusMinutes(1)) {
                if (!timeLeft.getAsBoolean()) {
                    return Result.UNKNOWN;
                }
                var candidate = new ArrayList<>(snapshot.protectedAllocations());
                candidate.add(new Allocation(id, task.id(), cursor, cursor.plusMinutes(30), false, false));
                if (PlanningEngine.validateManual(snapshot, candidate, Set.of()).valid()) {
                    return Result.DEMAND;
                }
            }
        }
        return Result.NO_CAPACITY;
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
