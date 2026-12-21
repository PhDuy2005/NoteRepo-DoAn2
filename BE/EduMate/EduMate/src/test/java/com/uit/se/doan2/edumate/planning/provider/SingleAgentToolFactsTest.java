package com.uit.se.doan2.edumate.planning.provider;

import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.BASELINE;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.CAPACITY;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.DEMAND;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.EMPTY;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.MODEL;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.REF;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.VALIDATE;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.allocation;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.completion;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.submitFrom;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.toolResult;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.turn;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy.AgentPolicy;
import com.uit.se.doan2.edumate.planning.engine.PlanningAgentFacts;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Interval;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.TaskDemand;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.planning.trace.TraceVersions;

class SingleAgentToolFactsTest {
    private static final LocalDate WEEK = LocalDate.of(2026, 12, 21);
    private static final String CODE = "code";
    private static final String BASELINE_INVALID = "BASELINE_INVALID";

    @Test
    void baselineUnavailableIsFailureInTraceAndNeverIssuesCandidate(@TempDir Path directory) throws Exception {
        var monday = WEEK.atStartOfDay();
        var snapshot = new PlanningSnapshot(1, WEEK, monday, ZoneOffset.UTC, PlanningEngine.RULES_VERSION,
                120, 60, "MORNING", List.of(), List.of(new TaskDemand(93112, 1, monday.plusHours(18), 1, 30, 45)),
                List.of());
        assertThat(PlanningEngine.generate(snapshot).valid()).isFalse();
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        var run = trace.start(new TraceVersions("fixture", null, MODEL));
        try (var endpoint = new SingleAgentHttpFixture(List.of(
                turn("first", BASELINE, EMPTY), request -> completion("stop", List.of())))) {
            assertThat(endpoint.execute(trace, run, 3, AgentPolicy.current(), snapshot)).isNull();
            JsonNode reply = toolResult(endpoint.requests().getLast(), 3);
            assertThat(reply.path(CODE).asString()).isEqualTo(BASELINE_INVALID);
            assertThat(reply.size()).isEqualTo(1);
        }
        var events = Files.readAllLines(directory.resolve(run.id() + ".jsonl")).stream()
                .map(SingleAgentTools.JSON::readTree).toList();
        assertThat(events.stream().filter(e -> "tool_call".equals(e.path("type").asString())))
                .singleElement().satisfies(event -> {
                    assertThat(event.path("status").asString()).isEqualTo("failed");
                    assertThat(event.path("error").asString()).isEqualTo(BASELINE_INVALID);
                    assertThat(event.toString()).doesNotContain("93112");
                });
    }

    @Test
    void nativeReadFactsAndVerifierFollowW5OnTheSameMultiTaskSnapshot() throws Exception {
        var snapshot = constrainedSnapshot();
        var baseline = PlanningEngine.generate(snapshot);
        assertThat(baseline.valid()).isTrue();
        try (var endpoint = new SingleAgentHttpFixture(List.of(
                turn("demand", DEMAND, EMPTY), turn("capacity", CAPACITY, EMPTY), turn("baseline", BASELINE, EMPTY),
                turn("inferior", VALIDATE, allocation(645, 675)),
                turn("verified", VALIDATE, allocation(645, 705)), submitFrom("selected", 11)))) {
            var result = endpoint.execute(null, null, 3, AgentPolicy.current(), snapshot);
            assertThat(result).isNotNull();
            assertThat(result.valid()).isTrue();
            assertThat(result.allocations()).containsAll(snapshot.protectedAllocations());
            assertThat(PlanningEngine.comparePriority(snapshot, result, baseline)).isZero();
            verifyFactReplies(endpoint.requests().getLast(), baseline, snapshot);
        }
    }

    @Test
    void nativeVerifierRejectsBusyBufferCapAndDemandViolations() throws Exception {
        try (var endpoint = new SingleAgentHttpFixture(List.of(
                turn("busy", VALIDATE, allocation(550, 590)), turn("buffer", VALIDATE, allocation(635, 675)),
                turn("cap-and-demand", VALIDATE, allocation(645, 706)),
                turn("read", DEMAND, EMPTY)))) {
            assertThat(endpoint.execute(null, null, 3, AgentPolicy.current(), constrainedSnapshot())).isNull();
            var history = endpoint.requests().getLast();
            assertThat(toolResult(history, 3).path("violations").toString()).contains("UNAVAILABLE");
            assertThat(toolResult(history, 5).path("violations").toString()).contains("BREAK_OR_OVERLAP");
            assertThat(toolResult(history, 7).path("violations").toString())
                    .contains("DAILY_CAP", "DEMAND_EXCEEDED");
            for (int index : List.of(3, 5, 7)) {
                assertThat(toolResult(history, index).has(REF)).isFalse();
            }
        }
    }

    private static void verifyFactReplies(JsonNode history, PlanningEngine.Result baseline, PlanningSnapshot snapshot) {
        var demand = toolResult(history, 3).get("tasks");
        assertThat(demand).hasSize(3);
        assertThat(demand.get(0).path("task").asString()).isEqualTo("t1");
        assertThat(demand.get(0).path("importance").asInt()).isEqualTo(4);
        assertThat(demand.get(0).path("protectedMinutes").asInt()).isEqualTo(30);
        assertThat(demand.get(0).path("reservedOtherWeeksMinutes").asInt()).isEqualTo(30);
        assertThat(demand.get(0).path("unscheduledMinutes").asInt()).isEqualTo(60);
        assertThat(demand.get(1).path("protectedMinutes").asInt()).isZero();
        assertThat(demand.get(1).path("importance").asInt()).isEqualTo(4);
        assertThat(demand.get(2).path("importance").asInt()).isEqualTo(1);

        var capacity = toolResult(history, 5);
        var monday = capacity.path("days").get(0);
        assertThat(capacity.path("kind").asString()).isEqualTo("UPPER_BOUND");
        assertThat(monday.path("dailyRemaining").asInt()).isEqualTo(60);
        assertThat(monday.path("upperBoundMinutes").asInt()).isEqualTo(60);
        assertThat(monday.path("free").toString()).isEqualTo("[[541,570],[645,705]]");
        assertThat(capacity.path("days").get(1).path("upperBoundMinutes").asInt()).isZero();

        var totals = toolResult(history, 7);
        var w5Minutes = PlanningAgentFacts.baselineMinutes(snapshot, baseline);
        assertThat(totals.path("totals")).hasSize(3);
        assertThat(totals.path("totals").get(0).path("minutes").asInt()).isEqualTo(w5Minutes.get(93112L));
        assertThat(totals.path("totals").get(1).path("minutes").asInt()).isZero();
        assertThat(totals.path("totals").get(2).path("minutes").asInt()).isZero();
        assertThat(totals.has(REF)).isFalse();
        assertThat(toolResult(history, 9).path("violations").toString()).contains("PRIORITY_BELOW_FALLBACK");
        assertThat(history.toString()).doesNotContain("93112", "93113", "93114", "93115");
    }

    private static PlanningSnapshot constrainedSnapshot() {
        var monday = WEEK.atStartOfDay();
        var deadline = monday.plusMinutes(705);
        return new PlanningSnapshot(1, WEEK, monday.plusMinutes(540).plusSeconds(3), ZoneOffset.UTC,
                PlanningEngine.RULES_VERSION, 120, 60, "MORNING",
                List.of(new Interval(monday.plusMinutes(570), monday.plusMinutes(600)),
                        new Interval(deadline, monday.plusDays(7))),
                List.of(new TaskDemand(93114, 1, deadline, 1, 60, 0),
                        new TaskDemand(93113, 1, deadline, 4, 60, 0), new TaskDemand(93112, 1, deadline, 4, 120, 30),
                        new TaskDemand(93115, 2, deadline, 5, 60, 0)),
                List.of(new Allocation(41, 93113, monday.plusMinutes(450), monday.plusMinutes(480), false, true),
                        new Allocation(42, 93112, monday.plusMinutes(600), monday.plusMinutes(630), true, false)));
    }
}
