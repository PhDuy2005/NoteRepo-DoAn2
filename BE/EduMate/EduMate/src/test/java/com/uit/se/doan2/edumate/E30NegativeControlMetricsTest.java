package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Test;

class E30NegativeControlMetricsTest {
    @Test
    void emptyOrIncompleteEvidenceCannotPassAndCounterexampleWins() {
        var empty = E30NegativeControlMetrics.evaluate(0, 0, true);
        assertThat(empty.status()).isEqualTo("NOT VERIFIED");
        assertThat(empty.denominator()).isZero();
        var missingStrategy = E30NegativeControlMetrics.completeStrategies(
                Set.of("DETERMINISTIC", "WORKFLOW", "SINGLE_AGENT"));
        assertThat(missingStrategy).isFalse();
        assertThat(E30NegativeControlMetrics.evaluate(1, 0, missingStrategy).status()).isEqualTo("NOT VERIFIED");
        assertThat(E30NegativeControlMetrics.evaluate(1, 1, missingStrategy).status()).isEqualTo("FAIL");
        assertThat(E30NegativeControlMetrics.legacy(java.util.List.of())).containsExactly(0, 0);
        assertThat(E30NegativeControlMetrics.completeStrategies(
                Set.of("DETERMINISTIC", "WORKFLOW", "SINGLE_AGENT", "MULTI_AGENT"))).isTrue();
    }
}
