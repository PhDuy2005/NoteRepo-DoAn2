package com.uit.se.doan2.edumate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class E30CorpusManifest {
    private static final String ADD = "add";
    private static final String MANUAL = "MANUAL";
    private static final String RULE_BASED = "RULE_BASED";
    private static final String GENERATE = "GENERATE";
    private static final String FALLBACK = "FALLBACK";
    private static final String SUCCESS = "SUCCESS";
    private static final String ORIGINAL = "original";
    private static final String COPY = "copy";
    private static final Set<String> STRATEGIES = Set.of("DETERMINISTIC", "WORKFLOW", "SINGLE_AGENT", "MULTI_AGENT");
    private static final Set<String> OUTCOMES = Set.of(SUCCESS, FALLBACK, "PARTIAL");
    private E30CorpusManifest() { }

    private static E30Corpus decisionHistory(String caseId) {
        if ("T03-DRAFT".equals(caseId)) {
            return new E30Corpus(caseId, Map.of(
                    ADD, new E30Corpus.Slot("N", ADD, ORIGINAL, MANUAL, "DRAFT_ADD", SUCCESS),
                    "replace", new E30Corpus.Slot("N", "replace", ORIGINAL, MANUAL, "DRAFT_REPLACE", SUCCESS)));
        }
        if ("T03-EDITS".equals(caseId)) {
            var slots = new LinkedHashMap<String, E30Corpus.Slot>();
            for (String stage : List.of("shorten", "move", "past", "future")) {
                slots.put(stage, new E30Corpus.Slot("N", stage, ORIGINAL, MANUAL, stage, SUCCESS));
            }
            return new E30Corpus(caseId, slots);
        }
        if (Set.of("T03-AI", "T03-RULE_BASED", "T03-MANUAL").contains(caseId)) {
            var slots = new LinkedHashMap<String, E30Corpus.Slot>();
            String source = caseId.substring(4);
            for (String stage : List.of("origin", "same", "pin", "unpin", "other", "apply")) {
                slots.put(stage, new E30Corpus.Slot("N", source, stage.equals("origin") ? ORIGINAL : COPY,
                        source, stage, SUCCESS));
            }
            return new E30Corpus(caseId, slots);
        }
        if ("MANUAL-ADD-PATCH-REPLACE".equals(caseId)) {
            return new E30Corpus(caseId, Map.of(
                    ADD, new E30Corpus.Slot("N", ADD, ORIGINAL, MANUAL, "ADD", SUCCESS),
                    "patch", new E30Corpus.Slot("N", ADD, COPY, MANUAL, "PATCH", SUCCESS),
                    "replace", new E30Corpus.Slot("N", "replace", ORIGINAL, MANUAL, "REPLACE", SUCCESS)));
        }
        throw new IllegalArgumentException(caseId);
    }

    static E30Corpus open(String caseId) {
        if (caseId.matches("F08-(GENERATE|REPLAN|MANUAL)-(EARLY|LATE)")) {
            String mode = caseId.split("-")[1];
            String source = mode.equals(MANUAL) ? mode : RULE_BASED;
            return new E30Corpus(caseId, Map.of(
                    "origin", new E30Corpus.Slot("N", mode, ORIGINAL, source, mode, SUCCESS),
                    COPY, new E30Corpus.Slot("N", mode, COPY, source, "PATCH", SUCCESS)));
        }

        if (caseId.startsWith("T03-") || caseId.equals("MANUAL-ADD-PATCH-REPLACE")) {
            return decisionHistory(caseId);
        }
        if ("SUMMARY-TIED".equals(caseId)) {
            return new E30Corpus(caseId, Map.of());
        }
        if (Set.of("LEGACY-NULL", "LEGACY-INCOMPLETE", "LEGACY-MISMATCH", "LEGACY-VALID")
                .contains(caseId)) {
            return new E30Corpus(caseId, Map.of(
                    "origin", new E30Corpus.Slot("L", "legacy", ORIGINAL, "LEGACY", GENERATE, SUCCESS),
                    COPY, new E30Corpus.Slot("L", "legacy", COPY, "LEGACY", MANUAL, SUCCESS)));
        }
        if (Set.of("T04-MIXED-HISTORY", "T04-V1-HISTORY", "T04-LEGACY-HISTORY").contains(caseId)) {
            return history(caseId);
        }
        return strategyCase(caseId);
    }

    private static E30Corpus strategyCase(String caseId) {
        if (caseId.equals("NATIVE-FALLBACK") || caseId.equals("NATIVE-RESCUE")) {
            String outcome = caseId.endsWith(FALLBACK) ? FALLBACK : "PARTIAL";
            var slots = new LinkedHashMap<String, E30Corpus.Slot>();
            for (int i = 0; i < 2; i++) {
                String slot = "new-" + i;
                slots.put(slot, new E30Corpus.Slot("N", slot, ORIGINAL,
                        outcome.equals(FALLBACK) ? RULE_BASED : "AI", GENERATE, outcome));
            }
            return new E30Corpus(caseId, slots);
        }
        return matrix(caseId);
    }

    private static E30Corpus history(String caseId) {
        Map<String, E30Corpus.Slot> history = new LinkedHashMap<>();
        var decisions = caseId.equals("T04-V1-HISTORY") ? List.of("v1", "v1-pin")
                : List.of("legacy-valid", "legacy-null", "legacy-malformed", "legacy-manual", "legacy-pin",
                        caseId.equals("T04-MIXED-HISTORY") ? "v1" : "legacy-editable");
        for (String decision : decisions) {
            String label = decision.startsWith("v1") ? "N" : "L";
            String writer = decision.startsWith("v1") ? RULE_BASED : "LEGACY";
            history.put(decision + "-origin",
                    new E30Corpus.Slot(label, decision, ORIGINAL, writer, "HISTORY", SUCCESS));
            for (String stage : List.of("replan-1", "replan-2", "manual-copy", "archive",
                    "manual-again", "archive-again")) {
                history.put(decision + "-" + stage, new E30Corpus.Slot(label, decision, COPY, writer, stage, SUCCESS));
            }
        }
        return new E30Corpus(caseId, history);
    }

    private static E30Corpus matrix(String caseId) {
        String[] parts = caseId.split("-");
        validateMatrix(caseId, parts);
        Map<String, E30Corpus.Slot> slots = new LinkedHashMap<>();
        String writer = "DETERMINISTIC".equals(parts[0]) || FALLBACK.equals(parts[2]) ? RULE_BASED : "AI";
        if (GENERATE.equals(parts[1])) {
            slots.put("new-0", new E30Corpus.Slot("N", "new-0", ORIGINAL, writer, parts[1], parts[2]));
            slots.put("new-1", new E30Corpus.Slot("N", "new-1", ORIGINAL, writer, parts[1], parts[2]));
        } else {
            slots.put("new-0", new E30Corpus.Slot("N", "new-0", ORIGINAL, writer, parts[1], parts[2]));
            for (int i = 0; i < 2; i++) {
                slots.put("origin-" + i,
                        new E30Corpus.Slot("N", "base-" + i, ORIGINAL, RULE_BASED, GENERATE, SUCCESS));
                slots.put("copy-" + i, new E30Corpus.Slot("N", "base-" + i, COPY, RULE_BASED, parts[1], parts[2]));
            }
        }
        return new E30Corpus(caseId, slots);
    }

    private static void validateMatrix(String caseId, String[] parts) {
        if (parts.length != 3 || !STRATEGIES.contains(parts[0]) || !OUTCOMES.contains(parts[2])
                || !(GENERATE.equals(parts[1]) || "REPLAN".equals(parts[1]))
                || ("DETERMINISTIC".equals(parts[0]) && !SUCCESS.equals(parts[2]))) {
            throw new IllegalArgumentException("case is not in the frozen matrix: " + caseId);
        }
    }

}
