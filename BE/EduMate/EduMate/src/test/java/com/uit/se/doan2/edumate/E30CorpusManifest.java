package com.uit.se.doan2.edumate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class E30CorpusManifest {
    private static final String SUCCESS = "SUCCESS";
    private static final String ORIGINAL = "original";
    private static final String COPY = "copy";
    private static final Set<String> STRATEGIES = Set.of("DETERMINISTIC", "WORKFLOW", "SINGLE_AGENT", "MULTI_AGENT");
    private static final Set<String> OUTCOMES = Set.of(SUCCESS, "FALLBACK", "PARTIAL");
    private E30CorpusManifest() { }

    static E30Corpus open(String caseId) {
        if ("MANUAL-ADD-PATCH-REPLACE".equals(caseId)) {
            return new E30Corpus(caseId, Map.of(
                    "add", new E30Corpus.Slot("N", "add", ORIGINAL, "MANUAL", "ADD", SUCCESS),
                    "patch", new E30Corpus.Slot("N", "add", COPY, "MANUAL", "PATCH", SUCCESS),
                    "replace", new E30Corpus.Slot("N", "replace", ORIGINAL, "MANUAL", "REPLACE", SUCCESS)));
        }
        if ("SUMMARY-TIED".equals(caseId)) {
            return new E30Corpus(caseId, Map.of());
        }
        if (Set.of("LEGACY-NULL", "LEGACY-INCOMPLETE", "LEGACY-MISMATCH", "LEGACY-VALID")
                .contains(caseId)) {
            return new E30Corpus(caseId, Map.of(
                    "origin", new E30Corpus.Slot("L", "legacy", ORIGINAL, "LEGACY", "GENERATE", SUCCESS),
                    COPY, new E30Corpus.Slot("L", "legacy", COPY, "LEGACY", "MANUAL", SUCCESS)));
        }
        if ("T04-MIXED-HISTORY".equals(caseId)) {
            return history(caseId);
        }
        if (caseId.equals("NATIVE-FALLBACK") || caseId.equals("NATIVE-RESCUE")) {
            String outcome = caseId.endsWith("FALLBACK") ? "FALLBACK" : "PARTIAL";
            var slots = new LinkedHashMap<String, E30Corpus.Slot>();
            for (int i = 0; i < 2; i++) {
                String slot = "new-" + i;
                slots.put(slot, new E30Corpus.Slot("N", slot, ORIGINAL,
                        outcome.equals("FALLBACK") ? "RULE_BASED" : "AI", "GENERATE", outcome));
            }
            return new E30Corpus(caseId, slots);
        }
        return matrix(caseId);
    }

    private static E30Corpus history(String caseId) {
        Map<String, E30Corpus.Slot> history = new LinkedHashMap<>();
        for (String decision : List.of("v1", "legacy-valid", "legacy-null")) {
            String label = decision.equals("v1") ? "N" : "L";
            String writer = decision.equals("v1") ? "RULE_BASED" : "LEGACY";
            history.put(decision + "-origin",
                    new E30Corpus.Slot(label, decision, ORIGINAL, writer, "HISTORY", SUCCESS));
            for (String stage : List.of("replan-1", "replan-2", "manual-copy", "archive")) {
                history.put(decision + "-" + stage, new E30Corpus.Slot(label, decision, COPY, writer, stage, SUCCESS));
            }
        }
        return new E30Corpus(caseId, history);
    }

    private static E30Corpus matrix(String caseId) {
        String[] parts = caseId.split("-");
        validateMatrix(caseId, parts);
        Map<String, E30Corpus.Slot> slots = new LinkedHashMap<>();
        String writer = "DETERMINISTIC".equals(parts[0]) || "FALLBACK".equals(parts[2]) ? "RULE_BASED" : "AI";
        if ("GENERATE".equals(parts[1])) {
            slots.put("new-0", new E30Corpus.Slot("N", "new-0", ORIGINAL, writer, parts[1], parts[2]));
            slots.put("new-1", new E30Corpus.Slot("N", "new-1", ORIGINAL, writer, parts[1], parts[2]));
        } else {
            slots.put("new-0", new E30Corpus.Slot("N", "new-0", ORIGINAL, writer, parts[1], parts[2]));
            for (int i = 0; i < 2; i++) {
                slots.put("origin-" + i,
                        new E30Corpus.Slot("N", "base-" + i, ORIGINAL, "RULE_BASED", "GENERATE", SUCCESS));
                slots.put("copy-" + i, new E30Corpus.Slot("N", "base-" + i, COPY, "RULE_BASED", parts[1], parts[2]));
            }
        }
        return new E30Corpus(caseId, slots);
    }

    private static void validateMatrix(String caseId, String[] parts) {
        if (parts.length != 3 || !STRATEGIES.contains(parts[0]) || !OUTCOMES.contains(parts[2])
                || !("GENERATE".equals(parts[1]) || "REPLAN".equals(parts[1]))
                || ("DETERMINISTIC".equals(parts[0]) && !SUCCESS.equals(parts[2]))) {
            throw new IllegalArgumentException("case is not in the frozen matrix: " + caseId);
        }
    }

}
