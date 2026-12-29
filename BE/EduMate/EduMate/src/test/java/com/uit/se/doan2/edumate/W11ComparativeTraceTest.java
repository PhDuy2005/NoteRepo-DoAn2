package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.W11ComparativeTest.Span;

class W11ComparativeTraceTest {
    @Test
    void onlineGroupsFourPlannerTurnsAndMeasuresRealOverlap() {
        assertThat(W11ComparativeTest.validateSpans(online(245, 255), true, true)).isEqualTo(5);
    }

    @Test
    void onlineAcceptsDifferentNumbersOfTurnsInEachInvocation() {
        var spans = online(245, 255);
        spans.remove(4);
        spans.add(span("planner", "p1", "s1", 310, 320));
        assertThat(W11ComparativeTest.validateSpans(spans, true, true)).isEqualTo(5);
    }

    @Test
    void onlineSequentialTurnsHaveNoOverlap() {
        assertThat(W11ComparativeTest.validateSpans(online(300, 310), true, false)).isZero();
    }

    @Test
    void overlapSumsIntersectionsAcrossPlannerTurns() {
        assertThat(W11ComparativeTest.validateSpans(online(225, 255), true, true)).isEqualTo(10);
    }

    @Test
    void sequentialRejectsCriticBeforeRepairEvenWithoutOverlap() {
        assertThatThrownBy(() -> W11ComparativeTest.validateSpans(online(211, 219), true, false))
                .isInstanceOf(AssertionError.class);
    }
    @Test
    void offlineLegacySingleTurnPerPlannerStillWorks() {
        var spans = List.of(span("supervisor", "s0", "", 0, 10),
                span("planner", "p0", "s0", 20, 30), span("supervisor", "s1", "", 40, 50),
                span("planner", "p1", "s1", 60, 80), span("critic", "c1", "s1", 70, 90),
                span("supervisor", "s2", "", 100, 110));
        assertThat(W11ComparativeTest.validateSpans(spans, false, true)).isEqualTo(10);
    }

    @Test
    void criticInGapBetweenPlannerTurnsDoesNotCountAsOverlap() {
        assertThatThrownBy(() -> W11ComparativeTest.validateSpans(online(235, 245), true, true))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void differentPlannerInvocationCannotBeMerged() {
        var spans = online(245, 255);
        spans.set(3, span("planner", "other", "s0", 40, 50));
        assertThatThrownBy(() -> W11ComparativeTest.validateSpans(spans, true, true))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void supervisorTurnsMayShareInvocationId() {
        var spans = online(245, 255);
        spans.set(0, span("supervisor", "s1", "", 0, 10));
        for (int i = 1; i <= 4; i++) {
            var turn = spans.get(i);
            spans.set(i, span("planner", "p0", "s1", turn.startNs(), turn.endNs()));
        }
        spans.set(11, span("supervisor", "s1", "", 400, 410));
        assertThat(W11ComparativeTest.validateSpans(spans, true, true)).isEqualTo(5);
    }

    @Test
    void wrongRepairParentIsRejected() {
        var spans = online(245, 255);
        spans.set(6, span("planner", "p1", "s0", 220, 230));
        assertThatThrownBy(() -> W11ComparativeTest.validateSpans(spans, true, true))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void initialPlannerAfterSecondSupervisorIsRejected() {
        var spans = online(245, 255);
        spans.set(4, span("planner", "p0", "s0", 210, 215));
        assertThatThrownBy(() -> W11ComparativeTest.validateSpans(spans, true, true))
                .isInstanceOf(AssertionError.class);
    }

    private static ArrayList<Span> online(long criticStart, long criticEnd) {
        return new ArrayList<>(List.of(span("supervisor", "s0", "", 0, 10),
                span("planner", "p0", "s0", 20, 30), span("planner", "p0", "s0", 40, 50),
                span("planner", "p0", "s0", 60, 70), span("planner", "p0", "s0", 80, 90),
                span("supervisor", "s1", "", 200, 210),
                span("planner", "p1", "s1", 220, 230), span("planner", "p1", "s1", 250, 260),
                span("planner", "p1", "s1", 270, 280), span("planner", "p1", "s1", 290, 300),
                span("critic", "c1", "s1", criticStart, criticEnd),
                span("supervisor", "s2", "", 400, 410)));
    }

    private static Span span(String role, String invocation, String parent, long start, long end) {
        return new Span(role, invocation, parent, start, end);
    }
}
