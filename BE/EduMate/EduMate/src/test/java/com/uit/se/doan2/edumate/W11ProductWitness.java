package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

import com.uit.se.doan2.edumate.W11ComparativeTest.Probe;
import com.uit.se.doan2.edumate.W11Oracle.Input;
import com.uit.se.doan2.edumate.W11Oracle.Row;
import com.uit.se.doan2.edumate.W11Oracle.Verdict;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunTerminal;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;

final class W11ProductWitness {
    private static final String EVENT_TYPE = "type";

    record Run(long id, long draft, int calls, PlanningRunTerminal terminal, Path traceDirectory,
            Instant workerReturnedAt) {}

    record Quality(int demandMinutes, int allocatedMinutes, int unmetMinutes, int mutableMinutes,
            int sessionCount, Map<Long, Long> mutableSessionsByTask, List<Integer> priorityVector,
            List<Integer> baselineVector, Integer preferredMutableMinutes, int protectedCoverageMinutes,
            int freeCapacityMinutes) {}

    private W11ProductWitness() { }

    static void record(Probe probe, Input input, List<Row> rows, Verdict verdict, Run run,
            JdbcTemplate jdbc) throws Exception {
        var terminal = run.terminal();
        var timeline = jdbc.queryForMap("""
                select timestampdiff(microsecond,created_at,claimed_at) / 1000 as queueMs,
                  timestampdiff(microsecond,created_at,updated_at) / 1000 as elapsedMs,
                  timestampdiff(microsecond,created_at,deadline_at) / 1000 as limitMs,
                  revision_id as revisionId, trace_correlation_id as correlationId
                  from planning_run where id=?
                """, run.id());
        var trace = witnessTrace(run.traceDirectory(), terminal, run.calls(), (String) timeline.get("correlationId"));
        var browser = verifyBrowser(probe, run.id(), run.draft());
        var accepted = jdbc.queryForObject("select created_at from planning_run where id=?", Timestamp.class, run.id());
        assertThat(accepted).isNotNull();
        long postCommitBound = Duration.between(accepted.toInstant(), run.workerReturnedAt()).toMillis();
        timeline.put("acceptedToWorkerReturnMs", postCommitBound);
        long activeDuplicates = jdbc.queryForObject("""
                select count(*) from
                  (select p.plan_id from plan_revision p join plan_revision d on d.plan_id=p.plan_id
                   where d.id=? and p.state='ACTIVE' group by p.plan_id having count(*)>1) duplicates
                """, Long.class, run.draft());
        long stale = jdbc.queryForObject("""
                select count(*) from plan_revision r join student_profile p on p.user_id=r.owner_id
                where r.id=? and r.input_version<>p.input_version
                """, Long.class, run.draft());
        W11Harness.save(probe + "-metrics.json", Map.of(
                "oracle", verdict, "quality", quality(probe, input, rows, verdict),
                "persisted", timeline, "trace", trace, "browser", browser,
                "reliability", Map.of("deniedCrossOwnerReads", 2, "duplicateActive", activeDuplicates,
                        "stalePublications", stale),
                "protectedExpected", input.active().size(),
                "protectedPreserved", input.active().stream().filter(rows::contains).count()));
        assertThat(activeDuplicates).isZero();
        assertThat(stale).isZero();
        assertThat(((Number) timeline.get("revisionId")).longValue()).isEqualTo(run.draft());
        assertThat(((Number) timeline.get("limitMs")).doubleValue()).isEqualTo(60_000);
        assertThat(((Number) timeline.get("queueMs")).doubleValue()).isBetween(0.0, 55_000.0);
        assertThat(((Number) timeline.get("elapsedMs")).doubleValue()).isBetween(0.0, 59_999.999);
        assertThat(postCommitBound).isBetween(0L, 59_999L);
        assertThat(terminal.queueMillis() + terminal.computeMillis()).isLessThan(55_000);
    }

    private static JsonNode verifyBrowser(Probe probe, long run, long draft) throws Exception {
        if (!probe.browser()) {
            return W11Harness.JSON.nullNode();
        }
        var browser = W11Harness.JSON.readTree(Path.of(System.getenv("W11_DIR"), probe + "-browser.json").toFile());
        assertThat(browser.path("runId").asLong()).isEqualTo(run);
        assertThat(browser.path("revisionId").asLong()).isEqualTo(draft);
        assertThat(browser.path("uiMatchesApi").asBoolean()).isTrue();
        return browser;
    }

    private static Map<String, Object> witnessTrace(Path path, PlanningRunTerminal receipt, int calls,
            String correlation) throws Exception {
        List<Path> files;
        try (var listing = Files.list(path)) {
            files = listing.filter(file -> file.toString().endsWith(".jsonl")).toList();
        }
        assertThat(files).hasSize(1);
        var events = Files.readAllLines(files.getFirst()).stream().map(W11Harness.JSON::readTree).toList();
        assertThat(events).allMatch(event -> correlation.equals(event.path("correlation_id").asString()));
        var models = events.stream().filter(event -> event.path(EVENT_TYPE).asString().equals("model_call")).toList();
        assertThat(models).hasSize(calls)
                .allMatch(model -> model.path("input").isNull() && model.path("output").isNull());
        var completed = events.stream().filter(event -> event.path(EVENT_TYPE).asString().equals("lifecycle")
                && event.path("status").asString().equals("completed")).toList();
        assertThat(completed).hasSize(1);
        var end = completed.getFirst();
        assertThat(end.path("outcome").asString()).isEqualTo(receipt.outcome());
        assertThat(end.path("termination").asString()).isEqualTo(receipt.termination());
        assertThat(end.path("actual_strategy").asString()).isEqualTo(receipt.actualStrategy().name());
        assertThat(end.path("requested_strategy").asString()).isEqualTo(receipt.actualStrategy().name());
        assertThat(end.path("provenance").asString()).isEqualTo(receipt.provenance());
        assertThat(end.path("model_calls").asInt(0)).isEqualTo(calls);
        assertThat(end.path("tool_calls").asInt(0)).isEqualTo(zero(receipt.toolCalls()));
        assertThat(end.path("delegations").asInt(0)).isEqualTo(zero(receipt.delegations()));
        int input = models.stream().mapToInt(event -> event.path("tokens_in").asInt(-1)).sum();
        int output = models.stream().mapToInt(event -> event.path("tokens_out").asInt(-1)).sum();
        assertThat(input).isEqualTo(calls * 8);
        assertThat(output).isEqualTo(calls * 3);
        assertThat(end.path("tokens_in").asInt(0)).isEqualTo(input);
        assertThat(end.path("tokens_out").asInt(0)).isEqualTo(output);
        long invalidArgs = events.stream().filter(event -> event.path(EVENT_TYPE).asString().equals("tool_call")
                && event.path("error").asString().equals("INVALID_ARGUMENTS")).count();
        return Map.of("verdict", "PASS", "completed", end, "httpCalls", calls, "usageResponses", models.size(),
                "inputTokens", input, "outputTokens", output, "invalidToolArguments", invalidArgs,
                "firstCandidateFromTrace", firstCandidate(events, receipt.actualStrategy()));
    }

    static String firstCandidate(List<JsonNode> events, PlanningStrategyType strategy) {
        return switch (strategy) {
            case DETERMINISTIC -> "N/A";
            case WORKFLOW -> events.stream().filter(event -> event.path(EVENT_TYPE).asString().equals("verifier"))
                    .findFirst().map(event -> event.path("status").asString().equals("success") ? "VALID" : "INVALID")
                    .orElse("UNAVAILABLE");
            case SINGLE_AGENT, MULTI_AGENT -> events.stream()
                    .filter(event -> event.path(EVENT_TYPE).asString().equals("tool_call")
                            && event.path("tool").asString().equals("validate_plan")
                            && !event.path("error").asString().equals("INVALID_ARGUMENTS")
                            && (strategy == PlanningStrategyType.SINGLE_AGENT
                                || event.path("role").asString().equals("planner")))
                    .findFirst().map(W11ProductWitness::validationVerdict)
                    .orElse("UNAVAILABLE");
        };
    }

    private static String validationVerdict(JsonNode event) {
        String status = event.path("status").asString();
        if (status.equals("success")) {
            return "VALID";
        }
        if (status.equals("failed") && event.path("error").asString().equals("VALIDATION_FAILED")) {
            return "INVALID";
        }
        // An admitted call, operational failure, or later verified candidate cannot establish first-pass validity.
        return "UNAVAILABLE";
    }

    private static int zero(Integer count) {
        return count == null ? 0 : count;
    }

    private static Quality quality(Probe probe, Input input, List<Row> rows, Verdict verdict) {
        var mutable = rows.stream().filter(row -> !input.active().contains(row)).toList();
        int preferred = mutable.stream().mapToInt(row -> Math.max(0,
                row.end() - Math.max(row.start(), row.start() / W11Oracle.DAY * W11Oracle.DAY + 1080))).sum();
        int demand = input.tasks().stream().mapToInt(W11Oracle.Demand::remaining).sum();
        int allocated = verdict.vector().stream().mapToInt(Integer::intValue).sum();
        int mutableMinutes = mutable.stream().mapToInt(row -> row.end() - row.start()).sum();
        return new Quality(demand, allocated, demand - allocated, mutableMinutes, mutable.size(),
                mutable.stream().collect(Collectors.groupingBy(Row::task, Collectors.counting())),
                verdict.vector(), probe.fixture().floor(), probe.fixture().preference().equals("EVENING")
                        ? preferred : null, allocated - mutableMinutes, freeCapacity(input));
    }

    private static int freeCapacity(Input input) {
        var busy = input.unavailable();
        int[] occupied = new int[7];
        for (Row row : input.active()) {
            int day = row.start() / W11Oracle.DAY;
            occupied[day] += row.end() - row.start();
            busy.set(Math.max(day * W11Oracle.DAY, row.start() - 15),
                    Math.min((day + 1) * W11Oracle.DAY, row.end() + 15));
        }
        busy.set(0, input.cutoff());
        return java.util.stream.IntStream.range(0, 7).map(day -> {
            int start = day * W11Oracle.DAY;
            int clear = W11Oracle.DAY - busy.get(start, start + W11Oracle.DAY).cardinality();
            return Math.min(clear, Math.max(0, input.cap() - occupied[day]));
        }).sum();
    }
}
