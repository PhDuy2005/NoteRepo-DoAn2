package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import com.uit.se.doan2.edumate.planning.domain.PlanRevision;
import com.uit.se.doan2.edumate.planning.domain.PlanningRun;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress.Activity;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress.Phase;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress.Role;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunTerminal;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.domain.WeeklyStudyPlan;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.TaskDemand;
import com.uit.se.doan2.edumate.planning.provider.DeterministicPlanningStrategy;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.provider.PlanningStrategy;
import com.uit.se.doan2.edumate.planning.repository.PlanRevisionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanningRunRepository;
import com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository;
import com.uit.se.doan2.edumate.planning.service.PlanningQueryService;
import com.uit.se.doan2.edumate.planning.service.PlanningRunService;
import com.uit.se.doan2.edumate.planning.service.PlanningWorker;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

@SpringBootTest(properties = "edumate.planning.worker-enabled=false")
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
@Transactional
class PlanningWorkerIntegrationTest {
    private static final String INSERT_INTO = "insert into";
    private static final String RUN_TERMINAL = "select terminal_json from planning_run where id=?";
    private static final String FALLBACK = "FALLBACK";
    private static final String RULE_BASED = "RULE_BASED";
    private static final String SUCCESS = "SUCCESS";
    private static final String COMPLETED = "COMPLETED";
    private static final String STALE = "STALE";
    private static final String PROVIDER = "openai";
    private static final String PROVIDER_URL = "https://example.invalid/v1";
    private static final String PROVIDER_MODEL = "fixture-model";
  private static final String COUNT_REVISIONS =
      "select count(*) from plan_revision where owner_id=?";
    private static final Instant FIXED_NOW = Instant.parse("2026-12-16T10:00:00Z");

    @Autowired JdbcTemplate jdbc;
    @Autowired jakarta.persistence.EntityManager entityManager;
    @Autowired PlanningRunService runs;
    @Autowired PlanningRunRepository runRows;
    @Autowired WeeklyStudyPlanRepository planRows;
    @Autowired PlanRevisionRepository revisionRows;
    @Autowired PlanningQueryService queries;
    @Autowired PlanningWorkerTransactions worker;
    @Autowired com.uit.se.doan2.edumate.planning.service.ManualSessionService manual;
    @Autowired org.springframework.test.web.servlet.MockMvc mvc;
    @Autowired tools.jackson.databind.ObjectMapper mapper;
    @MockitoBean Clock clock;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        if (!IsolatedTestDatasource.isAllowed(System.getenv("DB_URL"))) {
            throw new IllegalStateException("Unsafe database");
        }
        r.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(new byte[32]));
        r.add("BOOTSTRAP_ADMIN_USERNAME", () -> "planning_test_admin_disabled");
        r.add("BOOTSTRAP_ADMIN_PASSWORD", () -> "planning-test-password-123");
    }

    @org.junit.jupiter.api.BeforeEach
    void isolateQueueWithinRolledBackTestTransaction() {
        jdbc.update("update planning_run set status='FAILED' where status in ('QUEUED','RUNNING')");
        entityManager.clear();
    }

    @Test
    void multiAgentFrozenPolicyAndReceiptRoundTripWithOneDraft() {
        Instant now = FIXED_NOW;
        when(clock.instant()).thenReturn(now);
        long owner = createProfile(now);
        createTask(owner, now.plusSeconds(86400 * 10));
    var provider = new PlanningProvider(PROVIDER, PROVIDER_URL, PROVIDER_MODEL, "fixture-secret");
        var policy = provider.currentPolicy(
                PlanningStrategyType.MULTI_AGENT, now, now.plusSeconds(55), now.plusSeconds(60));
    var row =
        runRows.saveAndFlush(
            PlanningRun.queued(owner, LocalDate.of(2026, 12, 14), "multi-policy", policy));
        long runId = row.getId();
        entityManager.flush();
        entityManager.clear();
        assertThat(runRows.findById(runId).orElseThrow().getPolicy()).isEqualTo(policy);
        var claim = worker.claim();
        assertThat(claim.policy()).isEqualTo(policy);
        var building = new PlanningRunProgress(4, Phase.BUILD, List.of(Phase.PREPARE),
                List.of(Role.PLANNER, Role.CRITIC), Activity.REFINE, false);
        worker.recordProgress(claim, building);
        worker.recordProgress(claim, new PlanningRunProgress(
                3, Phase.PREPARE, List.of(), List.of(), null, false));
        entityManager.clear();
        assertThat(runs.get(owner, runId).progress()).isEqualTo(building);
        var captured = worker.capture(claim);
        var candidate = PlanningEngine.generate(captured.inputs().snapshot());
        assertThat(candidate.valid()).isTrue();
        var receipt = new PlanningRunTerminal(SUCCESS, COMPLETED, PlanningStrategyType.MULTI_AGENT,
                "AI", 1L, 2L, 3L, 3, 1, 2, 10L, 4L, 3, 2, false, 2)
                .withProgress(new PlanningRunProgress(5, Phase.SAVE,
                        List.of(Phase.PREPARE, Phase.BUILD, Phase.CHECK), List.of(), null, false));
        var proposal = new PlanningProvider.Result(candidate.allocations(), "AI");
        worker.publish(claim, captured, proposal, null, receipt);
        worker.recordProgress(claim, new PlanningRunProgress(
                7, Phase.BUILD, List.of(Phase.PREPARE), List.of(Role.PLANNER), null, false));
        worker.publish(claim, captured, proposal, null, receipt);
        entityManager.flush();
        entityManager.clear();
        var persisted = runRows.findById(runId).orElseThrow();
        assertThat(persisted.getProgress()).isEqualTo(building);
        assertThat(runs.get(owner, runId).progress()).satisfies(snapshot -> {
            assertThat(snapshot.seq()).isEqualTo(6);
            assertThat(snapshot.completed()).containsExactly(Phase.values());
            assertThat(snapshot.activeRoles()).isEmpty();
        });
        assertThat(persisted.getPolicy().strategy()).isEqualTo(PlanningStrategyType.MULTI_AGENT);
        assertThat(persisted.getTerminal()).isNotNull().satisfies(saved -> {
            assertThat(saved.actualStrategy()).isEqualTo(PlanningStrategyType.MULTI_AGENT);
            assertThat(saved.provenance()).isEqualTo("AI");
            assertThat(saved.modelCalls()).isEqualTo(3);
            assertThat(saved.toolCalls()).isEqualTo(3);
            assertThat(saved.delegations()).isEqualTo(2);
            assertThat(saved.generationAttempts()).isEqualTo(2);
            assertThat(saved.usageAvailable()).isFalse();
        });
        assertThat(jdbc.queryForObject(
                COUNT_REVISIONS, Long.class, owner)).isEqualTo(1);
    }

    @Test
    void multiAgentLatePublishAfterLeaseExpiryCannotCreateDraft() {
        Instant now = FIXED_NOW;
        when(clock.instant()).thenReturn(now);
        long owner = createProfile(now);
    var provider = new PlanningProvider(PROVIDER, PROVIDER_URL, PROVIDER_MODEL, "fixture-secret");
        var policy = provider.currentPolicy(
                PlanningStrategyType.MULTI_AGENT, now, now.plusSeconds(55), now.plusSeconds(60));
    var row =
        runRows.saveAndFlush(
            PlanningRun.queued(owner, LocalDate.of(2026, 12, 14), "multi-expiry", policy));
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var late = PlanningEngine.generate(captured.inputs().snapshot());
        when(clock.instant()).thenReturn(now.plusSeconds(61));
        entityManager.flush();
        entityManager.clear();
        worker.publish(claim, captured, new PlanningProvider.Result(late.allocations(), "AI"));
        entityManager.flush();
        entityManager.clear();
        assertThat(jdbc.queryForObject(
                COUNT_REVISIONS, Long.class, owner)).isZero();
        assertThat(runRows.findById(row.getId()).orElseThrow().getRevisionId()).isNull();
    }

    @Test
    void multiAgentConcurrentInputEditDiscardsPublication() {
        Instant now = FIXED_NOW;
        when(clock.instant()).thenReturn(now);
        long owner = createProfile(now);
        createTask(owner, now.plusSeconds(86400 * 10));
    var provider = new PlanningProvider(PROVIDER, PROVIDER_URL, PROVIDER_MODEL, "fixture-secret");
        var policy = provider.currentPolicy(
                PlanningStrategyType.MULTI_AGENT, now, now.plusSeconds(55), now.plusSeconds(60));
        var row = runRows.saveAndFlush(
                PlanningRun.queued(owner, LocalDate.of(2026, 12, 14), "multi-stale-input", policy));
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var candidate = PlanningEngine.generate(captured.inputs().snapshot());
        assertThat(candidate.valid()).isTrue();
    jdbc.update("update student_profile set input_version=input_version+1 where user_id=?", owner);
        entityManager.clear();

    var receipt =
        new PlanningRunTerminal(
            "SUCCESS",
            "COMPLETED",
            PlanningStrategyType.MULTI_AGENT,
            "AI",
            0L,
            0L,
            0L,
            3,
            1,
            2,
            10L,
            4L,
            1,
            0,
            false,
            2);
        worker.publish(claim, captured,
                new PlanningProvider.Result(candidate.allocations(), "AI"), null, receipt);
        entityManager.flush();
        entityManager.clear();

        var result = runs.get(owner, row.getId());
        assertThat(result.status()).isEqualTo(STALE);
        assertThat(result.revisionId()).isNull();
    assertThat(jdbc.queryForObject(RUN_TERMINAL, String.class, row.getId())).contains("STALE_PLAN");
    }

    @ParameterizedTest
    @ValueSource(strings = {"TASK_ARCHIVE", "AVAILABILITY_CREATE"})
    void multiAgentTaskArchiveOrAvailabilityEditDiscardsPublication(String edit) {
        Instant now = FIXED_NOW;
        when(clock.instant()).thenReturn(now);
        long owner = createProfile(now);
        long task = createTask(owner, now.plusSeconds(86400 * 10));
        LocalDate week = LocalDate.of(2026, 12, 14);
    var provider = new PlanningProvider(PROVIDER, PROVIDER_URL, PROVIDER_MODEL, "fixture-secret");
        var policy = provider.currentPolicy(
                PlanningStrategyType.MULTI_AGENT, now, now.plusSeconds(55), now.plusSeconds(60));
    var row = runRows.saveAndFlush(PlanningRun.queued(owner, week, "multi-stale-" + edit, policy));
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var candidate = PlanningEngine.generate(captured.inputs().snapshot());
        assertThat(candidate.valid()).isTrue();

        var changedAt = java.sql.Timestamp.from(now.plusSeconds(1));
        if ("TASK_ARCHIVE".equals(edit)) {
            jdbc.update("update academic_task set archived_at=? where id=?", changedAt, task);
        } else {
      jdbc.update(
          "insert into busy_block(owner_id,title,kind,weekday,local_date,start_minute,end_minute,"
              + "created_at,updated_at) values(?,?,'ONE_OFF',null,?,480,540,?,?)",
          owner,
          "Changed availability",
          java.sql.Date.valueOf(week),
          changedAt,
          changedAt);
        }
    jdbc.update("update student_profile set input_version=input_version+1 where user_id=?", owner);
        entityManager.clear();

        var receipt = new PlanningRunTerminal(SUCCESS, COMPLETED, PlanningStrategyType.MULTI_AGENT,
                "AI", 0L, 0L, 0L, 3, 1, 2, 10L, 4L, 1, 0, false, 2);
        worker.publish(claim, captured,
                new PlanningProvider.Result(candidate.allocations(), "AI"), null, receipt);
        entityManager.flush();
        entityManager.clear();

        var result = runs.get(owner, row.getId());
        assertThat(result.status()).isEqualTo(STALE);
        assertThat(result.revisionId()).isNull();
    assertThat(jdbc.queryForObject(RUN_TERMINAL, String.class, row.getId())).contains("STALE_PLAN");
    }

    @Test
    void publishesOneDraftAndRejectsLateWorker() {
        Instant now = FIXED_NOW;
        when(clock.instant()).thenReturn(now);
        when(clock.withZone(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Clock.fixed(now, ZoneOffset.UTC));
        long owner = createProfile(now);
        createTask(owner, now.plusSeconds(86400 * 10));
        LocalDate week = LocalDate.of(2026, 12, 14);
        var created = runs.create(owner, week, "test-key");
        assertThat(runs.create(owner, week, "test-key").runId()).isEqualTo(created.runId());
        var claim = worker.claim();
        assertThat(claim).isNotNull();
        var capture = worker.capture(claim);
        var fallback = PlanningEngine.generate(capture.inputs().snapshot());
        assertThat(fallback.valid()).isTrue();
        assertThat(fallback.allocations()).isNotEmpty();
        var terminal = new PlanningRunTerminal(
                FALLBACK, "PROVIDER_FAILED", PlanningStrategyType.DETERMINISTIC,
                RULE_BASED, 1L, 2L, 3L, 1, 0, 0, null, null, 0, 0, true);
        worker.publish(claim, capture, new PlanningProvider.Result(fallback.allocations(), RULE_BASED),
                null, terminal);
        entityManager.flush();
        entityManager.clear();
        var result = runs.get(owner, created.runId());
        assertThat(result.status()).isEqualTo("SUCCEEDED");
        assertThat(result.revisionId()).isNotNull();
        assertThat(jdbc.queryForObject(RUN_TERMINAL, String.class, created.runId()))
                .contains(FALLBACK, "PROVIDER_FAILED");
        var plan = (PlanningQueryService.Week) queries.week(owner, week).body();
        var revision = (PlanningQueryService.Revision)
                queries.revision(owner, plan.planId(), result.revisionId()).body();
        assertThat(revision.summary().path("executionOutcome").asString()).isEqualTo(FALLBACK);
        assertThat(revision.summary().has("promptVersion")).isFalse();
        assertThat(revision.summary().has("promptHash")).isFalse();
        assertThat(revision.summary().has("model")).isFalse();
    assertThat(revision.sessions())
        .isNotEmpty()
        .allSatisfy(
            session -> {
              var reason = session.reasonFacts();
              assertThat(reason.path("schemaVersion").asInt()).isEqualTo(1);
              assertThat(reason.path("decisionType").asString()).isEqualTo("GENERATE");
              assertThat(reason.path("source").asString()).isEqualTo(RULE_BASED);
              assertThat(reason.path("durationMinutes").asInt())
                  .isEqualTo(
                      Math.toIntExact(
                          Duration.between(session.startAt(), session.endAt()).toMinutes()));
              assertThat(reason.path("deadlineAt").asString())
                  .isEqualTo(now.plusSeconds(86400 * 10).toString());
              var explanation = (PlanningQueryService.Explanation) queries.explanation(owner, plan.planId(),
                      result.revisionId(), session.logicalSessionId()).body();
              assertThat(explanation.status()).isEqualTo("GROUNDED");
            });
        worker.publish(
                claim, capture, new PlanningProvider.Result(fallback.allocations(), RULE_BASED));
        assertThat(
                        jdbc.queryForObject(
                                COUNT_REVISIONS,
                                Long.class,
                                owner))
                .isEqualTo(1);
    }

    @Test
    void expiredLeaseCannotPublishOrReclaim() {
        Instant now = FIXED_NOW;
        when(clock.instant()).thenReturn(now);
        when(clock.withZone(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Clock.fixed(now, ZoneOffset.UTC));
        long owner = createProfile(now);
        createTask(owner, now.plusSeconds(864000));
        var created = runs.create(owner, LocalDate.of(2026, 12, 14), "stale-key");
        var oldClaim = worker.claim();
    var leaseUntil =
        jdbc.queryForObject(
            "select lease_until from planning_run where id=?",
            java.sql.Timestamp.class,
            oldClaim.id());
        assertThat(leaseUntil.toInstant()).isEqualTo(now.plusSeconds(60));
        var oldCapture = worker.capture(oldClaim);
        var fallback = PlanningEngine.generate(oldCapture.inputs().snapshot());
        when(clock.instant()).thenReturn(leaseUntil.toInstant().plusSeconds(1));
        entityManager.flush();
        entityManager.clear();
        var recovered = worker.claim();
        assertThat(recovered).isNull();
        assertThat(oldClaim.id()).isEqualTo(created.runId());
        worker.publish(
                oldClaim,
                oldCapture,
                new PlanningProvider.Result(fallback.allocations(), RULE_BASED));
        entityManager.flush();
        entityManager.clear();
        assertThat(runs.get(owner, created.runId()).status()).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject(RUN_TERMINAL, String.class, created.runId()))
                .contains("DEADLINE_EXCEEDED");
        assertThat(
                        jdbc.queryForObject(
                                COUNT_REVISIONS,
                                Long.class,
                                owner))
                .isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {SUCCESS, "PARTIAL", FALLBACK})
    void concurrentInputEditDiscardsEveryPublicationOutcome(String outcome) {
        Instant now = FIXED_NOW;
        when(clock.instant()).thenReturn(now);
        when(clock.withZone(org.mockito.ArgumentMatchers.any())).thenReturn(Clock.fixed(now, ZoneOffset.UTC));
        long owner = createProfile(now);
        createTask(owner, now.plusSeconds(864000));
        var created = runs.create(owner, LocalDate.of(2026, 12, 14), "stale-" + outcome);
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var valid = PlanningEngine.generate(captured.inputs().snapshot());
        boolean fallback = FALLBACK.equals(outcome);
        String provenance = fallback ? RULE_BASED : "AI";
        var actual = fallback ? PlanningStrategyType.DETERMINISTIC : PlanningStrategyType.WORKFLOW;
        var terminal = new PlanningRunTerminal(outcome, COMPLETED, actual, provenance,
                0L, 0L, 0L, 1, 0, 1, 2L, 3L, 0, 0, true);
    jdbc.update("update student_profile set input_version=input_version+1 where user_id=?", owner);
        entityManager.clear();
        worker.publish(claim, captured, new PlanningProvider.Result(valid.allocations(), provenance), null, terminal);
        entityManager.clear();
        var result = runs.get(owner, created.runId());
        assertThat(result.status()).isEqualTo(STALE);
        assertThat(result.revisionId()).isNull();
        assertThat(jdbc.queryForObject(RUN_TERMINAL, String.class, created.runId()))
                .contains("STALE_PLAN", actual.name());
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUCCESS", "PARTIAL"})
    void agentDraftUsesCapturedPromptAndPersistedUsage(String outcome) {
        Instant now = FIXED_NOW;
        when(clock.instant()).thenReturn(now);
        var week = LocalDate.of(2026, 12, 14);
        long owner = createProfile(now);
        var provider = new PlanningProvider(PROVIDER, PROVIDER_URL, PROVIDER_MODEL, "fixture-key");
        var strategy = PlanningStrategyType.SINGLE_AGENT;
        var policy = provider.currentPolicy(strategy, now, now.plusSeconds(55), now.plusSeconds(60));
        var run = runRows.saveAndFlush(PlanningRun.queued(owner, week, "agent-" + outcome, policy));
        entityManager.clear();
        var claim = worker.claim();
        assertThat(claim.policy()).isEqualTo(policy);
        var capture = worker.capture(claim);
        var candidate = PlanningEngine.generate(capture.inputs().snapshot());
        var terminal = new PlanningRunTerminal(outcome, "COMPLETED", strategy, "AI", 0L, 0L, 0L,
                5, 1, 1, 150L, 77L, 5, 0, true, 2);
    worker.publish(
        claim,
        capture,
        new PlanningProvider.Result(candidate.allocations(), "AI", policy.model(), null),
        null,
        terminal);
        entityManager.clear();

        var persisted = runRows.findById(run.getId()).orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo("SUCCEEDED");
        assertThat(persisted.getTerminal()).isEqualTo(terminal);
        var plan = (PlanningQueryService.Week) queries.week(owner, week).body();
        var draft = (PlanningQueryService.Revision) queries.revision(owner, plan.planId(),
                persisted.getRevisionId()).body();
    assertThat(draft.summary().path("promptVersion").asString()).isEqualTo(policy.promptVersion());
        assertThat(draft.summary().path("promptHash").asString()).isEqualTo(policy.promptHash());
        assertThat(draft.summary().path("model").asString()).isEqualTo(policy.model());
        assertThat(draft.summary().path("executionOutcome").asString()).isEqualTo(outcome);
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
        "PARTIAL,2026-11-01T06:30:00Z,120", "FALLBACK,2026-11-01T06:30:00Z,120",
        "PARTIAL,2026-11-01T05:30:00Z,60", "FALLBACK,2026-11-01T05:30:00Z,60"})
    void dstOverlapFactsUseCapturedDeadlineThroughWriterAndReader(String outcome, String deadlineText, long distance)
            throws Exception {
        Instant now = Instant.parse("2026-11-01T03:55:00Z");
        Instant deadline = Instant.parse(deadlineText);
        when(clock.instant()).thenReturn(now);
        when(clock.withZone(org.mockito.ArgumentMatchers.any())).thenReturn(
                Clock.fixed(now, java.time.ZoneId.of("America/New_York")));
        long owner = createProfile(now);
        long task = createTask(owner, deadline);
    jdbc.update(
        "update student_profile set zone_id='America/New_York', wake_minute=0,"
            + " sleep_start_minute=1080, target_session_minutes=30, preferred_period='ANY' where"
            + " user_id=?",
        owner);
    jdbc.update(
        "update academic_task set estimated_minutes=30, remaining_minutes=30, deadline_at=? where"
            + " id=?",
        java.time.LocalDateTime.ofInstant(deadline, ZoneOffset.UTC),
        task);
        entityManager.clear();
        var created = runs.create(owner, LocalDate.of(2026, 10, 26), "dst-" + outcome);
        var claim = worker.claim();
        var captured = worker.capture(claim);
        assertThat(captured.inputs().originalDeadlines().get(task)).isEqualTo(deadline);
        var snapshot = captured.inputs().snapshot();
        var allocation = new PlanningSnapshot.Allocation(999, task,
                java.time.LocalDateTime.parse("2026-11-01T00:00:00"),
                java.time.LocalDateTime.parse("2026-11-01T00:30:00"), false, false);
        assertThat(PlanningEngine.validate(snapshot, List.of(allocation)).valid()).isTrue();
        String provenance = FALLBACK.equals(outcome) ? RULE_BASED : "AI";
        var terminal = new PlanningRunTerminal(outcome, COMPLETED, PlanningStrategyType.WORKFLOW, provenance,
                0L, 0L, 0L, 1, 0, 1, 2L, 3L, 0, 0, true);
        worker.publish(claim, captured, new PlanningProvider.Result(List.of(allocation), provenance), null, terminal);
        entityManager.flush();
        entityManager.clear();
        var receipt = runs.get(owner, created.runId());
        assertThat(receipt.status()).isEqualTo("SUCCEEDED");
    var row =
        jdbc.queryForMap(
            "select plan_id, logical_session_id, reason_facts from plan_session where"
                + " revision_id=?",
            receipt.revisionId());
    var facts =
        new tools.jackson.databind.ObjectMapper().readTree((String) row.get("reason_facts"));
        assertThat(facts.get("deadlineAt").asString()).isEqualTo(deadlineText);
        assertThat(facts.get("minutesBeforeDeadline").asLong()).isEqualTo(distance);
        assertThat(facts.get("zoneId").asString()).isEqualTo("America/New_York");
        var explained = (PlanningQueryService.Explanation) queries.explanation(owner,
                ((Number) row.get("plan_id")).longValue(), receipt.revisionId(),
                ((Number) row.get("logical_session_id")).longValue()).body();
        assertThat(explained.status()).isEqualTo("GROUNDED");
        assertDstEvidence(owner, task, receipt.revisionId(), row, explained, deadlineText, distance);
    }

    private void assertDstEvidence(long owner, long task, long revision, java.util.Map<String, Object> row,
            PlanningQueryService.Explanation explained, String deadline, long distance) throws Exception {
        long plan = ((Number) row.get("plan_id")).longValue();
        long logical = ((Number) row.get("logical_session_id")).longValue();
        String expected = "Theo dữ liệu đã được ghi lại khi xếp lịch, phiên học này kéo dài 30 phút "
                + "và kết thúc trước hạn nộp " + distance + " phút.";
        long wrongDistance = distance == 120 ? 60 : 120;
        assertThat(explained.text()).isEqualTo(expected).doesNotContain("nộp " + wrongDistance + " phút");
        assertThat(explained.factors()).containsExactly(java.util.Map.of("code", "DEADLINE_DISTANCE",
                "endAt", "2026-11-01T04:30:00Z", "deadlineAt", deadline,
                "minutesBeforeDeadline", distance));
        var before = (PlanningQueryService.Revision) queries.revision(owner, plan, revision).body();
        assertThat(before.weeklyStrategySummary()).isEqualTo("Tuần này bạn dành 30 phút cho một phiên học "
                + "vào Chủ nhật. Có 1 phiên kết thúc trong vòng 24 giờ trước hạn nộp.");
        var originalHttp = dstHttp(owner, plan, revision, logical);
        assertThat(originalHttp.path("text").asString()).isEqualTo(expected);
        assertThat(originalHttp.path("factors").get(0).path("deadlineAt").asString())
                .isEqualTo(deadline);
        assertThat(originalHttp.path("factors").get(0).path("minutesBeforeDeadline").asLong()).isEqualTo(distance);
        long copy = dstManualCopy(owner, plan, revision);
        var copyHttp = dstHttp(owner, plan, copy, logical);
        assertThat(copyHttp.path("status")).isEqualTo(originalHttp.path("status"));
        assertThat(copyHttp.path("text")).isEqualTo(originalHttp.path("text"));
        assertThat(copyHttp.path("factors")).isEqualTo(originalHttp.path("factors"));
        jdbc.update("update academic_task set deadline_at='2026-11-02 06:30:00' where id=?", task);
        jdbc.update("update student_profile set zone_id='UTC',input_version=input_version+1 where user_id=?", owner);
        entityManager.flush();
        entityManager.clear();
        var after = (PlanningQueryService.Explanation) queries.explanation(owner, plan, revision, logical).body();
        var afterRevision = (PlanningQueryService.Revision) queries.revision(owner, plan, revision).body();
        assertThat(after).isEqualTo(explained);
        assertThat(afterRevision.weeklyStrategySummary()).isEqualTo(before.weeklyStrategySummary());
        assertThat(dstHttp(owner, plan, revision, logical)).isEqualTo(originalHttp);
        assertThat(dstHttp(owner, plan, copy, logical)).isEqualTo(copyHttp);
    }

    private long dstManualCopy(long owner, long plan, long revision) {
        long anotherTask = createTask(owner, Instant.parse("2026-11-01T09:00:00Z"));
        // 01:00–01:59 occurs twice during the overlap and is rejected by the hard time rules.
        var start = Instant.parse("2026-11-01T07:30:00Z");
        var input = new com.uit.se.doan2.edumate.planning.service.ManualSessionService.Input(
                anotherTask, start, start.plusSeconds(1800), false, null, null);
        var result = manual.edit(owner, plan, revision, null, "\"" + revision + "\"", "dst-copy",
                com.uit.se.doan2.edumate.planning.service.ManualSessionService.Action.ADD, input);
        entityManager.flush();
        entityManager.clear();
        return result.revisionId();
    }

    private tools.jackson.databind.JsonNode dstHttp(long owner, long plan, long revision, long logical)
            throws Exception {
        var user = new com.uit.se.doan2.edumate.security.CurrentUser(owner, "simulated", 0);
        var principal = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(user,
                null, List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_USER")));
        var response = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/v1/plans/{plan}/revisions/{revision}/sessions/{logical}/explanation",
                        plan, revision, logical).with(org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.authentication(principal)))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn();
        return mapper.readTree(response.getResponse().getContentAsString()).path("data");
    }

    @Test
    void readsBaselinePolicyAndTerminalWithoutAgentFields() {
        Instant now = FIXED_NOW;
        when(clock.instant()).thenReturn(now);
        var week = LocalDate.of(2026, 12, 14);
        var provider = new PlanningProvider(PROVIDER, PROVIDER_URL, PROVIDER_MODEL, "fixture-key");
        var policy = provider.currentPolicy(PlanningStrategyType.WORKFLOW, now,
                now.plusSeconds(55), now.plusSeconds(60));
    var run =
        runRows.saveAndFlush(PlanningRun.queued(createProfile(now), week, "legacy-json", policy));
    jdbc.update(
        """
        update planning_run set status='FAILED', policy_json=json_remove(policy_json, '$.agentPolicy'),
        terminal_json='{"outcome":"FAILED","termination":"PLAN_INVALID","modelCalls":4,"repairs":3}'
        where id=?
        """,
        run.getId());
        entityManager.clear();

        var historical = runRows.findById(run.getId()).orElseThrow();
        assertThat(historical.getPolicy()).isEqualTo(policy);
        assertThat(provider.policyAvailable(historical.getPolicy())).isTrue();
        assertThat(historical.getTerminal().generationAttempts()).isNull();
        assertThat(historical.getTerminal().modelCalls()).isEqualTo(4);
        assertThat(historical.getTerminal().repairs()).isEqualTo(3);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void realWorkerFailureRescuesCandidateOrRunsFallbackAndExplanation(boolean rescued) {
        var now = FIXED_NOW;
        when(clock.instant()).thenReturn(now);
        when(clock.withZone(org.mockito.ArgumentMatchers.any())).thenReturn(Clock.fixed(now, ZoneOffset.UTC));
        var week = LocalDate.of(2026, 12, 14);
        long owner = createProfile(now);
        createTask(owner, now.plusSeconds(86400 * 10));
    var provider = spy(new PlanningProvider(PROVIDER, PROVIDER_URL, PROVIDER_MODEL, "fixture-key"));
        var type = PlanningStrategyType.WORKFLOW;
        var policy = provider.currentPolicy(type, now, now.plusSeconds(55), now.plusSeconds(60));
    var run =
        runRows.saveAndFlush(PlanningRun.queued(owner, week, "w10-rescue-" + rescued, policy));
        entityManager.clear();
        var strategy = mock(PlanningStrategy.class);
        when(strategy.type()).thenReturn(type);
        when(strategy.provenance()).thenReturn("AI");
        when(strategy.usesModel()).thenReturn(true);
        when(strategy.failureReason()).thenReturn("PROVIDER_FAILED");
        when(strategy.fallbackOnFailure()).thenReturn(true);
    when(strategy.execute(any(), any()))
        .thenAnswer(
            inv -> {
              PlanningSnapshot input = inv.getArgument(0);
              com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext context =
                  inv.getArgument(1);
              if (rescued) {
                assertThat(context.registerCandidate(PlanningEngine.generate(input))).isTrue();
              }
              throw new IllegalStateException("fixture provider failure");
            });
    var runner =
        new PlanningWorker(
            worker,
            provider,
            clock,
            List.of(strategy, new DeterministicPlanningStrategy()),
            mock(TraceRecorder.class));
    try {
      runner.poll();
    } finally {
      runner.shutdown();
    }
        entityManager.flush();
        entityManager.clear();
        var persisted = runRows.findById(run.getId()).orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo("SUCCEEDED");
        assertThat(persisted.getTerminal().outcome()).isEqualTo(rescued ? "PARTIAL" : FALLBACK);
        var row = jdbc.queryForMap("select plan_id, logical_session_id, source from plan_session "
                + "where revision_id=? order by id limit 1", persisted.getRevisionId());
        assertThat(row.get("source")).isEqualTo(rescued ? "AI" : RULE_BASED);
        var explained = (PlanningQueryService.Explanation) queries.explanation(owner,
                ((Number) row.get("plan_id")).longValue(), persisted.getRevisionId(),
                ((Number) row.get("logical_session_id")).longValue()).body();
        assertThat(explained.status()).isEqualTo("GROUNDED");
    }

    @Test
    void invalidW5FallbackPersistsFailureWithoutPublishing() {
        var now = FIXED_NOW;
        when(clock.instant()).thenReturn(now);
        var week = LocalDate.of(2026, 12, 14);
        long owner = createProfile(now);
        var type = PlanningStrategyType.SINGLE_AGENT;
        var provider = spy(new PlanningProvider(
                PROVIDER, PROVIDER_URL, PROVIDER_MODEL, "fixture-key"));
        var policy = provider.currentPolicy(type, now, now.plusSeconds(55), now.plusSeconds(60));
        var run = runRows.saveAndFlush(PlanningRun.queued(owner, week, "invalid-fallback", policy));
        entityManager.clear();

        var task = new TaskDemand(1, owner, week.atTime(18, 0), 30, 60, 0);
    var malformed =
        new PlanningSnapshot(
            owner,
            week,
            week.atStartOfDay(),
            ZoneOffset.UTC,
            policy.rulesVersion(),
            180,
            60,
            "MORNING",
            List.of(),
            List.of(task, task),
            List.of());
        var invalid = PlanningEngine.generate(malformed);
    assertThat(invalid.violations())
        .extracting(PlanningEngine.Finding::code)
        .contains("DUPLICATE_TASK");
        doReturn(invalid).when(provider).fallback(any(), isNull());
        var strategy = mock(PlanningStrategy.class);
        when(strategy.type()).thenReturn(type);
        when(strategy.fallbackOnFailure()).thenReturn(true);
        when(strategy.failureReason()).thenReturn("POSSIBLE_LOOP");
        var runner = new PlanningWorker(worker, provider, clock, List.of(strategy, new DeterministicPlanningStrategy()),
                mock(TraceRecorder.class));
        try {
            runner.poll();
        } finally {
            runner.shutdown();
        }
        entityManager.clear();

        var failed = runRows.findById(run.getId()).orElseThrow();
        assertThat(failed.getStatus()).isEqualTo("FAILED");
        assertThat(failed.getErrorCode()).isEqualTo("PLAN_INVALID");
        assertThat(failed.getRevisionId()).isNull();
        assertThat(failed.getTerminal().outcome()).isEqualTo("FAILED");
        assertThat(failed.getTerminal().termination()).isEqualTo("PLAN_INVALID");
        assertThat(failed.getTerminal().actualStrategy()).isEqualTo(PlanningStrategyType.DETERMINISTIC);
        assertThat(jdbc.queryForObject(COUNT_REVISIONS, Long.class, owner))
                .isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void changedActiveOrDraftPointerDiscardsPublication(boolean changeActive) {
        var now = FIXED_NOW;
        when(clock.instant()).thenReturn(now);
        when(clock.withZone(org.mockito.ArgumentMatchers.any())).thenReturn(Clock.fixed(now, ZoneOffset.UTC));
        var week = LocalDate.of(2026, 12, 14);
        long owner = createProfile(now);
        var plan = planRows.saveAndFlush(new WeeklyStudyPlan(owner, week, now));
        var active = fixtureDraft(plan, null);
        active.apply(now);
        plan.publishDraft(active.getId(), now);
        plan.applyDraft(active.getId(), now);
        var draft = fixtureDraft(plan, active.getId());
        plan.publishDraft(draft.getId(), now);
        var replacement = fixtureDraft(plan, active.getId());
        entityManager.flush();

        var queued = runs.create(owner, week, "changed-pointer", "REPLAN");
        var claim = worker.claim();
        var captured = worker.capture(claim);
        assertThat(captured.inputs().baseActiveRevisionId()).isEqualTo(active.getId());
        assertThat(captured.draft()).isEqualTo(draft.getId());

        // Change exactly one pointer between capture and publish, leaving inputVersion untouched.
        if (changeActive) {
            active.supersede();
            replacement.apply(now);
            entityManager.flush();
      jdbc.update(
          "update weekly_study_plan set active_revision_id=? where id=?",
          replacement.getId(),
          plan.getId());
        } else {
            draft.supersede();
            entityManager.flush();
      jdbc.update(
          "update weekly_study_plan set draft_revision_id=? where id=?",
          replacement.getId(),
          plan.getId());
        }
        entityManager.clear();
        var proposal = PlanningEngine.generate(captured.inputs().snapshot());
        assertThat(proposal.valid()).isTrue();
        worker.publish(claim, captured, new PlanningProvider.Result(proposal.allocations(), RULE_BASED));
        entityManager.clear();

        var discarded = runs.get(owner, queued.runId());
        assertThat(discarded.errorCode()).isEqualTo("STALE_PLAN");
        assertThat(discarded.status()).isEqualTo(STALE);
        assertThat(discarded.revisionId()).isNull();
        var current = planRows.findById(plan.getId()).orElseThrow();
        assertThat(current.getActiveRevisionId()).isEqualTo(changeActive ? replacement.getId() : active.getId());
        assertThat(current.getDraftRevisionId()).isEqualTo(changeActive ? draft.getId() : replacement.getId());
        assertThat(jdbc.queryForObject(COUNT_REVISIONS, Long.class, owner))
                .isEqualTo(3L);
    }

    @Test
    void liveCutoffInvalidatesCapturedPlanBeforeExecutionDeadline() {
        var now = FIXED_NOW;
        when(clock.instant()).thenReturn(now);
        when(clock.withZone(org.mockito.ArgumentMatchers.any())).thenReturn(Clock.fixed(now, ZoneOffset.UTC));
        long owner = createProfile(now);
        createTask(owner, now.plusSeconds(3600 * 5));
        var week = LocalDate.of(2026, 12, 14);
        var queued = runs.create(owner, week, "cutoff-moved");
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var proposal = PlanningEngine.generate(captured.inputs().snapshot());
        assertThat(proposal.valid()).isTrue();
        assertThat(proposal.allocations().getFirst().start().toInstant(ZoneOffset.UTC)).isEqualTo(now);

        // The allocation start becomes historical while the original run deadline is still in the future.
        when(clock.instant()).thenReturn(now.plusSeconds(1));
        worker.publish(claim, captured, new PlanningProvider.Result(proposal.allocations(), RULE_BASED));
        entityManager.clear();

        var discarded = runs.get(owner, queued.runId());
        assertThat(discarded.errorCode()).isEqualTo("PLAN_INVALID");
        assertThat(discarded.status()).isEqualTo(STALE);
        assertThat(discarded.revisionId()).isNull();
        assertThat(planRows.findByOwnerIdAndWeekStart(owner, week)).isEmpty();
    }

    private PlanRevision fixtureDraft(WeeklyStudyPlan plan, Long baseRevision) {
    return revisionRows.saveAndFlush(
        PlanRevision.draft(
            plan.getOwnerId(),
            plan.getId(),
            plan.reserveRevisionNumber(FIXED_NOW),
            "GENERATE",
            baseRevision,
            0L,
            FIXED_NOW,
            FIXED_NOW,
            "{}",
            PlanningEngine.RULES_VERSION,
            "UTC"));
    }

    private long createProfile(Instant now) {
        var stamp = java.sql.Timestamp.from(now);
    jdbc.update(
        INSERT_INTO
            + " app_user(username,password_hash,enabled,token_version,created_at,updated_at)"
            + " values(?,?,true,0,?,?)",
        "w62-" + UUID.randomUUID(),
        "test",
        stamp,
        stamp);
        long owner = jdbc.queryForObject("select last_insert_id()", Long.class);
    jdbc.update(
        INSERT_INTO
            + " student_profile(user_id,full_name,zone_id,target_session_minutes,"
            + "max_daily_minutes,preferred_period,input_version,created_at,updated_at)"
            + " values(?,?,'UTC',60,240,'MORNING',0,?,?)",
        owner,
        "Test",
        stamp,
        stamp);
        return owner;
    }

    private long createTask(long owner, Instant deadline) {
    jdbc.update("insert into course(owner_id,name,color) values(?,?,'#4765BC')", owner, "Course");
        long course = jdbc.queryForObject("select last_insert_id()", Long.class);
    jdbc.update(
        INSERT_INTO
            + " academic_task(owner_id,course_id,title,type,deadline_at,estimated_minutes,"
            + "remaining_minutes,importance_tenths)"
            + " values(?,?,?,'OTHER',?,120,120,30)",
        owner,
        course,
        "Task",
        java.sql.Timestamp.from(deadline));
        return jdbc.queryForObject("select last_insert_id()", Long.class);
    }
}
