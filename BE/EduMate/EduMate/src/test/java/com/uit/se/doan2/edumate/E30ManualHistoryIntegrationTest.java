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

@SpringBootTest(properties = "edumate.planning.worker-enabled=false")
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
@Transactional
class E30ManualHistoryIntegrationTest {
    private static final String CODE_FIELD = "code";
    private static final String REASON_FACTS = "reason_facts";
    private static final String LAST_INSERT_ID = "select last_insert_id()";
    private static final String GROUNDED = "GROUNDED";
    private static final String SUPERSEDED = "SUPERSEDED";
    private static final String RULE_BASED = "RULE_BASED";
    private static final String DRAFT_QUERY = "select draft_revision_id from weekly_study_plan where id=?";
    private static final String ACTIVE_QUERY = "select active_revision_id from weekly_study_plan where id=?";
    private static final String STATE_QUERY = "select state from plan_revision where id=?";
    private static final String SESSION_COUNT_QUERY = "select count(*) from plan_session where revision_id=?";
    private static final String INPUT_VERSION = "\"input-0\"";

    @Autowired JdbcTemplate jdbc;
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
    @Autowired org.springframework.test.web.servlet.MockMvc mvc;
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
                "true".equals(System.getenv("W10_READ_AUDIT")), providerSpy, workflowSpy, singleSpy, multiSpy);
    }


    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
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
        long owner = jdbc.queryForObject(LAST_INSERT_ID, Long.class);
        jdbc.update(
                "insert into"
                    + " student_profile(user_id,full_name,zone_id,target_session_"
                        + "minutes,max_daily_minutes,preferred_period,input_version,created_"
                        + "at,updated_at)"
                    + " values(?,?,'Asia/Ho_Chi_Minh',60,240,'MORNING',0,?,?)",
                owner,
                "Test",
                ts,
                ts);
        jdbc.update(
                "insert into course(owner_id,name,color) values(?,?,'#4765BC')", owner, "Course");
        long course = jdbc.queryForObject(LAST_INSERT_ID, Long.class);
        jdbc.update(
                "insert into"
                    + " academic_task(owner_id,course_id,title,type,deadline_at,"
                        + "estimated_minutes,remaining_minutes,importance_tenths)"
                    + " values(?,?,?,'OTHER',?,120,120,30)",
                owner,
                course,
                "Task",
                "2026-12-26 10:00:00");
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
    void manualEditKeepsOldDecisionAfterPreferenceChange() throws Exception {
        var s = setup();
        commands.apply(s.owner(), s.plan(), s.revision(), INPUT_VERSION, "e30-base");
        em.flush();
        em.clear();
        var row = firstAllocation(s.revision());
        var old = explanation(s, s.revision(), row.logical());
        assertThat(old.status()).isEqualTo(GROUNDED);
        when(clock.instant()).thenReturn(row.start().minusSeconds(60));
        var movedStart = Instant.parse("2026-12-20T14:00:00Z");
        var moved = manual.edit(s.owner(), s.plan(), s.revision(), row.logical(), match(s.revision()),
                "e30-move", Action.EDIT,
                new Input(null, movedStart, movedStart.plusSeconds(1800), null, null, null));
        em.flush();
        em.clear();
        var actual = explanation(s, moved.revisionId(), row.logical());
        String expected = "Bạn đã đổi giờ học của phiên này. "
                + "Theo thông tin được ghi trong lịch đã lưu, phiên học kết thúc trước hạn nộp 8370 phút.";
        assertThat(actual.status()).isEqualTo(GROUNDED);
        assertThat(actual.text()).isEqualTo(expected);
        capture("manual-explanation", actual.text());
        assertThat(actual.factors()).containsExactly(java.util.Map.of(
                CODE_FIELD, "DEADLINE_DISTANCE", "endAt", "2026-12-20T14:30:00Z",
                "deadlineAt", "2026-12-26T10:00:00Z", "minutesBeforeDeadline", 8370L));
        assertThat(expected.split("\\s+").length).isBetween(20, 60);
        assertThat(expected.chars().filter(c -> c == '.').count()).isEqualTo(2);
        assertThat(actual.text()).isNotEqualTo(expected.replace("8370", "60"));
        assertThat(actual.text()).isNotEqualTo(expected.replace("đổi giờ", "đổi nhiệm vụ"));
        var request = mapper.readValue("{\"timezone\":\"Asia/Ho_Chi_Minh\",\"preferredPeriod\":\"EVENING\"}",
                com.uit.se.doan2.edumate.profile.domain.dto.request.UpdateProfileRequest.class);
        long version = jdbc.queryForObject("select input_version from student_profile where user_id=?",
                Long.class, s.owner());
        profiles.patch(s.owner(), "\"input-" + version + "\"", request);
        em.flush();
        em.clear();
        assertThat(explanation(s, s.revision(), row.logical())).isEqualTo(old);
        assertThat(explanation(s, moved.revisionId(), row.logical())).isEqualTo(actual);
        long task = jdbc.queryForObject("select task_id from plan_session where revision_id=? and logical_session_id=?",
                Long.class, s.revision(), row.logical());
        jdbc.update("insert into study_session(owner_id,plan_id,created_at) values(?,?,NOW())", s.owner(), s.plan());
        long legacy = jdbc.queryForObject(LAST_INSERT_ID, Long.class);
        String legacyFacts = "{\"code\":\"AVAILABLE_BEFORE_DEADLINE\",\"durationMinutes\":30,"
                + "\"deadlineAt\":\"2026-12-26T10:00:00Z\",\"minutesBeforeDeadline\":8370,"
                + "\"preferredPeriodMatched\":false,\"text\":\"untrusted\"}";
        jdbc.update("insert into plan_session(owner_id,plan_id,revision_id,logical_session_id,task_id,start_at,"
                + "end_at,pinned,source,reason_facts,created_at) values(?,?,?,?,?,? ,?,false,'RULE_BASED',?,NOW())",
                s.owner(), s.plan(), s.revision(), legacy, task, "2026-12-20 14:00:00",
                "2026-12-20 14:30:00", legacyFacts);
        em.clear();
        var legacyExplanation = explanation(s, s.revision(), legacy);
        assertThat(legacyExplanation.status()).isEqualTo(GROUNDED);
        assertThat(legacyExplanation.text()).contains("8370").doesNotContain("untrusted");
        capture("legacy-explanation", legacyExplanation.text());
        jdbc.update("insert into study_session(owner_id,plan_id,created_at) values(?,?,NOW())", s.owner(), s.plan());
        long missingLegacy = jdbc.queryForObject(LAST_INSERT_ID, Long.class);
        jdbc.update("insert into plan_session(owner_id,plan_id,revision_id,logical_session_id,task_id,start_at,"
                + "end_at,pinned,source,reason_facts,created_at) values(?,?,?,?,?,? ,?,false,'RULE_BASED',null,NOW())",
                s.owner(), s.plan(), s.revision(), missingLegacy, task, "2026-12-20 15:00:00", "2026-12-20 15:30:00");
        em.clear();
        var missing = explanation(s, s.revision(), missingLegacy);
        assertThat(missing.status()).isEqualTo("INSUFFICIENT_EVIDENCE");
        assertThat(missing.text()).isNull();
        assertThat(missing.factors()).isEmpty();
        String facts = jdbc.queryForObject("select reason_facts from plan_session "
                + "where revision_id=? and logical_session_id=?", String.class, moved.revisionId(), row.logical());
        assertThat(facts).contains("Asia/Ho_Chi_Minh", "2026-12-26T10:00:00Z", "8370");
        assertThat(jdbc.queryForObject("select zone_id from plan_revision where id=?", String.class,
                moved.revisionId())).isEqualTo("Asia/Ho_Chi_Minh");
        // Controlled DB fixture: profile API currently permits only Asia/Ho_Chi_Minh.
        jdbc.update("update student_profile set zone_id='UTC', input_version=input_version+1 where user_id=?",
                s.owner());
        em.clear();
        assertThat(explanation(s, s.revision(), row.logical())).isEqualTo(old);
        assertThat(explanation(s, moved.revisionId(), row.logical())).isEqualTo(actual);
        assertThat(jdbc.queryForObject("select reason_facts from plan_session "
                + "where revision_id=? and logical_session_id=?", String.class, moved.revisionId(), row.logical()))
                .isEqualTo(facts);
    }

    @Test
    void manualSameSlotPatchPreservesDecisionButTaskReplacementCreatesNewOne() throws Exception {
        var s = setup();
        commands.apply(s.owner(), s.plan(), s.revision(), INPUT_VERSION, "e30-manual-base");
        em.flush();
        em.clear();
        long course = jdbc.queryForObject("select id from course where owner_id=?", Long.class, s.owner());
        long firstTask = addManualTask(s.owner(), course, "First simulated task", "2026-12-26 10:00:00");
        long secondTask = addManualTask(s.owner(), course, "Second simulated task", "2026-12-27 10:00:00");
        jdbc.update("update student_profile set input_version=input_version+1 where user_id=?", s.owner());
        em.clear();
        Instant start = Instant.parse("2026-12-20T14:00:00Z");
        Instant end = Instant.parse("2026-12-20T14:30:00Z");
        var added = manual.edit(s.owner(), s.plan(), s.revision(), null, match(s.revision()),
                "e30-manual-add", Action.ADD, new Input(firstTask, start, end, false, null, null));
        em.flush();
        em.clear();
        var original = manualRow(added.revisionId(), firstTask);
        long logical = ((Number) original.get("logical_session_id")).longValue();
        String facts = (String) original.get(REASON_FACTS);
        var originalFacts = mapper.readTree(facts);
        assertThat(original.get("source")).isEqualTo("MANUAL");
        assertThat(originalFacts.path("decisionType").asString()).isEqualTo("MANUAL_ADD");
        assertThat(originalFacts.path("originRevisionId").asLong()).isEqualTo(added.revisionId());
        var before = explanation(s, added.revisionId(), logical);
        assertThat(before.status()).isEqualTo(GROUNDED);

        jdbc.update("update academic_task set deadline_at=? where id=?", "2026-12-25 10:00:00", firstTask);
        jdbc.update("update student_profile set preferred_period='EVENING',input_version=input_version+1 "
                + "where user_id=?", s.owner());
        em.clear();
        var patched = manual.edit(s.owner(), s.plan(), added.revisionId(), logical, match(added.revisionId()),
                "e30-manual-same-slot", Action.EDIT, new Input(firstTask, start, end, false, null, null));
        em.flush();
        em.clear();
        var copy = manualRow(patched.revisionId(), firstTask);
        assertThat(((Number) copy.get("logical_session_id")).longValue()).isEqualTo(logical);
        assertThat(copy.get("source")).isEqualTo("MANUAL");
        assertThat(copy.get(REASON_FACTS)).isEqualTo(facts);
        assertThat(copy.get("explanation_origin_revision_id")).isNull();
        assertThat(mapper.readTree((String) copy.get(REASON_FACTS))
                .path("originRevisionId").asLong()).isEqualTo(added.revisionId());
        var kept = explanation(s, patched.revisionId(), logical);
        assertThat(kept.status()).isEqualTo(before.status());
        assertThat(kept.text()).isEqualTo(before.text());
        assertThat(kept.factors()).isEqualTo(before.factors());

        var replaced = manual.edit(s.owner(), s.plan(), patched.revisionId(), logical, match(patched.revisionId()),
                "e30-manual-replace-task", Action.EDIT, new Input(secondTask, null, null, null, null, null));
        em.flush();
        em.clear();
        var replacement = manualRow(replaced.revisionId(), secondTask);
        long newLogical = ((Number) replacement.get("logical_session_id")).longValue();
        assertThat(newLogical).isNotEqualTo(logical);
        assertThat(replacement.get("source")).isEqualTo("MANUAL");
        assertThat(replacement.get("start_at")).isEqualTo(original.get("start_at"));
        assertThat(replacement.get("end_at")).isEqualTo(original.get("end_at"));
        var newFacts = mapper.readTree((String) replacement.get(REASON_FACTS));
        assertThat(newFacts.path("decisionType").asString()).isEqualTo("MANUAL_REPLACE");
        assertThat(newFacts.path("taskId").asLong()).isEqualTo(secondTask);
        assertThat(newFacts.path("logicalSessionId").asLong()).isEqualTo(newLogical);
        assertThat(newFacts.path("originRevisionId").asLong()).isEqualTo(replaced.revisionId());
        assertThat(newFacts.path("deadlineAt").asString()).isEqualTo("2026-12-27T10:00:00Z");
        assertThat(newFacts.path("minutesBeforeDeadline").asLong()).isEqualTo(9810);
        var after = explanation(s, replaced.revisionId(), newLogical);
        assertThat(after.status()).isEqualTo(GROUNDED);
        assertThat(after.text()).contains("9810").contains("Bạn đã đổi nhiệm vụ");
        assertThat(after.factors()).containsExactly(java.util.Map.of(CODE_FIELD, "DEADLINE_DISTANCE",
                "endAt", "2026-12-20T14:30:00Z", "deadlineAt", "2026-12-27T10:00:00Z",
                "minutesBeforeDeadline", 9810L), java.util.Map.of(CODE_FIELD, "PREFERRED_START",
                "preferredPeriod", "EVENING", "preferredPeriodMatched", true));
        assertThat(explanation(s, added.revisionId(), logical)).isEqualTo(before);
        assertThat(explanation(s, patched.revisionId(), logical)).isEqualTo(kept);
        assertThat(jdbc.queryForObject("select count(*) from plan_session where revision_id=? "
                + "and logical_session_id=?", Long.class, replaced.revisionId(), logical)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from manual_override_audit where owner_id=?",
                Long.class, s.owner())).isZero();
        captureManualCorpus(s, added.revisionId(), patched.revisionId(), replaced.revisionId(), logical, newLogical,
                java.util.Objects.equals(facts, copy.get(REASON_FACTS)));
    }

    private void captureManualCorpus(Setup s, long added, long patched, long replaced, long logical,
            long replacementLogical, boolean factsEqual) throws Exception {
        var corpus = E30Corpus.open("MANUAL-ADD-PATCH-REPLACE");
        String addText = "Bạn đã thêm phiên học này vào lịch. Theo thông tin được ghi trong lịch đã lưu, "
                + "phiên học kết thúc trước hạn nộp 8370 phút.";
        String replaceText = "Bạn đã đổi nhiệm vụ của phiên học này. Theo thông tin được ghi trong lịch đã lưu, "
                + "phiên học kết thúc trước hạn nộp 9810 phút, giờ bắt đầu nằm trong buổi tối bạn ưu tiên.";
        manualRead(corpus, s, "add", added, logical, addText, "2026-12-26T10:00:00Z", 8370, false);
        manualRead(corpus, s, "patch", patched, logical, addText, "2026-12-26T10:00:00Z", 8370, false);
        manualRead(corpus, s, "replace", replaced, replacementLogical, replaceText,
                "2026-12-27T10:00:00Z", 9810, true);
        corpus.pair("add", "patch", factsEqual);
        corpus.save(mapper);
    }

    private void manualRead(E30Corpus corpus, Setup s, String slot, long revision, long logical, String expected,
            String deadline, int minutes, boolean preferred) throws Exception {
        var principal = new com.uit.se.doan2.edumate.security.CurrentUser(s.owner(), "simulated", 0);
        var auth = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                .authentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        principal, null, java.util.List.of(new org.springframework.security.core.authority
                                .SimpleGrantedAuthority("ROLE_USER"))));
        var response = readProbe.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/v1/plans/{plan}/revisions/{revision}/sessions/{logical}/explanation",
                        s.plan(), revision, logical).with(auth), 200, E30ReadSideProbe.Endpoint.EXPLANATION);
        var data = mapper.readTree(response.getResponse().getContentAsString()).path("data");
        var factors = data.path("factors");
        boolean valid = response.getResponse().getStatus() == 200 && data.path("planId").asLong() == s.plan()
                && data.path("revisionId").asLong() == revision && data.path("logicalSessionId").asLong() == logical
                && factors.size() == (preferred ? 2 : 1)
                && "DEADLINE_DISTANCE".equals(factors.get(0).path(CODE_FIELD).asString())
                && "2026-12-20T14:30:00Z".equals(factors.get(0).path("endAt").asString())
                && deadline.equals(factors.get(0).path("deadlineAt").asString())
                && factors.get(0).path("minutesBeforeDeadline").asLong() == minutes
                && (!preferred || ("PREFERRED_START".equals(factors.get(1).path(CODE_FIELD).asString())
                    && "EVENING".equals(factors.get(1).path("preferredPeriod").asString())
                    && factors.get(1).path("preferredPeriodMatched").asBoolean()));
        var clauses = new java.util.ArrayList<E30Corpus.Clause>();
        clauses.add(new E30Corpus.Clause("manual action", "fixture command action",
                expected.equals(data.path("text").asString())));
        clauses.add(new E30Corpus.Clause("deadline distance", "fixture end and original deadline", valid));
        if (preferred) {
            clauses.add(new E30Corpus.Clause("preferred period", "fixture local start and preference", valid));
        }
        corpus.read(slot, new E30Corpus.Binding(s.owner(), s.plan(), revision, logical),
                data.path("status").asString(), data.path("text").asString(), factors.toString(), expected, valid,
                clauses);
    }

    private long addManualTask(long owner, long course, String title, String deadline) {
        jdbc.update("insert into academic_task(owner_id,course_id,title,type,deadline_at,"
                + "estimated_minutes,remaining_minutes,importance_tenths) values(?,?,?,'OTHER',?,60,60,30)",
                owner, course, title, deadline);
        return jdbc.queryForObject(LAST_INSERT_ID, Long.class);
    }

    private java.util.Map<String, Object> manualRow(long revision, long task) {
        return jdbc.queryForMap("select logical_session_id,start_at,end_at,source,reason_facts,"
                + "explanation_origin_revision_id from plan_session where revision_id=? and task_id=?",
                revision, task);
    }

    private void capture(String name, String text) throws java.io.IOException {
        String directory = System.getenv("E30_CAPTURE");
        if (directory == null || directory.isBlank()) {
            return;
        }
        var path = java.nio.file.Path.of(directory);
        java.nio.file.Files.createDirectories(path);
        java.nio.file.Files.writeString(path.resolve(name + ".txt"), text, java.nio.charset.StandardCharsets.UTF_8);
    }

    private PlanningQueryService.Explanation explanation(Setup s, long revision, long logical) {
        return (PlanningQueryService.Explanation) queries.explanation(s.owner(), s.plan(), revision, logical).body();
    }

    private record AllocationFixture(long logical, Instant start, Instant end) {}

    private AllocationFixture firstAllocation(long revision) {
        em.flush();
        return jdbc.queryForObject("SELECT logical_session_id,start_at,end_at FROM plan_session "
                + "WHERE revision_id=? ORDER BY start_at,id LIMIT 1",
                (rs, index) -> new AllocationFixture(rs.getLong(1),
                        rs.getTimestamp(2).toInstant(), rs.getTimestamp(3).toInstant()), revision);
    }

    private static String match(long revision) {
        return "\"" + revision + "\"";
    }
}
