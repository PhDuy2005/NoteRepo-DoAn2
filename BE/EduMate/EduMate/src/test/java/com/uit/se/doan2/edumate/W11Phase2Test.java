package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

import com.uit.se.doan2.edumate.W11Oracle.Demand;
import com.uit.se.doan2.edumate.W11Oracle.Input;
import com.uit.se.doan2.edumate.W11Oracle.Row;
import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService.Action;
import com.uit.se.doan2.edumate.planning.service.PlanningWorker;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

@EnabledIfEnvironmentVariable(named = "W11_DIR", matches = ".+")
class W11Phase2Test extends W11Phase2Harness {
    private static final String ESTIMATED_MINUTES = "estimatedMinutes";

    @Test
    void reservationAcrossWeeks() throws Exception {
        setup("D06", 120);
        int due = W11Oracle.WEEK + 540;
        tasks.patch(user, task, version(), "later", Map.of("deadlineAt", at(due).toString()));
        selectedWeek = WEEK.plusWeeks(1);
        var next = new Input(480, 0, List.of(), List.of(new Demand(1, 540, 30, 120, 0, 0)), List.of());
        draft("D06-next", generate(GENERATE, "next"), next, 60);
        apply();
        remaining(120);
        long reservedPlan = plan;
        long reservedRevision = revision;
        selectedWeek = WEEK;
        var current = new Input(480, 420, List.of(), List.of(new Demand(1, due, 30, 120, 0, 60)), List.of());
        draft("D06-current", generate(GENERATE, "current"), current, 60);
        apply();
        remaining(120);
        assertThat(count(LEDGER)).isZero();
        assertThat(jdbc.queryForObject("select active_revision_id from weekly_study_plan where id=?",
                Long.class, reservedPlan)).isEqualTo(reservedRevision);
    }

    @Test
    void e17() throws Exception {
        var baseline = initial("E17", 60);
        assertThat(enqueue(GENERATE, "again", 409).toString()).contains("REPLAN_REQUIRED");
        assertThat(active()).isEqualTo(revision);
        assertThat(rows(revision)).isEqualTo(baseline);
    }

    @Test
    void e18() throws Exception {
        setup("E18", 60);
        long run = enqueue(GENERATE, "first", 202).path(RUN_ID).asLong();
        var claim = worker.claim();
        assertThat(claim.id()).isEqualTo(run);
        var capture = worker.capture(claim);
        var result = PlanningEngine.generate(capture.inputs().snapshot());
        tasks.patch(user, task, version(), "edit", Map.of(ESTIMATED_MINUTES, 120));
        var proposal = new PlanningProvider.Result(result.allocations(), strategy.provenance());
        worker.publish(claim, capture, proposal);
        read(run, "STALE");
        String terminal = jdbc.queryForObject(TERMINAL, String.class, run);
        advance(422);
        worker.publish(claim, capture, proposal);
        worker.fail(claim);
        assertThat(jdbc.queryForObject(TERMINAL, String.class, run)).isNotNull().isEqualTo(terminal);
        assertThat(count(REVISIONS)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"deadlineAt", ESTIMATED_MINUTES})
    void e19(String field) throws Exception {
        String name = "E19-" + field;
        var original = initial(name, 60);
        long before = revision;
        tasks.patch(user, task, version(), "more", Map.of(ESTIMATED_MINUTES, 120));
        var changed = new Input(480, 420, List.of(), List.of(new Demand(1, 1320, 30, 120, 0, 0)), original);
        draft(name + "-replan", generate(REPLAN, "more"), changed, 120);
        String old = version();
        tasks.patch(user, task, old, "edit", Map.of(field, field.equals("deadlineAt") ? at(1200).toString() : 180));
        http(user, command(path(revision) + APPLY, "stale", old, ""), 409);
        assertThat(active()).isEqualTo(before);
        assertThat(rows(before)).isEqualTo(original);
    }

    private void remaining(int minutes) {
        assertThat(jdbc.queryForObject("select remaining_minutes from academic_task where id=?",
                Integer.class, task)).isEqualTo(minutes);
    }

    private long edit(Action action, Long id, int start, boolean pin, String token, String key) {
        var change = action == Action.REMOVE ? null : new ManualSessionService.Input(task, at(start),
                at(start + 60), pin, token != null, token);
        revision = manual.edit(user, plan, revision, id, "\"" + revision + "\"", key, action, change).revisionId();
        return revision;
    }

    @Test
    void e21() throws Exception {
        setup("E21", 60, new W11Oracle.Busy(1, 720, 840, true));
        var base = draft("E21", generate(GENERATE, "busy"), input, 60);
        long id = base.getFirst().id();
        var conflict = org.junit.jupiter.api.Assertions.assertThrows(AppException.class,
                () -> edit(Action.EDIT, id, 720, false, null, "ask"));
        assertThat(conflict.getStatus().value()).isEqualTo(409);
        String token = (String) conflict.getDetails().get("confirmationFingerprint");
        assertThat(token).isNotBlank();
        for (String wrong : List.of("wrong", token)) {
            assertThatThrownBy(() -> edit(Action.EDIT, id, 750, false, wrong, "old"))
                    .isInstanceOf(AppException.class).extracting("code").isEqualTo(conflict.getCode());
        }
        assertThat(count("manual_override_audit")).isZero();
        assertThat(rows(revision)).isEqualTo(base);
        edit(Action.EDIT, id, 720, false, token, "accept");
        assertThat(rows(revision)).containsExactly(new Row(id, 1, 720, 780, false, false));
        var audit = JSON.readTree(jdbc.queryForObject("select a.details_json from manual_override_audit a"
                + " join plan_session p on p.id=a.allocation_id where a.owner_id=? and a.actor_id=?"
                + " and p.revision_id=? and p.logical_session_id=?", String.class, user, user, revision, id));
        assertThat(audit.path("confirmationFingerprint").asString()).isEqualTo(token);
        assertThat(audit.path(REVISION_ID).asLong()).isEqualTo(revision);
        long confirmed = revision;
        assertThatThrownBy(() -> edit(Action.EDIT, id, 720, false, token, "reused"))
                .isInstanceOf(AppException.class).extracting("code").isEqualTo(conflict.getCode());
        assertThat(count("manual_override_audit")).isOne();
        assertThat(rows(confirmed)).containsExactly(new Row(id, 1, 720, 780, false, false));
        remaining(60);
    }

    @Test
    void e22() throws Exception {
        var base = initial("E22", 60);
        edit(Action.REMOVE, base.getFirst().id(), 0, false, null, "remove");
        assertThat(rows(revision)).isEmpty();
        remaining(60);
        edit(Action.ADD, null, 660, false, null, "add");
        long id = rows(revision).getFirst().id();
        remaining(60);
        edit(Action.EDIT, id, 750, false, null, "move");
        assertThat(rows(revision)).containsExactly(new Row(id, 1, 750, 810, false, false));
        remaining(60);
    }

    private JsonNode check(long owner, Row row, String key, String payload, int status) throws Exception {
        return http(owner, command(path(revision) + SESSIONS + row.id() + CHECK, key,
                "\"" + revision + "\"", payload), status);
    }

    @ParameterizedTest
    @ValueSource(strings = {"E23", "E24"})
    void progress(String name) throws Exception {
        var original = initial(name, 120);
        assertThat(original).hasSize(2);
        advance(original.getLast().end() + 1);
        boolean duplicate = name.equals("E23");
        String body = duplicate ? DONE : "{\"outcome\":\"PARTIALLY_COMPLETED\",\"actualMinutes\":25}";
        var receipt = check(user, original.getFirst(), "first", body, 201);
        assertThat(check(user, original.getFirst(), "first", body, 201)).isEqualTo(receipt);
        assertThat(check(user, original.getFirst(), "retry", body, 201)).isEqualTo(receipt);
        String missed = "{\"outcome\":\"MISSED\"}";
        check(user, original.getLast(), "first", missed, 409);
        if (!duplicate) {
            check(user, original.getLast(), "second", missed, 201);
        }
        int expected = duplicate ? 60 : 25;
        var summary = http(user, get("/api/v1/weeks/" + WEEK + "/progress"), 200);
        assertThat(summary.path("actualMinutes").asInt()).isEqualTo(expected);
        assertThat(summary.path("missedCount").asInt()).isEqualTo(duplicate ? 0 : 1);
        assertThat(count(LEDGER)).isEqualTo(duplicate ? 1 : 2);
        assertThat(count(REVISIONS)).isOne();
        assertThat(jdbc.queryForObject("select sum(actual_minutes) from session_check_in where owner_id=?",
                Integer.class, user)).isEqualTo(expected);
        assertThat(jdbc.queryForObject("select sum(credited_minutes) from session_check_in where owner_id=?",
                Integer.class, user)).isEqualTo(expected);
        remaining(120 - expected);
        save(name + "-progress.json", List.of(expected, count(LEDGER), 120 - expected));
    }

    @ParameterizedTest
    @ValueSource(strings = {"E25", "E26", "E27"})
    void protectedRows(String name) throws Exception {
        var base = initial(name, 180);
        assertThat(base).hasSize(3);
        int cutoff = 420;
        if (name.equals("E25")) {
            cutoff = base.get(1).start() + 10;
            advance(cutoff);
            assertThat(base.getFirst().end()).isLessThan(cutoff);
        } else {
            var last = base.getLast();
            edit(Action.EDIT, last.id(), last.start(), true, null, "pin");
            base = rows(revision);
            assertThat(base.getLast().pin()).isTrue();
            assertThat(base.getLast().id()).isEqualTo(last.id());
            tasks.patch(user, task, version(), "effort", Map.of(ESTIMATED_MINUTES, 240));
        }
        long before = revision;
        if (name.equals("E27")) {
            var pin = base.getLast();
            availability.mutate(user, "POST", null, version(), "conflict", Map.of(TITLE, "Seminar",
                    "kind", "ONE_OFF", "localDate", WEEK.toString(),
                    "startMinute", pin.start(), "endMinute", pin.end()));
            var blocked = read(generate(REPLAN, "busy"), "FAILED");
            assertThat(blocked.path("replanOutcome").asString()).isEqualTo("PINNED_CONFLICT");
            assertThat(blocked.path(REVISION_ID).isNull() || !blocked.has(REVISION_ID)).isTrue();
            assertThat(active()).isEqualTo(before);
            assertThat(rows(before)).isEqualTo(base);
            return;
        }
        int effort = name.equals("E25") ? 180 : 240;
        var source = new Input(480, cutoff, List.of(), List.of(new Demand(1, 1320, 30, effort, 0, 0)), base);
        var proposed = draft(name + "-replan", generate(REPLAN, "replan"), source, effort);
        assertThat(active()).isEqualTo(before);
        apply();
        assertThat(rows(active())).isEqualTo(proposed);
        remaining(effort);
        assertThat(count(LEDGER)).isZero();
    }

    @Test
    void checkInDuringReplan() throws Exception {
        var original = initial("race", 120);
        advance(original.getFirst().end() + 1);
        long run = enqueue(REPLAN, "race-replan", 202).path(RUN_ID).asLong();
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var computed = PlanningEngine.generate(captured.inputs().snapshot());
        try (var executor = java.util.concurrent.Executors.newSingleThreadExecutor()) {
            executor.submit(() -> check(user, original.getFirst(), "race-done", DONE, 201))
                    .get(10, java.util.concurrent.TimeUnit.SECONDS);
        }
        worker.publish(claim, captured, new PlanningProvider.Result(computed.allocations(), strategy.provenance()));
        read(run, "STALE");
        assertThat(active()).isEqualTo(revision);
        assertThat(count(REVISIONS)).isOne();
        assertThat(count(LEDGER)).isOne();
        remaining(60);
    }

    @Test
    void killedWorker() throws Exception {
        setup("crash", 60);
        long run = enqueue(GENERATE, "crash", 202).path(RUN_ID).asLong();
        var dir = Path.of(System.getenv("W11_DIR"));
        var ready = dir.resolve("claimed.txt");
        var process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "@" + dir.resolve("worker.args"), W11ClaimProcess.class.getName(), Long.toString(run))
                .redirectErrorStream(true).redirectOutput(dir.resolve("child.log").toFile()).start();
        try {
            long limit = System.nanoTime() + Duration.ofSeconds(90).toNanos();
            while (process.isAlive() && !Files.exists(ready) && System.nanoTime() < limit) {
                Thread.sleep(100);
            }
            assertThat(process.isAlive()).isTrue();
            assertThat(ready).exists();
            read(run, "RUNNING");
        } finally {
            process.destroyForcibly();
            assertThat(process.waitFor(15, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        }
        when(clock.instant()).thenReturn(at(420).plusSeconds(60));
        var restarted = new PlanningWorker(worker, new PlanningProvider((r, i, d) -> VALID), clock,
                List.of(strategy), new TraceRecorder(false, ".", Duration.ofDays(1)));
        try {
            restarted.expireDueRuns();
            restarted.poll();
        } finally {
            restarted.shutdown();
        }
        assertThat(read(run, "FAILED").path("errorCode").asString()).isEqualTo("DEADLINE_EXCEEDED");
        assertThat(enqueue(GENERATE, "crash", 202).path(RUN_ID).asLong()).isEqualTo(run);
        assertThat(count("planning_run")).isOne();
        assertThat(count(REVISIONS)).isZero();
    }

    @Test
    void e28() throws Exception {
        var original = initial("E28", 60);
        long other = tx.execute(status -> owner("minh-E28", 480, at(420)));
        long run = jdbc.queryForObject("select id from planning_run where owner_id=?", Long.class, user);
        advance(550);
        var before = version();
        int receipts = count("command_receipt");
        for (String uri : List.of("/api/v1/tasks/" + task, path(revision), RUNS + "/" + run,
                path(revision) + SESSIONS + original.getFirst().id() + "/explanation")) {
            var error = http(other, get(uri), 404);
            assertThat(error.toString()).doesNotContain("linh-E28", "Essay", "taskId", "ownerId", REVISION_ID);
        }
        check(other, original.getFirst(), "foreign", DONE, 404);
        assertThat(http(other, get("/api/v1/profile"), 200).path("fullName").asString()).isEqualTo("minh-E28");
        assertThatThrownBy(() -> tasks.get(other, task)).isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(org.springframework.http.HttpStatus.NOT_FOUND);
        assertThatThrownBy(() -> queries.revision(other, plan, revision)).isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(org.springframework.http.HttpStatus.NOT_FOUND);
        assertThatThrownBy(() -> runs.get(other, run)).isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(org.springframework.http.HttpStatus.NOT_FOUND);
        assertThat(version()).isEqualTo(before);
        assertThat(count("command_receipt")).isEqualTo(receipts);
        assertThat(count(LEDGER)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from session_check_in where owner_id=?",
                Integer.class, other)).isZero();
        assertThat(rows(active())).isEqualTo(original);
        remaining(60);
        verifyRejectedCommands(path(revision), user, revision);
    }

    private void verifyRejectedCommands(String foreignPath, long foreignOwner, long foreignRevision) throws Exception {
        setup("E28-caller", 60);
        var draftRows = draft("E28-caller", generate(GENERATE, "caller"), input, 60);
        String stale = version();
        tasks.patch(user, task, stale, "effort", Map.of(ESTIMATED_MINUTES, 90));
        String current = version();
        assertThat(current).isNotEqualTo(stale);
        var foreignVersion = profiles.get(foreignOwner).inputVersion();
        var before = commandState(foreignOwner);
        for (String action : List.of(APPLY, "/discard")) {
            for (String match : List.of(current, stale)) {
                for (String uri : List.of(foreignPath, path(foreignRevision), path(Long.MAX_VALUE),
                        "/api/v1/plans/" + Long.MAX_VALUE + "/revisions/" + revision)) {
                    var body = http(user, command(uri + action, "foreign", match, ""), 404);
                    var error = body.path("error");
                    assertThat(error.path("code").asString()).isEqualTo("RESOURCE_NOT_FOUND");
                    assertThat(body.path("message").asString()).isEqualTo("Resource not found");
                    assertThat(body.path("data").isNull()).isTrue();
                    assertThat(error.path("details").isNull()).isTrue();
                    assertThat(error.path("fieldErrors").size()).isZero();
                    assertThat(body.toString()).doesNotContain("linh-E28", "Essay", "taskId", "ownerId",
                            "planId", REVISION_ID, "inputVersion");
                }
            }
            var body = http(user, command(path(revision) + action, "stale", stale, ""), 409);
            assertThat(body.path("error").path("code").asString()).isEqualTo("STALE_PLAN");
        }
        assertThat(version()).isEqualTo(current);
        assertThat(profiles.get(foreignOwner).inputVersion()).isEqualTo(foreignVersion);
        assertThat(commandState(foreignOwner)).isEqualTo(before);
        assertThat(rows(revision)).isEqualTo(draftRows);
    }

    private List<?> commandState(long foreignOwner) {
        return List.of("weekly_study_plan", REVISIONS, "plan_session", "command_receipt").stream()
                .map(table -> jdbc.queryForList("select * from " + table + " where owner_id in (?,?) order by id",
                        user, foreignOwner)).toList();
    }
}
