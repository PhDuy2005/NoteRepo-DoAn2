package com.uit.se.doan2.edumate.planning.provider;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import tools.jackson.databind.JsonNode;

/** Validates bounded advisory feedback; the planning engine remains authoritative. */
final class PlanningReview {
    private static final Set<String> HARD = Set.of("ELIGIBILITY", "WINDOW", "DEADLINE", "BUSY", "GAPS",
            "PROTECTED", "DEMAND", "CAP", "PRIORITY", "DURATION_ALIGNMENT");
    private static final Set<String> SOFT = Set.of("PREFERENCE", "FRAGMENTATION", "DISTRIBUTION");
    private static final Set<String> SUGGESTIONS = Set.of("RECHECK", "RESCHEDULE", "REALLOCATE");

    private PlanningReview() { }

    record Assessment(boolean approved, String feedback) { }

    static String feedbackTemplate() {
        return "AI review opinion: revisit <closed hard issue code>:<closed suggestion code>.";
    }

    static String instruction() {
        return "Review the plan for eligibility, planning window and cutoff, deadlines, busy intervals,"
                + " 15 minute gaps, protected sessions, demand, daily cap, priority, duration and minute alignment."
                + " Preference, fragmentation and distribution are advisory."
                + " Return JSON only: {\"verdict\":\"ACCEPT or REVISE\",\"issues\":["
                + "{\"code\":\"CODE\",\"suggestionCode\":\"SUGGESTION\"}]}."
                + " CODE is one of ELIGIBILITY, WINDOW, DEADLINE, BUSY, GAPS, PROTECTED, DEMAND, CAP,"
                + " PRIORITY, DURATION_ALIGNMENT, PREFERENCE, FRAGMENTATION, DISTRIBUTION."
                + " SUGGESTION is RECHECK, RESCHEDULE or REALLOCATE."
                + " ACCEPT requires no hard issues; REVISE requires at least one hard issue."
                + " Do not add fields, identifiers or prose.";
    }

    static Assessment evaluate(JsonNode review) {
        validateEnvelope(review);
        List<String> failed = hardIssues(review.get("issues"));
        boolean approved = "ACCEPT".equals(review.get("verdict").asString());
        if (approved != failed.isEmpty()) {
            throw new IllegalArgumentException("inconsistent review verdict");
        }
        String feedback = approved ? "" : "\nAI review opinion: revisit " + String.join(", ", failed) + ".";
        return new Assessment(approved, feedback);
    }

    private static void validateEnvelope(JsonNode review) {
        PlanningProviderRows.exact(review, Set.of("verdict", "issues"));
        JsonNode verdict = review.get("verdict");
        JsonNode issues = review.get("issues");
        if (!verdict.isTextual() || !Set.of("ACCEPT", "REVISE").contains(verdict.asString())
                || !issues.isArray() || issues.size() > HARD.size() + SOFT.size()) {
            throw new IllegalArgumentException("invalid review");
        }
    }

    private static List<String> hardIssues(JsonNode issues) {
        List<String> failed = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (JsonNode issue : issues) {
            validateIssue(issue);
            String code = issue.get("code").asString();
            String suggestion = issue.get("suggestionCode").asString();
            if (!seen.add(code)) {
                throw new IllegalArgumentException("invalid review issue");
            }
            if (HARD.contains(code)) {
                failed.add(code + ":" + suggestion);
            }
        }
        return failed;
    }

    private static void validateIssue(JsonNode issue) {
        PlanningProviderRows.exact(issue, Set.of("code", "suggestionCode"));
        JsonNode code = issue.get("code");
        JsonNode suggestion = issue.get("suggestionCode");
        if (!code.isTextual() || !suggestion.isTextual()
                || !(HARD.contains(code.asString()) || SOFT.contains(code.asString()))
                || !SUGGESTIONS.contains(suggestion.asString())) {
            throw new IllegalArgumentException("invalid review issue");
        }
    }
}
