package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.uit.se.doan2.edumate.availability.service.AvailabilityService;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.progress.domain.SessionOutcome;
import com.uit.se.doan2.edumate.progress.repository.WeeklyProgressSnapshotRepository;
import com.uit.se.doan2.edumate.progress.service.CheckInInput;
import com.uit.se.doan2.edumate.progress.service.CheckInService;
import com.uit.se.doan2.edumate.progress.service.WeeklyProgressFinalizer;
import com.uit.se.doan2.edumate.progress.service.WeeklyProgressService;

class ReplanApplyIntegrationTest extends PlanningWorkerRaceIntegrationTest {
  private static final String ACTIVE_POINTER =
      "select active_revision_id from weekly_study_plan where id=?";
  private static final String ACK_COUNT =
      "select count(*) from weekly_replan_signal_ack where owner_id=?";
    private static final String INPUT_PREFIX = "\"input-";
    @Autowired AvailabilityService availability;
    @Autowired com.uit.se.doan2.edumate.planning.service.ManualSessionService manual;
    @Autowired CheckInService checkIns;
    @Autowired WeeklyProgressSnapshotRepository progressSnapshots;
    @Autowired WeeklyProgressService progress;

    @org.junit.jupiter.params.ParameterizedTest(name = "R03 live BUSY={0}")
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    void f07RejectsReplacedExactIdentityWithClearedOrigin(boolean liveBusy) throws Exception {
        new W10OverrideRejection(this, liveBusy).replaceExactIdentity();
    }

    @Test
    void f07AppliesExactBusyIdentityAfterTemporaryProviderIds() throws Exception {
        new W10OverrideRejection(this, true).applyExactIdentity();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(W10OverrideRejection.Fault.class)
    void f07NegativeApply(W10OverrideRejection.Fault fault) {
        new W10OverrideRejection(this).apply(fault);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(W10OverrideRejection.CopyFault.class)
    void f07NegativeApplyCopy(W10OverrideRejection.CopyFault fault) {
        new W10OverrideRejection(this).applyCopy(fault);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(W10OverrideRejection.CopyFault.class)
    void f07NegativePublish(W10OverrideRejection.CopyFault fault) {
        new W10OverrideRejection(this).publish(fault);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(W10OverrideRejection.CopyFault.class)
    void f07NegativeArchive(W10OverrideRejection.CopyFault fault) {
        new W10OverrideRejection(this).archive(fault);
    }

    @Test
    void f07NegativeNoChange() {
        new W10OverrideRejection(this).noChange();
    }

    // The two direct RULE_BASED paths already run in F07NormalConfirmation.
    @org.junit.jupiter.params.ParameterizedTest(name = "{0}, first copy {1}, protected={2}")
    @org.junit.jupiter.params.provider.MethodSource("overrideCases")
    void f07OverrideHistory(String source, W10OverrideHistory.FirstCopy first, boolean pinned) throws Exception {
        new W10OverrideHistory(this, source).verify(pinned, first);
    }

    static java.util.stream.Stream<org.junit.jupiter.params.provider.Arguments> overrideCases() {
        var cases = new java.util.ArrayList<org.junit.jupiter.params.provider.Arguments>();
        for (String source : java.util.List.of("AI", RULE_BASED, "MANUAL")) {
            for (var first : W10OverrideHistory.FirstCopy.values()) {
                if (first != W10OverrideHistory.FirstCopy.REPLAN || !RULE_BASED.equals(source)) {
                    cases.add(org.junit.jupiter.params.provider.Arguments.of(source, first, true));
                    cases.add(org.junit.jupiter.params.provider.Arguments.of(source, first, false));
                }
            }
        }
        return cases.stream();
    }

    private AvailabilityService.Result oneOff(long owner, String key, int start) {
        return availability.mutate(owner, "POST", null, null, key,
                Map.of("title", "Simulated event", "kind", "ONE_OFF", "localDate", "2026-12-20",
                        "startMinute", start, "endMinute", start + 30));
    }

    private record Draft(long owner, long plan, long revision, long version) {}

    private Draft changedDraft() {
        return changedDraft(false);
    }

    private Draft changedDraft(boolean atSessionStart) {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        if (atSessionStart) {
      var start =
          jdbc.queryForObject(
              "select min(start_at) from plan_session where revision_id="
                  + "(select active_revision_id from weekly_study_plan where id=?)",
              java.time.LocalDateTime.class,
              plan);
            when(clock.instant()).thenReturn(start.toInstant(java.time.ZoneOffset.UTC));
        }
    jdbc.update(
        "update academic_task set estimated_minutes=5000,remaining_minutes=5000 where owner_id=?",
        owner);
    jdbc.update("update student_profile set input_version=input_version+1 where user_id=?", owner);
        var created = oneOff(owner, "first-event", 1320);
        long run = service.create(owner, WEEK, "changed-replan", "REPLAN").runId();
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var candidate = PlanningEngine.generate(captured.inputs().snapshot());
    worker.publish(
        claim, captured, new PlanningProvider.Result(candidate.allocations(), "RULE_BASED"));
        var view = service.get(owner, run);
        assertThat(view.replanOutcome()).isEqualTo("PARTIAL_CAPACITY");
        return new Draft(owner, plan, view.revisionId(), created.version());
    }

    @Test
    void applyAcknowledgesOnlyCapturedSignalsAndReplayAfterRolloverDoesNotAcknowledgeNewOnes() {
        var draft = changedDraft();
        long owner = draft.owner();
        var receipt = commands.apply(owner, draft.plan(), draft.revision(),
                INPUT_PREFIX + draft.version() + "\"", "replan-apply");
    assertThat(
            jdbc.queryForObject(
                "select remaining_minutes from academic_task where owner_id=?",
                Integer.class,
                owner))
        .isEqualTo(5000);
        assertThat(jdbc.queryForObject("select count(*) from session_check_in where owner_id=?",
                Integer.class, owner)).isZero();
        assertThat(jdbc.queryForObject(ACK_COUNT,
                Integer.class, owner)).isEqualTo(1);
        oneOff(owner, "second-event", 1350);
        verifyFreshContext(owner, draft.plan());
        when(clock.instant()).thenReturn(NOW.plusSeconds(6 * 86400));
        var replay = commands.apply(owner, draft.plan(), draft.revision(),
                INPUT_PREFIX + draft.version() + "\"", "replan-apply");
        assertThat(replay).isEqualTo(receipt);
        assertThat(jdbc.queryForObject(ACK_COUNT,
                Integer.class, owner)).isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from busy_block where owner_id=?", Integer.class, owner))
        .isEqualTo(2);
    }

    private void verifyFreshContext(long owner, long plan) {
        try (var fresh = new org.springframework.boot.builder.SpringApplicationBuilder(EduMateApplication.class)
                .profiles("test").initializers(new CourseTestDatasourceInitializer())
                .run("--server.port=0", "--edumate.planning.worker-enabled=false",
                        "--app.jwt.secret-base64=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")) {
            var signals = fresh.getBean(com.uit.se.doan2.edumate.planning.service.ReplanSignals.class)
                    .capture(owner, WEEK, plan, java.time.ZoneOffset.UTC, NOW);
            assertThat(signals).hasSize(1);
            assertThat(signals.getFirst().kind()).isEqualTo("ONE_OFF");
      long later =
          jdbc.queryForObject(
              "select id from busy_block where owner_id=? order by id desc limit 1",
              Long.class,
              owner);
            assertThat(signals.getFirst().sourceId()).isEqualTo(later);
      long run =
          jdbc.queryForObject(
              "select id from planning_run where owner_id=? and idempotency_key=?",
              Long.class,
              owner,
              "changed-replan");
            var view = fresh.getBean(com.uit.se.doan2.edumate.planning.service.PlanningRunService.class)
                    .get(owner, run);
            assertThat(view.status()).isEqualTo("SUCCEEDED");
            assertThat(view.replanOutcome()).isEqualTo("PARTIAL_CAPACITY");
        }
    }

    @Test
    void replanDraftRejectsEveryManualEditWithoutChangingPointersOrReceipt() {
        var draft = changedDraft();
        long active = jdbc.queryForObject(ACTIVE_POINTER,
                Long.class, draft.plan());
        for (var action : com.uit.se.doan2.edumate.planning.service.ManualSessionService.Action.values()) {
      assertThatThrownBy(
              () ->
                  manual.edit(
                      draft.owner(),
                      draft.plan(),
                      draft.revision(),
                      1L,
                      "\"" + draft.revision() + "\"",
                      "manual-" + action,
                      action,
                      null))
          .isInstanceOfSatisfying(
              com.uit.se.doan2.edumate.common.error.AppException.class,
              failure -> assertThat(failure.getCode()).isEqualTo("REPLAN_DRAFT_READ_ONLY"));
        }
        assertThat(jdbc.queryForObject(ACTIVE_POINTER,
                Long.class, draft.plan())).isEqualTo(active);
        assertThat(jdbc.queryForObject("select draft_revision_id from weekly_study_plan where id=?",
                Long.class, draft.plan())).isEqualTo(draft.revision());
        assertThat(jdbc.queryForObject("select source from plan_revision where id=?", String.class,
                draft.revision())).isEqualTo("REPLAN");
        assertThat(jdbc.queryForObject("select count(*) from command_receipt where owner_id=? "
                + "and idempotency_key like 'manual-%'", Integer.class, draft.owner())).isZero();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    void oneOffAndApplySerializeInBothLockOrders(boolean applyFirst) throws Exception {
        var draft = changedDraft();
        var firstLocked = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> tx.execute(status -> {
                Object result = applyFirst ? commands.apply(draft.owner(), draft.plan(), draft.revision(),
                        INPUT_PREFIX + draft.version() + "\"", "lock-apply")
                        : oneOff(draft.owner(), "lock-event", 1350);
                firstLocked.countDown();
                try {
                    if (!release.await(15, java.util.concurrent.TimeUnit.SECONDS)) {
                        throw new IllegalStateException("release timeout");
                    }
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(failure);
                }
                return result;
            }));
            assertThat(firstLocked.await(15, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            var started = new java.util.concurrent.CountDownLatch(1);
            var second = executor.submit(() -> {
                started.countDown();
                return applyFirst ? oneOff(draft.owner(), "lock-event", 1350)
                        : commands.apply(draft.owner(), draft.plan(), draft.revision(),
                                INPUT_PREFIX + draft.version() + "\"", "lock-apply");
            });
            assertThat(started.await(15, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(() -> second.get(300, java.util.concurrent.TimeUnit.MILLISECONDS))
                    .isInstanceOf(java.util.concurrent.TimeoutException.class);
            release.countDown();
            var firstResult = first.get(15, java.util.concurrent.TimeUnit.SECONDS);
            if (applyFirst) {
                second.get(15, java.util.concurrent.TimeUnit.SECONDS);
        assertThat(
                commands.apply(
                    draft.owner(),
                    draft.plan(),
                    draft.revision(),
                    INPUT_PREFIX + draft.version() + "\"",
                    "lock-apply"))
            .isEqualTo(firstResult);
                assertThat(jdbc.queryForObject(ACK_COUNT,
                        Integer.class, draft.owner())).isEqualTo(1);
        assertThat(
                jdbc.queryForObject(
                    "select count(*) from busy_block b where b.owner_id=? and b.start_minute=1350"
                        + " and not exists (select 1 from weekly_replan_signal_ack a where"
                        + " a.owner_id=b.owner_id and a.signal_kind='ONE_OFF' and"
                        + " a.source_id=b.id)",
                    Integer.class,
                    draft.owner()))
            .isEqualTo(1);
            } else {
                assertThatThrownBy(() -> second.get(15, java.util.concurrent.TimeUnit.SECONDS))
                        .satisfies(failure -> assertThat(((com.uit.se.doan2.edumate.common.error.AppException)
                                failure.getCause()).getCode()).isEqualTo("STALE_PLAN"));
                assertThat(jdbc.queryForObject(ACK_COUNT,
                        Integer.class, draft.owner())).isZero();
        assertThat(
                jdbc.queryForObject(
                    "select count(*) from command_receipt where owner_id=? "
                        + "and idempotency_key='lock-apply'",
                    Integer.class,
                    draft.owner()))
            .isZero();
            }
        } finally {
            release.countDown();
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    void checkInAndApplySerializeInBothLockOrders(boolean applyFirst) throws Exception {
        var draft = changedDraft(true);
        long base = jdbc.queryForObject(ACTIVE_POINTER, Long.class, draft.plan());
    var original =
        jdbc.queryForMap(
            "select id,logical_session_id from plan_session where revision_id=? "
                + "order by start_at limit 1",
            base);
        long allocation = ((Number) original.get("id")).longValue();
        long logical = ((Number) original.get("logical_session_id")).longValue();
        var held = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> tx.execute(status -> {
                Object result = applyFirst ? applyRace(draft) : checkInRace(draft, base, logical);
                held.countDown();
                try {
                    if (!release.await(15, java.util.concurrent.TimeUnit.SECONDS)) {
                        throw new IllegalStateException("release timeout");
                    }
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(failure);
                }
                return result;
            }));
            assertThat(held.await(15, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            var started = new java.util.concurrent.CountDownLatch(1);
            var second = executor.submit(() -> {
                started.countDown();
                return applyFirst ? checkInRace(draft, draft.revision(), logical) : applyRace(draft);
            });
            assertThat(started.await(15, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(() -> second.get(300, java.util.concurrent.TimeUnit.MILLISECONDS))
                    .isInstanceOf(java.util.concurrent.TimeoutException.class);
            release.countDown();
            var firstResult = first.get(15, java.util.concurrent.TimeUnit.SECONDS);
            if (applyFirst) {
                second.get(15, java.util.concurrent.TimeUnit.SECONDS);
                assertThat(applyRace(draft)).isEqualTo(firstResult);
                assertThat(jdbc.queryForObject(ACK_COUNT, Integer.class, draft.owner())).isEqualTo(1);
            } else {
                assertThatThrownBy(() -> second.get(15, java.util.concurrent.TimeUnit.SECONDS))
                        .satisfies(failure -> assertThat(((com.uit.se.doan2.edumate.common.error.AppException)
                                failure.getCause()).getCode()).isEqualTo("STALE_PLAN"));
                assertThat(jdbc.queryForObject(ACK_COUNT, Integer.class, draft.owner())).isZero();
            }
      long expectedAllocation =
          applyFirst
              ? jdbc.queryForObject(
                  "select id from plan_session where revision_id=? and logical_session_id=?",
                  Long.class,
                  draft.revision(),
                  logical)
              : allocation;
      assertThat(
              jdbc.queryForObject(
                  "select executed_allocation_id from session_check_in where owner_id=?",
                  Long.class,
                  draft.owner()))
          .isEqualTo(expectedAllocation);
      assertThat(
              jdbc.queryForObject(
                  "select count(*) from session_check_in c where c.owner_id=? and not exists"
                      + " (select 1 from weekly_replan_signal_ack a where a.owner_id=c.owner_id and"
                      + " a.signal_kind='MISSED' and a.source_id=c.id)",
                  Integer.class,
                  draft.owner()))
          .isEqualTo(1);
            assertThat(jdbc.queryForObject("select count(*) from command_receipt where owner_id=? "
                    + "and idempotency_key='checkin-race-apply'", Integer.class, draft.owner()))
                    .isEqualTo(applyFirst ? 1 : 0);
        } finally {
            release.countDown();
        }
    }

    private Object applyRace(Draft draft) {
        return commands.apply(draft.owner(), draft.plan(), draft.revision(),
                INPUT_PREFIX + draft.version() + "\"", "checkin-race-apply");
    }

    private Object checkInRace(Draft draft, long revision, long logical) {
    return checkIns.record(
        new CheckInService.Target(draft.owner(), draft.plan(), revision, logical),
        "\"" + revision + "\"",
        "checkin-race",
        new CheckInInput(SessionOutcome.MISSED, null, null, null));
    }

    @Test
    void changedProtectedMetadataRejectsApplyWithoutSideEffects() {
        var draft = changedDraft(true);
        long active = jdbc.queryForObject(ACTIVE_POINTER, Long.class, draft.plan());
    long protectedId =
        jdbc.queryForObject(
            "select logical_session_id from plan_session where revision_id=? "
                + "order by start_at limit 1",
            Long.class,
            active);
        jdbc.update("update plan_session set reason_facts=JSON_OBJECT('changed',true) "
                + "where revision_id=? and logical_session_id=?", draft.revision(), protectedId);
        assertThatThrownBy(() -> commands.apply(draft.owner(), draft.plan(), draft.revision(),
                INPUT_PREFIX + draft.version() + "\"", "metadata-apply"))
                .isInstanceOfSatisfying(com.uit.se.doan2.edumate.common.error.AppException.class,
                        failure -> assertThat(failure.getCode()).isEqualTo("STALE_PLAN"));
        assertThat(jdbc.queryForObject(ACTIVE_POINTER, Long.class, draft.plan())).isEqualTo(active);
        assertThat(jdbc.queryForObject(ACK_COUNT, Integer.class, draft.owner())).isZero();
        assertThat(jdbc.queryForObject("select count(*) from command_receipt where owner_id=? "
                + "and idempotency_key='metadata-apply'", Integer.class, draft.owner())).isZero();
    }

    @Test
    void signalCreatedAfterPublishMakesDraftStaleWithoutAcknowledgement() {
        var draft = changedDraft();
        oneOff(draft.owner(), "later-event", 1350);
        assertThatThrownBy(() -> commands.apply(draft.owner(), draft.plan(), draft.revision(),
                INPUT_PREFIX + draft.version() + "\"", "stale-apply"))
                .hasMessageContaining("STALE_PLAN");
        assertThat(jdbc.queryForObject(ACK_COUNT,
                Integer.class, draft.owner())).isZero();
    }

    @Test
    void commitAfterWeekEndRollsBackPointerReceiptAndWatermark() {
        var draft = changedDraft();
        long previous = jdbc.queryForObject(ACTIVE_POINTER,
                Long.class, draft.plan());
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            commands.apply(draft.owner(), draft.plan(), draft.revision(),
                    INPUT_PREFIX + draft.version() + "\"", "rollover-apply");
            when(clock.instant()).thenReturn(WEEK.plusWeeks(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant());
        })).hasMessageContaining("REPLAN_WINDOW_CLOSED");
        assertThat(jdbc.queryForObject(ACTIVE_POINTER,
                Long.class, draft.plan())).isEqualTo(previous);
        assertThat(jdbc.queryForObject(ACK_COUNT,
                Integer.class, draft.owner())).isZero();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from command_receipt where owner_id=? and idempotency_key=?",
                Integer.class,
                draft.owner(),
                "rollover-apply"))
        .isZero();
    }

    @Test
    void missedLedgerSurvivesReplanAndReplacementCanBeCheckedInBeforeClose() {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long active = jdbc.queryForObject(ACTIVE_POINTER,
                Long.class, plan);
    var first =
        jdbc.queryForMap(
            "select id,logical_session_id,start_at,end_at from plan_session "
                + "where revision_id=? order by start_at limit 1",
            active);
        long originalId = ((Number) first.get("id")).longValue();
        long logicalId = ((Number) first.get("logical_session_id")).longValue();
    jdbc.update(
        "update plan_session set source='MANUAL',reason_facts=JSON_OBJECT('fixture','historical'), "
            + "override_origin_allocation_id=null where id=?",
        originalId);
    var start =
        ((java.time.LocalDateTime) first.get("start_at")).toInstant(java.time.ZoneOffset.UTC);
    var end = ((java.time.LocalDateTime) first.get("end_at")).toInstant(java.time.ZoneOffset.UTC);
    String details =
        new tools.jackson.databind.ObjectMapper()
            .writeValueAsString(
                Map.of(
                    "operation",
                    "EDIT",
                    "revisionId",
                    active,
                    "confirmationFingerprint",
                    "a".repeat(64),
                    "conflicts",
                    java.util.List.of(
                        Map.of(
                            "blockId", 42, "startAt", start.toString(), "endAt", end.toString()))));
    jdbc.update(
        "insert into manual_override_audit(owner_id,actor_id,allocation_id,action,details_json,"
            + "created_at) values(?,?,?,'SESSION_BUSY_OVERRIDE',?,?)",
        owner,
        owner,
        originalId,
        details,
        java.sql.Timestamp.from(NOW));
        when(clock.instant()).thenReturn(((java.time.LocalDateTime) first.get("start_at"))
                .toInstant(java.time.ZoneOffset.UTC));
    checkIns.record(
        new CheckInService.Target(owner, plan, active, logicalId),
        "\"" + active + "\"",
        "missed",
        new CheckInInput(SessionOutcome.MISSED, null, null, null));
    int remaining =
        jdbc.queryForObject(
            "select remaining_minutes from academic_task where owner_id=?", Integer.class, owner);
    long version =
        jdbc.queryForObject(
            "select input_version from student_profile where user_id=?", Long.class, owner);
        long run = service.create(owner, WEEK, "missed-replan", "REPLAN").runId();
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var candidate = PlanningEngine.generate(captured.inputs().snapshot());
    worker.publish(
        claim, captured, new PlanningProvider.Result(candidate.allocations(), "RULE_BASED"));
        var view = service.get(owner, run);
        assertThat(view.revisionId()).isNotNull();
        long replacement = view.revisionId();
        commands.apply(owner, plan, replacement, INPUT_PREFIX + version + "\"", "missed-apply");
    var copied =
        jdbc.queryForMap(
            "select"
                + " task_id,start_at,end_at,pinned,source,reason_facts,override_origin_allocation_id"
                + " from plan_session where revision_id=? and logical_session_id=?",
            replacement,
            logicalId);
        var original = jdbc.queryForMap("select task_id,start_at,end_at,pinned,source,reason_facts,"
                + "override_origin_allocation_id from plan_session where id=?", originalId);
        assertThat(original.get("override_origin_allocation_id")).isNull();
    assertThat(((Number) copied.get("override_origin_allocation_id")).longValue())
        .isEqualTo(originalId);
        copied.put("override_origin_allocation_id", null);
        assertThat(copied).isEqualTo(original);
        assertThat(copied.get("source")).isEqualTo("MANUAL");
    assertThat(
            jdbc.queryForObject(
                "select executed_allocation_id from session_check_in where owner_id=?",
                Long.class,
                owner))
        .isEqualTo(originalId);
    assertThat(
            jdbc.queryForObject(
                "select remaining_minutes from academic_task where owner_id=?",
                Integer.class,
                owner))
        .isEqualTo(remaining);
    // A second real REPLAN must keep the same direct audit origin, not point at its parent copy.
    jdbc.update(
        "update academic_task set estimated_minutes=5000, remaining_minutes=5000 where owner_id=?",
        owner);
    jdbc.update("update student_profile set input_version=input_version+1 where user_id=?", owner);
    long secondVersion =
        jdbc.queryForObject(
            "select input_version from student_profile where user_id=?", Long.class, owner);
        long secondRun = service.create(owner, WEEK, "missed-replan-second", "REPLAN").runId();
        var secondClaim = worker.claim();
        var secondCapture = worker.capture(secondClaim);
        var secondCandidate = PlanningEngine.generate(secondCapture.inputs().snapshot());
    worker.publish(
        secondClaim,
        secondCapture,
        new PlanningProvider.Result(secondCandidate.allocations(), "RULE_BASED"));
        long secondRevision = service.get(owner, secondRun).revisionId();
    commands.apply(
        owner, plan, secondRevision, INPUT_PREFIX + secondVersion + "\"", "missed-apply-second");
    assertThat(
            jdbc.queryForObject(
                "select override_origin_allocation_id from plan_session "
                    + "where revision_id=? and logical_session_id=?",
                Long.class,
                secondRevision,
                logicalId))
        .isEqualTo(originalId);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from manual_override_audit where owner_id=?",
                Integer.class,
                owner))
        .isEqualTo(1);
        replacement = secondRevision;
    var next =
        jdbc.queryForMap(
            "select logical_session_id,start_at from plan_session "
                + "where revision_id=? and logical_session_id<>? order by start_at limit 1",
            replacement,
            logicalId);
        when(clock.instant()).thenReturn(((java.time.LocalDateTime) next.get("start_at"))
                .toInstant(java.time.ZoneOffset.UTC));
    checkIns.record(
        new CheckInService.Target(
            owner, plan, replacement, ((Number) next.get("logical_session_id")).longValue()),
        "\"" + replacement + "\"",
        "replacement-checkin",
        new CheckInInput(SessionOutcome.COMPLETED, null, null, null));
    assertThat(
            jdbc.queryForObject(
                "select remaining_minutes from academic_task where owner_id=?",
                Integer.class,
                owner))
        .isLessThan(5000);
        when(clock.instant()).thenReturn(WEEK.plusWeeks(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant());
        new WeeklyProgressFinalizer(progressSnapshots, progress, clock).finalizeWeeks();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from weekly_progress_snapshot where plan_id=?",
                Integer.class,
                plan))
        .isEqualTo(1);
    }
}
