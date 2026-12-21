package com.uit.se.doan2.edumate.planning.provider;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import tools.jackson.databind.JsonNode;

import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;

final class PlanningProviderRows {
    static final String CUTOFF_FEEDBACK =
            "Previous attempt violated TIME/CUTOFF: candidate start=%d; minimum cutoff=%d.";
    static final String VALIDATION_FEEDBACK = "Previous attempt violated deterministic rules: %s.";
    private static final String FIELD_TASK = "task";
    private static final String FIELD_START = "start";
    private static final String FIELD_END = "end";
    private PlanningProviderRows() {}

    static RepairableViolation validationViolation(PlanningSnapshot snapshot, LocalDateTime origin,
            List<Allocation> allocations, PlanningEngine.Result validation) {
        if (validation.valid()) {
            return null;
        }
        boolean violated = validation.violations().stream().anyMatch(finding ->
                "TIME".equals(finding.rule()) && "CUTOFF".equals(finding.code()));
        if (!violated) {
            String codes = validation.violations().stream().map(PlanningEngine.Finding::code)
                    .distinct().sorted().collect(java.util.stream.Collectors.joining(", "));
            return new RepairableViolation("\n" + VALIDATION_FEEDBACK.formatted(codes));
        }
        long candidateStart = allocations.stream()
                .filter(allocation -> !snapshot.protectedAllocations().contains(allocation))
                .filter(allocation -> allocation.start().isBefore(snapshot.cutoff()))
                .mapToLong(allocation -> Duration.between(origin, allocation.start()).toMinutes())
                .min().orElseThrow();
        return new RepairableViolation("\n" + CUTOFF_FEEDBACK.formatted(
                candidateStart, cutoffMinute(origin, snapshot.cutoff())));
    }

    static void validateOrder(JsonNode order, Map<String, Long> aliases, PlanningSnapshot snapshot) {
        if (!order.isArray()) {
            throw new IllegalArgumentException();
        }
        List<String> actual = new ArrayList<>();
        for (JsonNode item : order) {
            if (!item.isTextual()) {
                throw new IllegalArgumentException();
            }
            actual.add(item.asString());
        }
        if (!actual.equals(requiredOrder(snapshot, aliases))) {
            throw new IllegalArgumentException();
        }
    }

    static List<String> requiredOrder(PlanningSnapshot snapshot, Map<String, Long> aliases) {
        Map<Long, String> names = new java.util.HashMap<>();
        aliases.forEach((name, id) -> names.put(id, name));
        return snapshot.tasks().stream().filter(task -> task.ownerId() == snapshot.ownerId())
                .sorted(PlanningEngine.PRIORITY).map(task -> names.get(task.id())).toList();
    }

    static List<Map<String, Object>> protectedRows(PlanningSnapshot snapshot, LocalDateTime origin,
            Map<String, Long> aliases) {
        Map<Long, String> names = new java.util.HashMap<>();
        aliases.forEach((name, id) -> names.put(id, name));
        return snapshot.protectedAllocations().stream().map(allocation -> Map.<String, Object>of(
                FIELD_TASK, names.getOrDefault(allocation.taskId(), "OTHER"),
                "start", Duration.between(origin, allocation.start()).toMinutes(),
                "end", Duration.between(origin, allocation.end()).toMinutes(),
                "checkedIn", allocation.checkedIn(),
                "historical", !allocation.start().isAfter(snapshot.cutoff()) || allocation.checkedIn(),
                "countsTowardDemand", (!allocation.start().isAfter(snapshot.cutoff()) || allocation.checkedIn())
                        ? allocation.end().isAfter(snapshot.cutoff()) && !allocation.checkedIn() : true))
                .toList();
    }

    static long cutoffMinute(LocalDateTime base, LocalDateTime cutoff) {
        long minutes = Duration.between(base, cutoff).toMinutes();
        return base.plusMinutes(minutes).isBefore(cutoff) ? minutes + 1 : minutes;
    }

    static final class RepairableViolation extends IllegalArgumentException {
        private final String feedback;

        RepairableViolation(String feedback) {
            this.feedback = feedback;
        }

        String feedback() {
            return feedback;
        }
    }

    static List<Allocation> parse(PlanningSnapshot snapshot, LocalDateTime origin,
            Map<String, Long> aliases, JsonNode plan) {
        exact(plan, Set.of("allocations"));
        JsonNode rows = plan.get("allocations");
        if (!rows.isArray() || rows.size() > 512) {
            throw new IllegalArgumentException();
        }
        List<Allocation> allocations = new ArrayList<>(snapshot.protectedAllocations());
        Set<String> duplicates = new HashSet<>();
        Set<Long> used = new HashSet<>();
        allocations.forEach(a -> used.add(a.id()));
        long id = Long.MAX_VALUE;
        for (JsonNode row : rows) {
            PlanningProviderRows.exact(row, Set.of(FIELD_TASK, FIELD_START, FIELD_END));
            validateRow(row, aliases, duplicates);
            String task = row.get(FIELD_TASK).asString();
            long start = row.get(FIELD_START).asLong();
            long end = row.get(FIELD_END).asLong();
            while (used.contains(id)) {
                id--;
            }
            allocations.add(
                    new Allocation(
                            id--,
                            aliases.get(task),
                            origin.plusMinutes(start),
                            origin.plusMinutes(end),
                            false,
                            false));
        }
        return allocations;
    }

    private static void validateRow(JsonNode row, Map<String, Long> aliases, Set<String> duplicates) {
            if (!validTypes(row)) {
                throw new IllegalArgumentException();
            }
            String task = row.get(FIELD_TASK).asString();
            long start = row.get(FIELD_START).asLong();
            long end = row.get(FIELD_END).asLong();
            if (!aliases.containsKey(task)
                    || start < 0
                    || end > 10080
                    || start >= end
                    || !duplicates.add(task + ":" + start + ":" + end)) {
                throw new IllegalArgumentException();
            }
    }

    private static boolean validTypes(JsonNode row) {
        return row.get(FIELD_TASK).isTextual()
                && fitsLong(row.get(FIELD_START))
                && fitsLong(row.get(FIELD_END));
    }

    private static boolean fitsLong(JsonNode value) {
        return value.isIntegralNumber() && value.canConvertToLong();
    }

    static void exact(JsonNode node, Set<String> fields) {
        if (node == null || !node.isObject() || node.size() != fields.size()) {
            throw new IllegalArgumentException();
        }
        for (String field : fields) {
            if (!node.has(field)) {
                throw new IllegalArgumentException();
            }
        }
    }

}
