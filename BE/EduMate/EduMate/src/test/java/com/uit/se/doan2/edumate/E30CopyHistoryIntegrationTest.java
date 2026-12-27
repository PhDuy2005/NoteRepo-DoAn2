package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService.Action;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService.Input;
import com.uit.se.doan2.edumate.planning.service.PlanningCommandService;
import com.uit.se.doan2.edumate.planning.service.PlanningQueryService;
import com.uit.se.doan2.edumate.planning.service.PlanningRunService;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions;
import com.uit.se.doan2.edumate.progress.service.CheckInService;
import com.uit.se.doan2.edumate.progress.service.WeeklyProgressReader;
import com.uit.se.doan2.edumate.progress.service.WeeklyProgressService;

@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
@SpringBootTest(properties = "edumate.planning.worker-enabled=false")
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
@Transactional
class E30CopyHistoryIntegrationTest {
    private static final String DEADLINE_AT = "deadlineAt";
    private static final String STATUS_FIELD = "status";
    private static final String REVISION_LOGICAL = "where revision_id=? and logical_session_id=?";
    private static final String GROUNDED = "GROUNDED";
    private static final String INSUFFICIENT = "INSUFFICIENT_EVIDENCE";
    private static final String TEXT = "text";
    private static final String FACTORS = "factors";
    private static final String SUPERSEDED = "SUPERSEDED";
    private static final String RULE_BASED = "RULE_BASED";
    private static final String DRAFT_QUERY = "select draft_revision_id from weekly_study_plan where id=?";
    private static final String ACTIVE_QUERY = "select active_revision_id from weekly_study_plan where id=?";
    private static final String STATE_QUERY = "select state from plan_revision where id=?";
    private static final String SESSION_COUNT_QUERY = "select count(*) from plan_session where revision_id=?";
    private static final String INPUT_VERSION = "\"input-0\"";
    private static final String SCHEDULE_QUERY = "select logical_session_id,task_id,start_at,end_at,pinned,source "
            + "from plan_session where revision_id=? order by logical_session_id";

    @Autowired JdbcTemplate jdbc;
    @Autowired org.springframework.test.web.servlet.MockMvc mvc;
    @Autowired jakarta.persistence.EntityManager em;
    @Autowired PlanningRunService runs;
    @Autowired PlanningWorkerTransactions worker;
    @Autowired PlanningCommandService commands;
    @Autowired ManualSessionService manual;
    @Autowired PlanningQueryService queries;
    @Autowired CheckInService checkIns;
    @Autowired WeeklyProgressService progress;
    @Autowired WeeklyProgressReader progressReader;
    @Autowired com.uit.se.doan2.edumate.profile.service.ProfileService profiles;
    @Autowired tools.jackson.databind.ObjectMapper mapper;
    @Autowired org.springframework.transaction.support.TransactionTemplate fixtureTransactions;
    @MockitoBean Clock clock;
    @Autowired org.springframework.core.env.Environment environment;
    @Autowired jakarta.persistence.EntityManagerFactory entityManagerFactory;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean PlanningProvider providerSpy;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.uit.se.doan2.edumate.planning.provider.WorkflowPlanningStrategy workflowSpy;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.uit.se.doan2.edumate.planning.provider.SingleAgentPlanningStrategy singleSpy;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.uit.se.doan2.edumate.planning.provider.MultiAgentPlanningStrategy multiSpy;
    private E30ReadSideProbe readProbe;

    @org.junit.jupiter.api.BeforeEach
    void setupReadProbe() {
        readProbe = new E30ReadSideProbe(mvc, jdbc, environment, entityManagerFactory,
                "true".equals(System.getenv("W10_READ_AUDIT")), WITNESS, providerSpy, workflowSpy, singleSpy, multiSpy);
    }


    private static final E30ReadSideProbe.Witness WITNESS = new E30ReadSideProbe.Witness();

    @org.junit.jupiter.api.AfterAll
    static void stopWitness() {
        WITNESS.stop();
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        WITNESS.register(r);
        if (!IsolatedTestDatasource.isAllowed(System.getenv("DB_URL"))) {
            throw new IllegalStateException("Unsafe database");
        }
        r.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(new byte[32]));
        r.add("BOOTSTRAP_ADMIN_USERNAME", () -> "planning_command_admin_disabled");
        r.add("BOOTSTRAP_ADMIN_PASSWORD", () -> "planning-command-password-123");
    }

    record Setup(long owner, long plan, long revision) {}

    Setup setup() {
        Instant now = Instant.parse("2026-12-16T10:00:00Z");
        when(clock.instant()).thenReturn(now);
        when(clock.withZone(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Clock.fixed(now, ZoneOffset.UTC));
        var ts = java.sql.Timestamp.from(now);
        jdbc.update(
                "insert into"
                    + " app_user(username,password_hash,enabled,token_version,created_at,updated_at)"
                    + " values(?,?,true,0,?,?)",
                "w6-apply-" + UUID.randomUUID(),
                "test",
                ts,
                ts);
        long owner = jdbc.queryForObject("select last_insert_id()", Long.class);
        jdbc.update(
                "insert into"
                    + " student_profile(user_id,full_name,zone_id,target_session_"
                        + "minutes,max_daily_minutes,preferred_period,input_version,created_"
                        + "at,updated_at)"
                    + " values(?,?,'UTC',60,240,'MORNING',0,?,?)",
                owner,
                "Test",
                ts,
                ts);
        jdbc.update(
                "insert into course(owner_id,name,color) values(?,?,'#4765BC')", owner, "Course");
        long course = jdbc.queryForObject("select last_insert_id()", Long.class);
        jdbc.update(
                "insert into"
                    + " academic_task(owner_id,course_id,title,type,deadline_at,"
                        + "estimated_minutes,remaining_minutes,importance_tenths)"
                    + " values(?,?,?,'OTHER',?,120,120,30)",
                owner,
                course,
                "Task",
                java.sql.Timestamp.from(now.plusSeconds(864000)));
        runs.create(owner, LocalDate.of(2026, 12, 14), "generate");
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var fallback = PlanningEngine.generate(captured.inputs().snapshot());
        worker.publish(
                claim, captured, new PlanningProvider.Result(fallback.allocations(), RULE_BASED));
        em.flush();
        em.clear();
        long plan =
                jdbc.queryForObject(
                        "select id from weekly_study_plan where owner_id=?", Long.class, owner);
        long rev =
                jdbc.queryForObject(
                        DRAFT_QUERY,
                        Long.class,
                        plan);
        return new Setup(owner, plan, rev);
    }

    @Test
    void editingOneRowPreservesOtherDecisionAcrossRevision() {
        var s = setup();
        commands.apply(s.owner(), s.plan(), s.revision(), INPUT_VERSION, "e30-copy-apply");
        em.flush();
        em.clear();
        var rows = jdbc.query("SELECT logical_session_id,start_at FROM plan_session WHERE revision_id=? "
                + "ORDER BY start_at,id", (rs, index) -> new Row(rs.getLong(1),
                rs.getTimestamp(2).toInstant()), s.revision());
        assertThat(rows).hasSizeGreaterThanOrEqualTo(2);
        var movedRow = rows.get(0);
        var keptRow = rows.get(1);
        var before = explanation(s, s.revision(), keptRow.logical());
        assertThat(before.status()).isEqualTo(GROUNDED);
        when(clock.instant()).thenReturn(movedRow.start().minusSeconds(60));
        var start = Instant.parse("2026-12-20T14:00:00Z");
        var result = manual.edit(s.owner(), s.plan(), s.revision(), movedRow.logical(),
                "\"" + s.revision() + "\"", "e30-copy-move", Action.EDIT,
                new Input(null, start, start.plusSeconds(1800), null, null, null));
        em.flush();
        em.clear();
        var original = explanation(s, s.revision(), keptRow.logical());
        var copy = explanation(s, result.revisionId(), keptRow.logical());
        assertThat(original).isEqualTo(before);
        assertThat(copy.status()).isEqualTo(before.status());
        assertThat(copy.text()).isEqualTo(before.text());
        assertThat(copy.factors()).isEqualTo(before.factors());
        assertThat(copy.revisionId()).isNotEqualTo(before.revisionId());
    }

    @Test
    void missingNewFactsRemainsNewAndFailsCoverageWithoutChangingSchedule() throws Exception {
        var s = setup();
        long logical = jdbc.queryForObject("select min(logical_session_id) from plan_session where revision_id=?",
                Long.class, s.revision());
        var before = explanation(s, s.revision(), logical);
        assertThat(before.status()).isEqualTo(GROUNDED);
        var schedule = jdbc.queryForList(SCHEDULE_QUERY, s.revision());
        jdbc.update("update plan_session set reason_facts=null where revision_id=? and logical_session_id=?",
                s.revision(), logical);
        em.clear();
        var broken = explanation(s, s.revision(), logical);
        assertThat(broken.status()).isEqualTo(INSUFFICIENT);
        assertThat(broken.text()).isNull();
        assertThat(broken.factors()).isEmpty();
        // N comes from the known GENERATE writer path, not the now-missing facts.
        assertInsufficientHttp(s, s.revision(), logical);
        var coverage = E30NegativeControlMetrics.newCoverage(java.util.List.of(broken));
        assertThat(coverage.numerator()).isZero();
        assertThat(coverage.denominator()).isEqualTo(1);
        assertThat(coverage.status()).isEqualTo("FAIL");
        assertThat(jdbc.queryForList(SCHEDULE_QUERY, s.revision()))
                .isEqualTo(schedule);
        assertThat(jdbc.queryForObject(STATE_QUERY, String.class, s.revision())).isEqualTo("DRAFT");
    }

    @Test
    void corruptedCopyFailsHistoryWhileOriginalAndScheduleStayIntact() throws Exception {
        var s = setup();
        commands.apply(s.owner(), s.plan(), s.revision(), INPUT_VERSION, "e30-negative-copy-apply");
        em.clear();
        var rows = jdbc.query("select logical_session_id,start_at from plan_session where revision_id=? "
                + "order by start_at,id", (rs, index) -> new Row(rs.getLong(1),
                rs.getTimestamp(2).toInstant()), s.revision());
        assertThat(rows).hasSizeGreaterThanOrEqualTo(2);
        var moved = rows.get(0);
        var kept = rows.get(1);
        var before = explanation(s, s.revision(), kept.logical());
        assertThat(before.status()).isEqualTo(GROUNDED);
        when(clock.instant()).thenReturn(moved.start().minusSeconds(60));
        var start = Instant.parse("2026-12-20T14:00:00Z");
        var changed = manual.edit(s.owner(), s.plan(), s.revision(), moved.logical(),
                "\"" + s.revision() + "\"", "e30-negative-copy-move", Action.EDIT,
                new Input(null, start, start.plusSeconds(1800), null, null, null));
        em.flush();
        em.clear();
        var schedule = jdbc.queryForList(SCHEDULE_QUERY, changed.revisionId());
        jdbc.update("update plan_session set reason_facts=JSON_OBJECT('schemaVersion',1) "
                + REVISION_LOGICAL, changed.revisionId(), kept.logical());
        em.clear();
        var original = explanation(s, s.revision(), kept.logical());
        var copy = explanation(s, changed.revisionId(), kept.logical());
        assertThat(original).isEqualTo(before);
        assertThat(copy.status()).isEqualTo(INSUFFICIENT);
        assertThat(copy.text()).isNull();
        assertThat(copy.factors()).isEmpty();
        assertInsufficientHttp(s, changed.revisionId(), kept.logical());
        var history = E30NegativeControlMetrics.history(before, copy);
        assertThat(history.numerator()).isZero();
        assertThat(history.denominator()).isEqualTo(1);
        assertThat(history.status()).isEqualTo("FAIL");
        assertThat(jdbc.queryForList(SCHEDULE_QUERY, changed.revisionId()))
                .isEqualTo(schedule);
    }

    @Test
    void corruptedLegacyIsCountedAsInsufficientWithoutChangingSchedule() throws Exception {
        var s = setup();
        var row = jdbc.queryForMap("select logical_session_id,start_at,end_at from plan_session "
                + "where revision_id=? order by id limit 1", s.revision());
        long logical = ((Number) row.get("logical_session_id")).longValue();
        var start = (java.time.LocalDateTime) row.get("start_at");
        var end = (java.time.LocalDateTime) row.get("end_at");
        long duration = java.time.Duration.between(start, end).toMinutes();
        var deadline = end.plusHours(2).toInstant(ZoneOffset.UTC).toString();
        String legacy = mapper.writeValueAsString(java.util.Map.of("code", "AVAILABLE_BEFORE_DEADLINE",
                "durationMinutes", duration, DEADLINE_AT, deadline, "minutesBeforeDeadline", 120,
                "preferredPeriodMatched", false, TEXT, "untrusted legacy text"));
        jdbc.update("update plan_session set reason_facts=? where revision_id=? and logical_session_id=?",
                legacy, s.revision(), logical);
        em.clear();
        assertThat(explanation(s, s.revision(), logical).status()).isEqualTo(GROUNDED);
        var schedule = jdbc.queryForList(SCHEDULE_QUERY, s.revision());
        jdbc.update("update plan_session set reason_facts=JSON_SET(reason_facts,'$.minutesBeforeDeadline',121) "
                + REVISION_LOGICAL, s.revision(), logical);
        em.clear();
        var broken = explanation(s, s.revision(), logical);
        assertThat(broken.status()).isEqualTo(INSUFFICIENT);
        assertThat(broken.text()).isNull();
        assertThat(broken.factors()).isEmpty();
        assertInsufficientHttp(s, s.revision(), logical);
        assertThat(E30NegativeControlMetrics.legacy(java.util.List.of(broken))).containsExactly(1, 1);
        assertThat(jdbc.queryForList(SCHEDULE_QUERY, s.revision()))
                .isEqualTo(schedule);
        assertThat(jdbc.queryForObject(SESSION_COUNT_QUERY, Long.class, s.revision())).isGreaterThanOrEqualTo(2L);
        assertThat(jdbc.queryForObject(STATE_QUERY, String.class, s.revision())).isEqualTo("DRAFT");
    }

    // Four labelled pre-W10 fixtures, each read once at origin and once after a real manual copy.
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"NULL", "INCOMPLETE", "MISMATCH", "VALID"})
    void legacyCorpusOriginAndManualCopy(String kind) throws Exception {
        var s = setup();
        var rows = jdbc.query("select logical_session_id,start_at,end_at from plan_session where revision_id=? "
                + "order by start_at,id", (rs, index) -> new LegacyRow(rs.getLong(1),
                        rs.getObject(2, java.time.LocalDateTime.class).toInstant(ZoneOffset.UTC),
                        rs.getObject(3, java.time.LocalDateTime.class).toInstant(ZoneOffset.UTC)), s.revision());
        assertThat(rows).hasSize(2);
        var moved = rows.get(0);
        var kept = rows.get(1);
        var deadline = kept.end().plusSeconds(7200);
        var fields = new java.util.HashMap<String, Object>();
        fields.put("code", "AVAILABLE_BEFORE_DEADLINE");
        fields.put("durationMinutes", java.time.Duration.between(kept.start(), kept.end()).toMinutes());
        fields.put(DEADLINE_AT, deadline.toString());
        fields.put("minutesBeforeDeadline", "MISMATCH".equals(kind) ? 121 : 120);
        fields.put("preferredPeriodMatched", false);
        fields.put(TEXT, "untrusted fixture");
        if ("INCOMPLETE".equals(kind)) {
            fields.remove(DEADLINE_AT);
        }
        String facts = "NULL".equals(kind) ? null : mapper.writeValueAsString(fields);
        jdbc.update("update plan_session set reason_facts=? where revision_id=? and logical_session_id=?",
                facts, s.revision(), kept.logical());
        em.flush();
        em.clear();
        commands.apply(s.owner(), s.plan(), s.revision(), INPUT_VERSION, "legacy-corpus-apply");
        em.flush();
        em.clear();
        var original = legacyHttp(s, s.revision(), kept.logical());
        when(clock.instant()).thenReturn(moved.start().minusSeconds(60));
        var start = Instant.parse("2026-12-20T14:00:00Z");
        var changed = manual.edit(s.owner(), s.plan(), s.revision(), moved.logical(),
                "\"" + s.revision() + "\"", "legacy-corpus-edit", Action.EDIT,
                new Input(null, start, start.plusSeconds(1800), null, null, null));
        em.flush();
        em.clear();
        var copy = legacyHttp(s, changed.revisionId(), kept.logical());
        captureLegacyCorpus(s, kind, kept, deadline, changed.revisionId(), original, copy);
        for (var actual : java.util.List.of(original, copy)) {
            if ("VALID".equals(kind)) {
                assertThat(actual.path(STATUS_FIELD).asString()).isEqualTo(GROUNDED);
                assertThat(actual.path(TEXT).asString()).isEqualTo(
                        "Dựa trên thời điểm được ghi lại trong "
                        + "dữ liệu đã lưu khi xếp lịch, "
                        + "phiên học này kết thúc "
                        + "trước hạn nộp 120 phút.");
                var factor = actual.path(FACTORS).get(0);
                assertThat(actual.path(FACTORS).size()).isEqualTo(1);
                assertThat(factor.path("code").asString()).isEqualTo("DEADLINE_DISTANCE");
                assertThat(factor.path("endAt").asString()).isEqualTo(kept.end().toString());
                assertThat(factor.path(DEADLINE_AT).asString()).isEqualTo(deadline.toString());
                assertThat(factor.path("minutesBeforeDeadline").asLong()).isEqualTo(120);
            } else {
                assertThat(actual.path(STATUS_FIELD).asString()).isEqualTo(INSUFFICIENT);
                assertThat(actual.path(TEXT).isNull()).isTrue();
                assertThat(actual.path(FACTORS).size()).isZero();
            }
        }
        assertThat(copy.path(STATUS_FIELD)).isEqualTo(original.path(STATUS_FIELD));
        assertThat(copy.path(TEXT)).isEqualTo(original.path(TEXT));
        assertThat(copy.path(FACTORS)).isEqualTo(original.path(FACTORS));
    }

    private void captureLegacyCorpus(Setup s, String kind, LegacyRow kept, Instant deadline, long copyRevision,
            tools.jackson.databind.JsonNode original, tools.jackson.databind.JsonNode copy) throws Exception {
        var corpus = E30Corpus.open("LEGACY-" + kind);
        String expected = "VALID".equals(kind)
                ? "Dựa trên thời điểm được ghi lại trong dữ liệu đã lưu khi xếp lịch, "
                    + "phiên học này kết thúc trước hạn nộp 120 phút."
                : null;
        for (var observation : java.util.List.of(
                java.util.Map.entry("origin", original), java.util.Map.entry("copy", copy))) {
            var data = observation.getValue();
            long revision = "origin".equals(observation.getKey()) ? s.revision() : copyRevision;
            boolean valid = "VALID".equals(kind);
            boolean factorCorrect = valid && legacyFactorCorrect(data, kept, deadline);
            boolean contract = valid ? factorCorrect : data.path(TEXT).isNull() && data.path(FACTORS).size() == 0;
            corpus.read(observation.getKey(), new E30Corpus.Binding(s.owner(), s.plan(), revision, kept.logical()),
                    data.path(STATUS_FIELD).asString(), data.path(TEXT).isNull() ? null : data.path(TEXT).asString(),
                    data.path(FACTORS).toString(), expected, contract, valid
                            ? java.util.List.of(new E30Corpus.Clause("deadline distance", "fixture end plus 120m",
                                    factorCorrect && expected.equals(data.path(TEXT).asString())))
                            : java.util.List.of());
        }
        String originFacts = jdbc.queryForObject("select reason_facts from plan_session "
                + REVISION_LOGICAL, String.class, s.revision(), kept.logical());
        String copyFacts = jdbc.queryForObject("select reason_facts from plan_session "
                + REVISION_LOGICAL, String.class, copyRevision, kept.logical());
        corpus.pair("origin", "copy", java.util.Objects.equals(originFacts, copyFacts));
        corpus.observeSummary(queries, "origin");
        corpus.save(mapper);
    }

    private boolean legacyFactorCorrect(tools.jackson.databind.JsonNode data, LegacyRow kept, Instant deadline) {
        return data.path(FACTORS).size() == 1
                && data.path(FACTORS).get(0).path("code").asString().equals("DEADLINE_DISTANCE")
                && data.path(FACTORS).get(0).path("endAt").asString().equals(kept.end().toString())
                && data.path(FACTORS).get(0).path(DEADLINE_AT).asString().equals(deadline.toString())
                && data.path(FACTORS).get(0).path("minutesBeforeDeadline").asLong() == 120;
    }

    private tools.jackson.databind.JsonNode legacyHttp(Setup s, long revision, long logical) throws Exception {
        var principal = new com.uit.se.doan2.edumate.security.CurrentUser(s.owner(), "simulated", 0);
        var auth = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                .authentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        principal, null, java.util.List.of(new org.springframework.security.core.authority
                                .SimpleGrantedAuthority("ROLE_USER"))));
        var response = readProbe.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/v1/plans/{plan}/revisions/{revision}/sessions/{logical}/explanation",
                        s.plan(), revision, logical).with(auth), 200, E30ReadSideProbe.Endpoint.EXPLANATION);
        var data = mapper.readTree(response.getResponse().getContentAsString()).path("data");
        assertThat(data.path("revisionId").asLong()).isEqualTo(revision);
        assertThat(data.path("logicalSessionId").asLong()).isEqualTo(logical);
        return data;
    }

    private record LegacyRow(long logical, Instant start, Instant end) { }

    @Test
    void stableSummaryThroughRevisionLifecycle() throws Exception {
        var s = setup();
        var rows = jdbc.query("select logical_session_id,start_at from plan_session where revision_id=? "
                + "order by start_at", (rs, index) -> new Row(rs.getLong(1), rs.getTimestamp(2).toInstant()),
                s.revision());
        assertThat(rows).hasSize(2);
        var snapshots = new java.util.ArrayList<Snapshot>();
        snapshots.add(snapshot(s));
        commands.apply(s.owner(), s.plan(), s.revision(), INPUT_VERSION, "d6-apply");
        snapshots.add(snapshot(s));
        when(clock.instant()).thenReturn(rows.getFirst().start());
        String match = "\"" + s.revision() + "\"";
        checkIns.record(new CheckInService.Target(s.owner(), s.plan(), s.revision(), rows.getFirst().logical()),
                match, "d6-progress", new com.uit.se.doan2.edumate.progress.service.CheckInInput(
                        com.uit.se.doan2.edumate.progress.domain.SessionOutcome.COMPLETED, null, null, null));
        snapshots.add(snapshot(s));
        var start = Instant.parse("2026-12-20T14:00:00Z");
        manual.edit(s.owner(), s.plan(), s.revision(), rows.getLast().logical(), match, "d6-move",
                Action.EDIT, new Input(null, start, start.plusSeconds(1800), null, null, null));
        snapshots.add(snapshot(s));
        assertThat(jdbc.update("update student_profile set zone_id='Pacific/Auckland' where user_id=?",
                s.owner())).isOne();
        snapshots.add(snapshot(s));
        assertThat(jdbc.update("update academic_task set archived_at=now(),deadline_at='2026-12-16 15:00:00' "
                + "where owner_id=?", s.owner())).isOne();
        snapshots.add(snapshot(s));
        E30SummaryEvidence.record("lifecycle", snapshots);
        assertThat(snapshots).extracting(Snapshot::state)
                .containsExactly("DRAFT", "ACTIVE", "ACTIVE", SUPERSEDED, SUPERSEDED, SUPERSEDED);
        assertThat(snapshots).extracting(Snapshot::text).containsOnly(
                "Tuần này bạn có 120 phút học trong 2 phiên trải trên 1 ngày."
                + " Công việc này được chia thành 2 phiên.");
    }

    private record Snapshot(long owner, long plan, long revision, String state, String text) { }

    private Snapshot snapshot(Setup s) throws Exception {
        em.flush();
        em.clear();
        var principal = new com.uit.se.doan2.edumate.security.CurrentUser(s.owner(), "simulated", 0);
        var auth = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                .authentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        principal, null, java.util.List.of(new org.springframework.security.core.authority
                                .SimpleGrantedAuthority("ROLE_USER"))));
        var response = readProbe.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/v1/plans/{plan}/revisions/{revision}", s.plan(), s.revision()).with(auth), 200,
                E30ReadSideProbe.Endpoint.REVISION);
        var data = mapper.readTree(response.getResponse().getContentAsString()).path("data");
        assertThat(data.path("revisionId").asLong()).isEqualTo(s.revision());
        return new Snapshot(s.owner(), s.plan(), data.path("revisionId").asLong(), data.path("state").asString(),
                data.path("weeklyStrategySummary").asString());
    }

    @Test
    void tiedDayAndTaskSummaryMatchesExactRevisionGet() throws Exception {
        var s = setup();
        var ids = jdbc.queryForList("select logical_session_id from plan_session where revision_id=? order by id",
                Long.class, s.revision());
        assertThat(ids).hasSize(2);
        long course = jdbc.queryForObject("select id from course where owner_id=?", Long.class, s.owner());
        jdbc.update("insert into academic_task(owner_id,course_id,title,type,deadline_at,estimated_minutes,"
                + "remaining_minutes,importance_tenths) values(?,?,?,'OTHER',?,60,60,30)",
                s.owner(), course, "Second simulated task", "2026-12-26 10:00:00");
        long otherTask = jdbc.queryForObject("select max(id) from academic_task where owner_id=?", Long.class,
                s.owner());
        jdbc.update("update plan_session set start_at=?,end_at=?,reason_facts=null "
                + REVISION_LOGICAL, "2026-12-14 08:00:00",
                "2026-12-14 09:00:00", s.revision(), ids.get(0));
        jdbc.update("update plan_session set task_id=?,start_at=?,end_at=?,reason_facts=null "
                + REVISION_LOGICAL, otherTask, "2026-12-15 08:00:00",
                "2026-12-15 09:00:00", s.revision(), ids.get(1));
        String actual = snapshot(s).text();
        String expected = "Tuần này bạn có 120 phút học trong 2 phiên trải trên 2 ngày."
                + " Có 2 ngày cùng có nhiều giờ học nhất, mỗi ngày 60 phút."
                + " Có 2 công việc cùng nhiều thời gian nhất, mỗi công việc 60 phút.";
        boolean matches = expected.equals(actual);
        var corpus = E30Corpus.open("SUMMARY-TIED");
        corpus.summary(s.owner(), s.plan(), s.revision(), actual, expected,
                java.util.List.of(new E30Corpus.Clause("120 minutes", "two fixture intervals of 60 minutes", matches),
                        new E30Corpus.Clause("two sessions", "two fixture allocation rows", matches),
                        new E30Corpus.Clause("two days", "fixture start dates", matches),
                        new E30Corpus.Clause("day tie", "60 minutes on each fixture day", matches),
                        new E30Corpus.Clause("task tie", "60 minutes per fixture task", matches)));
        jdbc.update("update academic_task set title=?, deadline_at=? where id=?",
                "Changed simulated task", "2027-01-31 10:00:00", otherTask);
        String repeatedText = snapshot(s).text();
        corpus.repeatSummary(s.owner(), s.plan(), s.revision(), repeatedText);
        corpus.save(mapper);
        assertThat(repeatedText).isEqualTo(expected);
    }

    private void assertInsufficientHttp(Setup s, long revision, long logical) throws Exception {
        var principal = new com.uit.se.doan2.edumate.security.CurrentUser(s.owner(), "simulated", 0);
        var auth = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                .authentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        principal, null, java.util.List.of(new org.springframework.security.core.authority
                                .SimpleGrantedAuthority("ROLE_USER"))));
        var result = readProbe.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/v1/plans/{plan}/revisions/{revision}/sessions/{logical}/explanation",
                        s.plan(), revision, logical).with(auth), 200, E30ReadSideProbe.Endpoint.EXPLANATION,
                E30ReadSideProbe.Sample.NEGATIVE_CONTROL);
        var data = mapper.readTree(result.getResponse().getContentAsString()).path("data");
        assertThat(data.path(STATUS_FIELD).asString()).isEqualTo(INSUFFICIENT);
        assertThat(data.path(TEXT).isNull()).isTrue();
        assertThat(data.path(FACTORS).size()).isZero();
    }

    private PlanningQueryService.Explanation explanation(Setup s, long revision, long logical) {
        return (PlanningQueryService.Explanation) queries.explanation(s.owner(), s.plan(), revision, logical).body();
    }

    private record Row(long logical, Instant start) {}
}
