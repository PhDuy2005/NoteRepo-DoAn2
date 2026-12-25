package com.uit.se.doan2.edumate.planning.service;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.domain.PlanningRun.ReplanWarning;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.TaskDemand;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;

/** Pure classification; the caller owns freshness checks and transactional publication. */
final class ReplanPublishDecision {
    private record Slot(long taskId, Instant start, Instant end, boolean pinned) { }
    record Decision(String outcome, List<ReplanWarning> warnings) { }
    private ReplanPublishDecision() { }

    static Decision evaluate(List<PlanSession> base, PlanningSnapshot snapshot,
            PlanningProvider.Result result, PlanningEngine.Result validation) {
        var protectedIds = snapshot.protectedAllocations().stream().map(PlanningSnapshot.Allocation::id)
                .collect(Collectors.toSet());
        boolean beforeEditable = base.stream().anyMatch(a -> !protectedIds.contains(a.getLogicalSessionId()));
        boolean afterEditable = result.allocations().stream().anyMatch(a -> !protectedIds.contains(a.id()));
        if (!afterEditable && beforeEditable) {
            return new Decision("DESTRUCTIVE_ZERO_ALLOCATION", List.of());
        }
        var warnings = warnings(snapshot, result, validation);
        var before = base.stream().map(a -> new Slot(a.getTaskId(), a.getStartAt(), a.getEndAt(), a.isPinned()))
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        var protectedById = base.stream().filter(row -> protectedIds.contains(row.getLogicalSessionId()))
                .collect(Collectors.toMap(PlanSession::getLogicalSessionId, Function.identity()));
        var after = result.allocations().stream().map(a -> {
            var original = protectedById.get(a.id());
            if (original != null && original.getTaskId() == a.taskId()
                    && original.isPinned() == a.pinned()
                    && java.time.LocalDateTime.ofInstant(original.getStartAt(), snapshot.zone()).equals(a.start())
                    && java.time.LocalDateTime.ofInstant(original.getEndAt(), snapshot.zone()).equals(a.end())) {
                return new Slot(a.taskId(), original.getStartAt(), original.getEndAt(), a.pinned());
            }
            return new Slot(a.taskId(), a.start().atZone(snapshot.zone()).toInstant(),
                    a.end().atZone(snapshot.zone()).toInstant(), a.pinned());
        }).collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        if (before.equals(after)) {
            return new Decision("NO_CHANGE", warnings);
        }
        if (!afterEditable) {
            return new Decision("EMPTY_DRAFT", warnings);
        }
        return new Decision(warnings.isEmpty() ? "CHANGED" : "PARTIAL_CAPACITY", warnings);
    }

    static void finishInvalid(PlanningWorkerTransactions worker, PlanningWorkerTransactions.Claim claim,
            PlanningWorkerTransactions.Captured captured, PlanningProvider.Result result,
            com.uit.se.doan2.edumate.planning.trace.TraceContext trace,
            com.uit.se.doan2.edumate.planning.domain.PlanningRunTerminal terminal,
            com.uit.se.doan2.edumate.planning.domain.PlanningRun run,
            PlanningSnapshotService.Result live, PlanningEngine.Result validation) {
        String outcome = invalidOutcome("REPLAN".equals(run.getMode()), captured.baseRows(),
                live.snapshot(), result, validation);
        if (outcome == null) {
            worker.finish(claim, "STALE", "PLAN_INVALID", terminal, trace);
        } else {
            run.recordReplanResult(outcome, List.of());
            if (!worker.finish(claim, "FAILED", outcome, terminal, trace)) {
                throw new IllegalStateException("Planning claim was lost");
            }
        }
    }

    static String invalidOutcome(boolean replan, List<PlanSession> base, PlanningSnapshot snapshot,
            PlanningProvider.Result result, PlanningEngine.Result validation) {
        if (!replan || validation.violations().stream()
                .anyMatch(v -> !"PRIORITY_BELOW_FALLBACK".equals(v.code()))) {
            return null;
        }
        var protectedIds = snapshot.protectedAllocations().stream().map(PlanningSnapshot.Allocation::id)
                .collect(Collectors.toSet());
        if (result.allocations().stream().anyMatch(a -> !protectedIds.contains(a.id()))) {
            return null;
        }
        return base.stream().anyMatch(row -> !protectedIds.contains(row.getLogicalSessionId()))
                ? "DESTRUCTIVE_ZERO_ALLOCATION" : "EMPTY_DRAFT";
    }

    private static List<ReplanWarning> warnings(PlanningSnapshot snapshot, PlanningProvider.Result result,
            PlanningEngine.Result validation) {
        var minutes = new HashMap<Long, Integer>();
        result.allocations().stream().filter(a -> a.end().isAfter(snapshot.cutoff()) && !a.checkedIn())
                .forEach(a -> minutes.merge(a.taskId(),
                        Math.toIntExact(Duration.between(a.start(), a.end()).toMinutes()), Integer::sum));
        var tasks = snapshot.tasks().stream().collect(Collectors.toMap(TaskDemand::id, Function.identity()));
        return validation.warnings().stream().filter(w -> "UNSCHEDULED_DEMAND".equals(w.code())).map(w -> {
            var task = tasks.get(Long.valueOf(w.evidence()));
            int amount = Math.max(0, task.remainingMinutes() - task.reservedOtherWeeksMinutes()
                    - minutes.getOrDefault(task.id(), 0));
            return new ReplanWarning(w.code(), task.id(), null, null, null, amount);
        }).toList();
    }
}
