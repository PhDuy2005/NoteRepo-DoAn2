package com.uit.se.doan2.edumate;

import java.util.List;
import java.util.Set;

import com.uit.se.doan2.edumate.planning.service.PlanningQueryService.Explanation;

/** Deliberately narrow scoring controls; not the full E30 corpus evaluator. */
final class E30NegativeControlMetrics {
    private E30NegativeControlMetrics() { }

    record Metric(int numerator, int denominator, String status) { }

    static Metric newCoverage(List<Explanation> observations) {
        int passed = (int) observations.stream().filter(e -> "GROUNDED".equals(e.status())
                && e.text() != null && !e.text().isBlank() && !e.factors().isEmpty()).count();
        return evaluate(observations.size(), observations.size() - passed, true);
    }

    static Metric history(Explanation old, Explanation copy) {
        boolean same = old.status().equals(copy.status()) && java.util.Objects.equals(old.text(), copy.text())
                && old.factors().equals(copy.factors());
        return evaluate(1, same ? 0 : 1, true);
    }

    static int[] legacy(List<Explanation> observations) {
        int insufficient = (int) observations.stream()
                .filter(e -> "INSUFFICIENT_EVIDENCE".equals(e.status())).count();
        return new int[] {insufficient, observations.size()};
    }

    static Metric evaluate(int total, int failures, boolean complete) {
        if (failures < 0 || failures > total) {
            throw new IllegalArgumentException("invalid evidence");
        }
        String status = failures > 0 ? "FAIL" : total == 0 || !complete ? "NOT VERIFIED" : "PASS";
        return new Metric(total - failures, total, status);
    }

    static boolean completeStrategies(Set<String> observed) {
        return observed.containsAll(Set.of("DETERMINISTIC", "WORKFLOW", "SINGLE_AGENT", "MULTI_AGENT"));
    }
}
