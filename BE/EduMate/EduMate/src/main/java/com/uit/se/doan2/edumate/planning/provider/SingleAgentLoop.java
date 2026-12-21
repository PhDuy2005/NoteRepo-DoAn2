package com.uit.se.doan2.edumate.planning.provider;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import tools.jackson.databind.JsonNode;

/** Compares bounded, claim-local action fingerprints without depending on provider call IDs. */
final class SingleAgentLoop {
    private final int repeats;
    private final int cycles;
    private final List<String> history = new ArrayList<>();

    SingleAgentLoop(int repeats, int cycles) {
        this.repeats = repeats;
        this.cycles = cycles;
    }

    boolean record(String fingerprint) {
        history.add(fingerprint);
        return repeatsAtEnd(1, repeats) || repeatsAtEnd(2, cycles);
    }

    private boolean repeatsAtEnd(int width, int count) {
        int end = history.size();
        int first = end - width * count;
        if (first < 0) {
            return false;
        }
        for (int i = first + width; i < end; i++) {
            if (!history.get(i).equals(history.get(i - width))) {
                return false;
            }
        }
        return true;
    }

    static String canonicalArguments(JsonNode arguments) {
        Object normalized = normalize(arguments, false);
        return PlanningProviderConfiguration.identity(SingleAgentTools.JSON.writeValueAsString(normalized));
    }

    static String malformedArguments(String arguments) {
        return PlanningProviderConfiguration.identity(arguments);
    }

    private static Object normalize(JsonNode node, boolean sortRows) {
        if (node.isObject()) {
            var fields = new TreeMap<String, Object>();
            node.properties().forEach(field ->
                    fields.put(field.getKey(), normalize(field.getValue(), "allocations".equals(field.getKey()))));
            return fields;
        }
        if (node.isArray()) {
            var items = new ArrayList<Object>();
            node.forEach(item -> items.add(normalize(item, false)));
            if (sortRows) {
                return items.stream().map(SingleAgentTools.JSON::writeValueAsString).sorted().toList();
            }
            return items;
        }
        return node;
    }
}
