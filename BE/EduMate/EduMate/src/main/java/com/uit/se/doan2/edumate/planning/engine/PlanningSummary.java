package com.uit.se.doan2.edumate.planning.engine;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Map;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy;

/** Facts calculated from the same captured snapshot and validated candidate. */
public final class PlanningSummary {
    private PlanningSummary() {}

    /** Produces user-facing facts for an allocation that has already passed validation. */
    public static Map<String, Object> sessionReason(
            PlanningSnapshot.Allocation allocation, PlanningSnapshot.TaskDemand task, PlanningSnapshot snapshot,
            boolean protectedAllocation) {
        int duration = PlanningEngine.duration(allocation);
        if (protectedAllocation) {
            return Map.of(
                    "code", allocation.pinned() ? "PRESERVED_PIN" : "PRESERVED_SESSION",
                    "durationMinutes", duration,
                    "text", allocation.pinned()
                            ? "Phiên học đã ghim được giữ nguyên giờ."
                            : "Phiên học được giữ nguyên giờ từ lịch hiện tại.");
        }
        var deadline = task.deadline().atZone(snapshot.zone()).toInstant();
        var end = allocation.end().atZone(snapshot.zone()).toInstant();
        boolean preferenceMatched = PlanningFallback.matchesPreferredPeriod(
                snapshot.preferredPeriod(), allocation.start());
        String text = "Khung giờ này có %d phút học, không trùng lịch bận và kết thúc kịp hạn nộp."
                .formatted(duration);
        if (preferenceMatched) {
            text += " Giờ bắt đầu cũng nằm trong buổi học bạn ưu tiên.";
        }
        return Map.of(
                "code", "AVAILABLE_BEFORE_DEADLINE",
                "durationMinutes", duration,
                "deadlineAt", deadline.toString(),
                "minutesBeforeDeadline", Duration.between(end, deadline).toMinutes(),
                "preferredPeriodMatched", preferenceMatched,
                "text", text);
    }

    public static Map<String, Object> build(
            PlanningSnapshot snapshot, PlanningEngine.Result validated, String provenance) {
        return build(
                snapshot,
                validated,
                new com.uit.se.doan2.edumate.planning.provider.PlanningProvider.Result(
                        validated.allocations(), provenance));
    }

    public static Map<String, Object> build(
            PlanningSnapshot s,
            PlanningEngine.Result validated,
            com.uit.se.doan2.edumate.planning.provider.PlanningProvider.Result providerResult) {
        var totals = PlanningEngine.totals(s, validated.allocations());
        var taskRows = new ArrayList<Map<String, Object>>();
        int demand = 0, allocated = 0;
        for (var task : PlanningEngine.eligible(s)) {
            int required = task.remainingMinutes() - task.reservedOtherWeeksMinutes();
            int actual = totals.getOrDefault(task.id(), 0);
            int shortfall = Math.max(0, required - actual);
            demand += required;
            allocated += actual;
            String reason =
                    shortfall == 0
                            ? "NONE"
                            : shortfall < 30 ? "RESIDUAL_BELOW_MINIMUM" : "UNSCHEDULED_DEMAND";
            taskRows.add(
                    Map.of(
                            "taskId",
                            task.id(),
                            "demandMinutes",
                            required,
                            "allocatedMinutes",
                            actual,
                            "shortfallMinutes",
                            shortfall,
                            "reasonCode",
                            reason));
        }
        int capacity = 0;
        for (int day = 0; day < 7; day++) {
            LocalDate date = s.weekStart().plusDays(day);
            int free = 0;
            for (int minute = 0; minute < 1440; minute++) {
                var start = date.atStartOfDay().plusMinutes(minute);
                var end = start.plusMinutes(1);
                if (start.isBefore(s.cutoff())) {
                    continue;
                }
                if (s.unavailable().stream()
                        .noneMatch(b -> start.isBefore(b.end()) && b.start().isBefore(end))) {
                    free++;
                }
            }
            int historical =
                    s.protectedAllocations().stream()
                            .filter(a -> a.start().toLocalDate().equals(date))
                            .filter(a -> !a.start().isAfter(s.cutoff()) || a.checkedIn())
                            .mapToInt(PlanningEngine::duration)
                            .sum();
            capacity += Math.min(free, Math.max(0, s.dailyCapMinutes() - historical));
        }
        return Map.ofEntries(
                Map.entry("model", providerResult.model()),
                Map.entry("fallbackReason", providerResult.fallbackReason()),
                Map.entry("provenance", providerResult.provenance()),
                Map.entry(
                        "promptVersion",
                        com.uit.se.doan2.edumate.planning.provider.PlanningProvider.PROMPT_VERSION),
                Map.entry(
                        "promptHash",
                        com.uit.se.doan2.edumate.planning.provider.PlanningProvider.promptHash()),
                Map.entry("demandMinutes", demand),
                Map.entry("capacityMinutes", capacity),
                Map.entry("capacityKind", "UPPER_BOUND"),
                Map.entry("allocatedMinutes", allocated),
                Map.entry("shortfallMinutes", Math.max(0, demand - allocated)),
                Map.entry("tasks", taskRows));
    }

    /** Generate receipts include execution outcome; historical and archive summaries remain compatible. */
    public static Map<String, Object> build(
            PlanningSnapshot snapshot, PlanningEngine.Result validated,
            com.uit.se.doan2.edumate.planning.provider.PlanningProvider.Result providerResult,
            String executionOutcome, PlanningRunPolicy policy) {
        var summary = new java.util.HashMap<>(build(snapshot, validated, providerResult));
        summary.put("executionOutcome", executionOutcome);
        if ("RULE_BASED".equals(providerResult.provenance())) {
            summary.remove("model");
            summary.remove("promptVersion");
            summary.remove("promptHash");
        } else if (policy != null && policy.promptVersion() != null && policy.promptHash() != null) {
            summary.put("promptVersion", policy.promptVersion());
            summary.put("promptHash", policy.promptHash());
        }
        return Map.copyOf(summary);
    }
}
