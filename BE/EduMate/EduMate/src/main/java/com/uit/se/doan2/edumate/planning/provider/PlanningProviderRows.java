package com.uit.se.doan2.edumate.planning.provider;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import tools.jackson.databind.JsonNode;

import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;

final class PlanningProviderRows {
    private static final String FIELD_START = "start";
    private static final String FIELD_END = "end";
    private PlanningProviderRows() {}

    static List<Allocation> parse(PlanningSnapshot snapshot, LocalDateTime origin,
            Map<String, Long> aliases, JsonNode rows) {
        List<Allocation> allocations = new ArrayList<>(snapshot.protectedAllocations());
        Set<String> duplicates = new HashSet<>();
        Set<Long> used = new HashSet<>();
        allocations.forEach(a -> used.add(a.id()));
        long id = Long.MAX_VALUE;
        for (JsonNode row : rows) {
            PlanningProviderRows.exact(row, Set.of("task", FIELD_START, FIELD_END));
            validateRow(row, aliases, duplicates);
            String task = row.get("task").asString();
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
            String task = row.get("task").asString();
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
        return row.get("task").isTextual()
                && row.get(FIELD_START).isIntegralNumber()
                && row.get(FIELD_END).isIntegralNumber();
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
