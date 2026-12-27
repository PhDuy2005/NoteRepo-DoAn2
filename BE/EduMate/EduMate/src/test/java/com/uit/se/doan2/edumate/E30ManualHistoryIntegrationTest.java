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
    private static final String BASE_DEADLINE_SQL = "2026-12-26 10:00:00";
    private static final String DEADLINE_FIELD = "deadlineAt";
    private static final String BASE_DEADLINE = "2026-12-26T10:00:00Z";
    private static final String MINUTES_FIELD = "minutesBeforeDeadline";
    private static final String SOURCE_FIELD = "source";
    private static final String ADD_STEP = "add";
    private static final String MANUAL = "MANUAL";
    private static final String ORIGIN_FIELD = "originRevisionId";
    private static final String ORIGIN = "origin";
    private static final String END_FIELD = "endAt";
    private static final String BASE_NOW = "2026-12-16T10:00:00Z";
    private static final String COURSE_QUERY = "select id from course where owner_id=?";
    private static final String LOGICAL_FIELD = "logical_session_id";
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
        Instant now = Instant.parse(BASE_NOW);
        long owner = seedOwner(now, BASE_DEADLINE_SQL);
        return generateBase(owner);
    }

    private long seedOwner(Instant now, String deadline) {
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
                deadline);
        return owner;
    }

    private Setup generateBase(long owner) {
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
                CODE_FIELD, "DEADLINE_DISTANCE", END_FIELD, "2026-12-20T14:30:00Z",
                DEADLINE_FIELD, BASE_DEADLINE, MINUTES_FIELD, 8370L));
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
        assertThat(facts).contains("Asia/Ho_Chi_Minh", BASE_DEADLINE, "8370");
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
        long course = jdbc.queryForObject(COURSE_QUERY, Long.class, s.owner());
        long firstTask = addManualTask(s.owner(), course, "First simulated task", BASE_DEADLINE_SQL);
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
        long logical = ((Number) original.get(LOGICAL_FIELD)).longValue();
        String facts = (String) original.get(REASON_FACTS);
        var originalFacts = mapper.readTree(facts);
        assertThat(original.get(SOURCE_FIELD)).isEqualTo(MANUAL);
        assertThat(originalFacts.path("decisionType").asString()).isEqualTo("MANUAL_ADD");
        assertThat(originalFacts.path(ORIGIN_FIELD).asLong()).isEqualTo(added.revisionId());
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
        assertThat(((Number) copy.get(LOGICAL_FIELD)).longValue()).isEqualTo(logical);
        assertThat(copy.get(SOURCE_FIELD)).isEqualTo(MANUAL);
        assertThat(copy.get(REASON_FACTS)).isEqualTo(facts);
        assertThat(copy.get("explanation_origin_revision_id")).isNull();
        assertThat(mapper.readTree((String) copy.get(REASON_FACTS))
                .path(ORIGIN_FIELD).asLong()).isEqualTo(added.revisionId());
        var kept = explanation(s, patched.revisionId(), logical);
        assertThat(kept.status()).isEqualTo(before.status());
        assertThat(kept.text()).isEqualTo(before.text());
        assertThat(kept.factors()).isEqualTo(before.factors());

        var replaced = manual.edit(s.owner(), s.plan(), patched.revisionId(), logical, match(patched.revisionId()),
                "e30-manual-replace-task", Action.EDIT, new Input(secondTask, null, null, null, null, null));
        em.flush();
        em.clear();
        var replacement = manualRow(replaced.revisionId(), secondTask);
        long newLogical = ((Number) replacement.get(LOGICAL_FIELD)).longValue();
        assertThat(newLogical).isNotEqualTo(logical);
        assertThat(replacement.get(SOURCE_FIELD)).isEqualTo(MANUAL);
        assertThat(replacement.get("start_at")).isEqualTo(original.get("start_at"));
        assertThat(replacement.get("end_at")).isEqualTo(original.get("end_at"));
        var newFacts = mapper.readTree((String) replacement.get(REASON_FACTS));
        assertThat(newFacts.path("decisionType").asString()).isEqualTo("MANUAL_REPLACE");
        assertThat(newFacts.path("taskId").asLong()).isEqualTo(secondTask);
        assertThat(newFacts.path("logicalSessionId").asLong()).isEqualTo(newLogical);
        assertThat(newFacts.path(ORIGIN_FIELD).asLong()).isEqualTo(replaced.revisionId());
        assertThat(newFacts.path(DEADLINE_FIELD).asString()).isEqualTo("2026-12-27T10:00:00Z");
        assertThat(newFacts.path(MINUTES_FIELD).asLong()).isEqualTo(9810);
        var after = explanation(s, replaced.revisionId(), newLogical);
        assertThat(after.status()).isEqualTo(GROUNDED);
        assertThat(after.text()).contains("9810").contains("Bạn đã đổi nhiệm vụ");
        assertThat(after.factors()).containsExactly(java.util.Map.of(CODE_FIELD, "DEADLINE_DISTANCE",
                END_FIELD, "2026-12-20T14:30:00Z", DEADLINE_FIELD, "2026-12-27T10:00:00Z",
                MINUTES_FIELD, 9810L), java.util.Map.of(CODE_FIELD, "PREFERRED_START",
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
        manualRead(corpus, s, ADD_STEP, added, logical, addText, BASE_DEADLINE, 8370, false);
        manualRead(corpus, s, "patch", patched, logical, addText, BASE_DEADLINE, 8370, false);
        manualRead(corpus, s, "replace", replaced, replacementLogical, replaceText,
                "2026-12-27T10:00:00Z", 9810, true);
        corpus.pair(ADD_STEP, "patch", factsEqual);
        corpus.observeSummary(queries, ADD_STEP);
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
                && "2026-12-20T14:30:00Z".equals(factors.get(0).path(END_FIELD).asString())
                && deadline.equals(factors.get(0).path(DEADLINE_FIELD).asString())
                && factors.get(0).path(MINUTES_FIELD).asLong() == minutes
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

    private static final String NY = "America/New_York";
    private static final String TASK_QUERY = "select id from academic_task where owner_id=?";
    private static final String PROFILE_VERSION = "select input_version from student_profile where user_id=?";

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
        "GENERATE,EARLY,930", "GENERATE,LATE,990",
        "REPLAN,EARLY,810", "REPLAN,LATE,870",
        "MANUAL,EARLY,690", "MANUAL,LATE,750"
    })
    void overlapHistory(String mode, String offset, int minutes) throws Exception {
        var corpus = E30Corpus.open("F08-" + mode + "-" + offset);
        String deadline = offset.equals("EARLY") ? "2026-11-01T05:30:00Z" : "2026-11-01T06:30:00Z";
        long owner = seedOwner(Instant.parse("2026-10-26T13:00:00Z"), deadline.replace('T', ' ').substring(0, 19));
        jdbc.update("update student_profile set zone_id=?,preferred_period='EVENING' where user_id=?", NY, owner);
        long task = jdbc.queryForObject(TASK_QUERY, Long.class, owner);
        jdbc.update("update academic_task set estimated_minutes=60,remaining_minutes=60 where id=?", task);
        var s = publishOverlap(owner, task, deadline, "GENERATE", 9);
        if ("REPLAN".equals(mode)) {
            s = publishOverlap(owner, task, deadline, mode, 11);
        }
        String source = MANUAL.equals(mode) ? mode : RULE_BASED;
        Instant end = Instant.parse(switch (mode) {
            case "GENERATE" -> "2026-10-31T14:00:00Z";
            case "REPLAN" -> "2026-10-31T16:00:00Z";
            default -> "2026-10-31T18:00:00Z";
        });
        long logical = firstAllocation(s.revision()).logical();
        var input = new Input(task, end.minusSeconds(3600), end, false, null, null);
        if (MANUAL.equals(mode)) {
            s = editSession(s, logical, "move", input);
        }
        var original = manualRow(s.revision(), task);
        var facts = mapper.readTree((String) original.get(REASON_FACTS));
        assertThat(facts.path("schemaVersion").asInt()).isOne();
        assertThat(facts.path("decisionType").asString()).isEqualTo(
                MANUAL.equals(mode) ? "MANUAL_RESCHEDULE" : mode);
        assertThat(facts.path(ORIGIN_FIELD).asLong()).isEqualTo(s.revision());
        assertThat(facts.path("zoneId").asString()).isEqualTo(NY);
        assertThat(facts.path(DEADLINE_FIELD).asString()).isEqualTo(deadline);
        assertThat(facts.path(MINUTES_FIELD).asLong()).isEqualTo(minutes);
        assertThat(original.get(SOURCE_FIELD)).isEqualTo(source);
        String prefix = MANUAL.equals(mode)
                ? "Bạn đã đổi giờ học của phiên này. Theo thông tin được ghi trong lịch đã lưu, phiên học kết thúc "
                : "Theo dữ liệu đã được ghi lại khi xếp lịch, phiên học này kéo dài 60 phút và kết thúc ";
        String text = prefix + "trước hạn nộp " + minutes + " phút.";
        var oracle = new DecisionOracle(text, end, deadline, minutes);
        readDecision(corpus, ORIGIN, s, logical, oracle);
        jdbc.update("update academic_task set deadline_at='2026-11-03 12:00:00' where id=?", task);
        jdbc.update("update student_profile set zone_id='UTC',input_version=input_version+1 where user_id=?", owner);
        em.clear();
        var copy = editSession(s, logical, "copy", input);
        String zone = jdbc.queryForObject("select zone_id from plan_revision where id=?", String.class,
                copy.revision());
        assertThat(zone).isEqualTo("UTC");
        var saved = manualRow(copy.revision(), task);
        assertThat(saved).isEqualTo(original);
        readDecision(corpus, "copy", copy, logical, oracle);
        assertThat(explanation(s, s.revision(), logical).text()).isEqualTo(text);
        corpus.pair(ORIGIN, "copy", saved.equals(original));
        corpus.observeSummary(queries, "origin");
        corpus.save(mapper, java.util.Map.of(ORIGIN, facts, "copy", mapper.readTree((String) saved.get(REASON_FACTS)),
                "copyZone", zone, "currentDeadline", jdbc.queryForObject(
                        "select deadline_at from academic_task where id=?", java.sql.Timestamp.class, task)
                        .toInstant().toString()));

    }

    private Setup publishOverlap(long owner, long task, String deadline, String mode, int hour) {
        long run = runs.create(owner, LocalDate.of(2026, 10, 26), "dst-" + mode, mode).runId();
        // Separate command and worker persistence contexts inside the rollback fixture.
        em.flush();
        em.clear();
        var claim = worker.claim();
        em.clear();
        assertThat(claim.id()).isEqualTo(run);
        var capture = worker.capture(claim);
        assertThat(capture.inputs().originalDeadlines()).containsEntry(task, Instant.parse(deadline));
        var start = java.time.LocalDateTime.of(2026, 10, 31, hour, 0);
        var rows = java.util.List.of(new com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation(
                9001, task, start, start.plusHours(1), false, false));
        assertThat(PlanningEngine.validate(capture.inputs().snapshot(), rows).valid()).isTrue();
        worker.publish(claim, capture, new PlanningProvider.Result(rows, RULE_BASED));
        em.flush();
        em.clear();
        long revision = runs.get(owner, run).revisionId();
        long plan = jdbc.queryForObject("select id from weekly_study_plan where owner_id=?", Long.class, owner);
        long version = jdbc.queryForObject(PROFILE_VERSION, Long.class, owner);
        commands.apply(owner, plan, revision, "\"input-" + version + "\"", "apply-" + mode);
        em.flush();
        em.clear();
        return new Setup(owner, plan, revision);
    }

    private Setup editSession(Setup s, long logical, String key, Input input) {
        var result = manual.edit(s.owner(), s.plan(), s.revision(), logical, match(s.revision()),
                key, Action.EDIT, input);
        em.flush();
        em.clear();
        return new Setup(s.owner(), s.plan(), result.revisionId());
    }

    private record DecisionOracle(String text, Instant end, String deadline, long minutes) { }

    private void readDecision(E30Corpus corpus, String slot, Setup s, long logical, DecisionOracle oracle)
            throws Exception {
        var principal = new com.uit.se.doan2.edumate.security.CurrentUser(s.owner(), "simulated", 0);
        var auth = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                .authentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        principal, null, java.util.List.of(new org.springframework.security.core.authority
                                .SimpleGrantedAuthority("ROLE_USER"))));
        var response = readProbe.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/v1/plans/{plan}/revisions/{revision}/sessions/{logical}/explanation",
                        s.plan(), s.revision(), logical).with(auth), 200, E30ReadSideProbe.Endpoint.EXPLANATION);
        var data = mapper.readTree(response.getResponse().getContentAsString()).path("data");
        var factors = data.path("factors");
        assertThat(data.path("planId").asLong()).isEqualTo(s.plan());
        assertThat(data.path("revisionId").asLong()).isEqualTo(s.revision());
        assertThat(data.path("logicalSessionId").asLong()).isEqualTo(logical);
        assertThat(data.path("status").asString()).isEqualTo(GROUNDED);
        var expected = mapper.readTree(mapper.writeValueAsString(java.util.List.of(java.util.Map.of(
                CODE_FIELD, "DEADLINE_DISTANCE", END_FIELD, oracle.end().toString(),
                DEADLINE_FIELD, oracle.deadline(), MINUTES_FIELD, oracle.minutes()))));
        boolean valid = factors.equals(expected);
        assertThat(factors).isEqualTo(expected);
        String actual = data.path("text").asString();
        assertThat(actual).isEqualTo(oracle.text());
        corpus.read(slot, new E30Corpus.Binding(s.owner(), s.plan(), s.revision(), logical),
                data.path("status").asString(), actual, factors.toString(), oracle.text(), valid,
                java.util.List.of(new E30Corpus.Clause("decision", "fixture action and duration",
                        actual.equals(oracle.text())), new E30Corpus.Clause("deadline", "fixed UTC inputs", valid)));
    }

    @Autowired com.uit.se.doan2.edumate.availability.service.AvailabilityService availability;

    private static final String DECISION_START = "2026-12-18T13:00:00Z";
    private static final String DECISION_END = "2026-12-18T14:00:00Z";
    private static final String AUDITS = "select count(*) from manual_override_audit where owner_id=?";

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"AI", RULE_BASED, MANUAL})
    void sourceAndOverride(String source) throws Exception {
        var corpus = E30Corpus.open("T03-" + source);
        long owner = seedOwner(Instant.parse(BASE_NOW), BASE_DEADLINE_SQL);
        jdbc.update("update student_profile set zone_id='UTC',preferred_period='EVENING' where user_id=?", owner);
        long task = jdbc.queryForObject(TASK_QUERY, Long.class, owner);
        jdbc.update("update academic_task set estimated_minutes=60,remaining_minutes=60 where id=?", task);
        var s = publishSource(owner, task, source, true);
        long logical = firstAllocation(s.revision()).logical();
        var original = manualRow(s.revision(), task);
        assertThat(original.get(SOURCE_FIELD)).isEqualTo(source);
        var facts = mapper.readTree((String) original.get(REASON_FACTS));
        assertThat(facts.path(ORIGIN_FIELD).asLong()).isEqualTo(s.revision());
        assertThat(facts.path("preferredPeriod").asString()).isEqualTo("EVENING");
        String prefix = MANUAL.equals(source)
                ? "Bạn đã đổi giờ học của phiên này. Theo thông tin được ghi trong lịch đã lưu, phiên học kết thúc "
                : "Theo dữ liệu đã được ghi lại khi xếp lịch, phiên học này kéo dài 60 phút và kết thúc ";
        var oracle = new DecisionOracle(prefix + "trước hạn nộp 11280 phút.", Instant.parse(DECISION_END),
                BASE_DEADLINE, 11280);
        readDecision(corpus, ORIGIN, s, logical, oracle);
        jdbc.update("update academic_task set deadline_at='2026-12-25 10:00:00' where id=?", task);
        jdbc.update("update student_profile set preferred_period='MORNING',input_version=input_version+1 "
                + "where user_id=?", owner);
        em.clear();
        var same = editSession(s, logical, "same", new Input(task, Instant.parse(DECISION_START),
                Instant.parse(DECISION_END), false, null, null));
        long version = jdbc.queryForObject(PROFILE_VERSION, Long.class, owner);
        availability.mutate(owner, "POST", null, "\"input-" + version + "\"", "busy",
                java.util.Map.of("title", "Simulated", "kind", "ONE_OFF", "localDate", "2026-12-18",
                        "startMinute", 780, "endMinute", 840));
        em.flush();
        em.clear();
        String first = rejectedFingerprint(same, logical, true, null);
        assertThat(jdbc.queryForObject(AUDITS, Long.class, owner)).isZero();
        var pinned = editSession(same, logical, "pin", new Input(null, null, null, true, true, first));
        long pinId = confirmedAllocation(pinned, logical, true, first);
        String next = rejectedFingerprint(pinned, logical, false, first);
        assertThat(next).isNotEqualTo(first);
        assertThat(jdbc.queryForObject(AUDITS, Long.class, owner)).isOne();
        var unpinned = editSession(pinned, logical, "unpin", new Input(null, null, null, false, true, next));
        long unpinId = confirmedAllocation(unpinned, logical, false, next);
        assertThat(unpinId).isNotEqualTo(pinId);
        long course = jdbc.queryForObject(COURSE_QUERY, Long.class, owner);
        long otherTask = addManualTask(owner, course, "Simulated second task", BASE_DEADLINE_SQL);
        jdbc.update("update student_profile set input_version=input_version+1 where user_id=?", owner);
        em.clear();
        var added = manual.edit(owner, s.plan(), unpinned.revision(), null, match(unpinned.revision()), "other",
                Action.ADD, new Input(otherTask, Instant.parse("2026-12-19T13:00:00Z"),
                        Instant.parse("2026-12-19T14:00:00Z"), false, null, null));
        em.flush();
        em.clear();
        var other = new Setup(owner, s.plan(), added.revisionId());
        var applied = applyExact(other, logical, task, otherTask);
        var history = java.util.Map.of("same", same, "pin", pinned, "unpin", unpinned,
                "other", other, "apply", applied);
        for (var stage : history.entrySet()) {
            var copy = manualRow(stage.getValue().revision(), task);
            assertThat(copy).isEqualTo(original);
            readDecision(corpus, stage.getKey(), stage.getValue(), logical, oracle);
            corpus.pair(ORIGIN, stage.getKey(), copy.equals(original));
        }
        for (var revision : java.util.List.of(other, applied)) {
            var origins = jdbc.queryForList("select override_origin_allocation_id from plan_session "
                    + "where revision_id=? order by task_id", Long.class, revision.revision());
            assertThat(origins).containsExactly(unpinId, null);
        }
        assertThat(jdbc.queryForObject(AUDITS, Long.class, owner)).isEqualTo(2);
        assertThat(explanation(s, s.revision(), logical).text()).isEqualTo(oracle.text());
        var audits = jdbc.queryForList("select a.allocation_id,p.pinned,p.revision_id,p.logical_session_id "
                + "from manual_override_audit a join plan_session p on p.id=a.allocation_id "
                + "where a.owner_id=? order by a.id", owner);
        corpus.observeSummary(queries, "origin");
        corpus.save(mapper, java.util.Map.of("pin", pinId, "unpin", unpinId, ORIGIN, facts, "audits", audits));
    }

    private Setup publishSource(long owner, long task, String source, boolean apply) {
        runs.create(owner, LocalDate.of(2026, 12, 14), SOURCE_FIELD);
        var claim = worker.claim();
        var capture = worker.capture(claim);
        var start = java.time.LocalDateTime.of(2026, 12, 18, MANUAL.equals(source) ? 12 : 13, 0);
        var rows = java.util.List.of(new com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation(
                9100, task, start, start.plusHours(1), false, false));
        assertThat(PlanningEngine.validate(capture.inputs().snapshot(), rows).valid()).isTrue();
        worker.publish(claim, capture, new PlanningProvider.Result(rows, "AI".equals(source) ? source : RULE_BASED));
        em.flush();
        em.clear();
        long plan = jdbc.queryForObject("select id from weekly_study_plan where owner_id=?", Long.class, owner);
        long revision = jdbc.queryForObject(DRAFT_QUERY, Long.class, plan);
        if (!apply) {
            return new Setup(owner, plan, revision);
        }
        commands.apply(owner, plan, revision, INPUT_VERSION, "source-apply");
        em.flush();
        em.clear();
        var s = new Setup(owner, plan, revision);
        return MANUAL.equals(source) ? editSession(s, firstAllocation(revision).logical(), "move",
                new Input(task, Instant.parse(DECISION_START), Instant.parse(DECISION_END), false, null, null)) : s;
    }

    private String rejectedFingerprint(Setup s, long logical, boolean pin, String stale) {
        var failure = org.assertj.core.api.Assertions.catchThrowableOfType(
                com.uit.se.doan2.edumate.common.error.AppException.class, () -> editSession(s, logical,
                        "reject-" + pin, new Input(null, null, null, pin, stale != null, stale)));
        assertThat(failure.getCode()).isEqualTo("BUSY_CONFLICT");
        assertThat(jdbc.queryForObject(ACTIVE_QUERY, Long.class, s.plan())).isEqualTo(s.revision());
        return (String) failure.getDetails().get("confirmationFingerprint");
    }

    private long confirmedAllocation(Setup s, long logical, boolean pinned, String fingerprint) {
        var row = jdbc.queryForMap("select p.id,p.pinned,a.details_json from plan_session p "
                + "join manual_override_audit a on a.allocation_id=p.id and a.owner_id=p.owner_id "
                + "where p.revision_id=? and p.logical_session_id=? and p.override_origin_allocation_id is null",
                s.revision(), logical);
        assertThat(row.get("pinned")).isEqualTo(pinned);
        var detail = mapper.readTree((String) row.get("details_json"));
        assertThat(detail.path("revisionId").asLong()).isEqualTo(s.revision());
        assertThat(detail.path("confirmationFingerprint").asString()).isEqualTo(fingerprint);
        assertThat(detail.path("operation").asString()).isEqualTo("EDIT");
        var conflicts = detail.path("conflicts");
        assertThat(conflicts.size()).isOne();
        assertThat(conflicts.get(0).path("blockId").asLong()).isEqualTo(jdbc.queryForObject(
                "select id from busy_block where owner_id=?", Long.class, s.owner()));
        assertThat(conflicts.get(0).path("startAt").asString()).isEqualTo(DECISION_START);
        assertThat(conflicts.get(0).path(END_FIELD).asString()).isEqualTo(DECISION_END);
        return ((Number) row.get("id")).longValue();
    }

    private Setup applyExact(Setup s, long logical, long task, long other) {
        long run = runs.create(s.owner(), LocalDate.of(2026, 12, 14), "exact", "REPLAN").runId();
        em.flush();
        em.clear();
        var claim = worker.claim();
        em.clear();
        var capture = worker.capture(claim);
        var snapshot = capture.inputs().snapshot();
        assertThat(snapshot.exactBusyOverrides()).anySatisfy(a -> assertThat(a.id()).isEqualTo(logical));
        var start = java.time.LocalDateTime.of(2026, 12, 18, 13, 0);
        var rows = java.util.List.of(
                new com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation(
                        logical, task, start, start.plusHours(1), false, false),
                new com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation(
                        9200, other, start.plusDays(2), start.plusDays(2).plusHours(1), false, false));
        assertThat(PlanningEngine.validate(snapshot, rows).valid()).isTrue();
        worker.publish(claim, capture, new PlanningProvider.Result(rows, RULE_BASED));
        em.flush();
        em.clear();
        long revision = runs.get(s.owner(), run).revisionId();
        long version = jdbc.queryForObject(PROFILE_VERSION, Long.class, s.owner());
        commands.apply(s.owner(), s.plan(), revision, "\"input-" + version + "\"", "exact-apply");
        em.flush();
        em.clear();
        assertThat(jdbc.queryForObject(ACTIVE_QUERY, Long.class, s.plan())).isEqualTo(revision);
        return new Setup(s.owner(), s.plan(), revision);
    }

    @Test
    void draftAndHistoricalChanges() throws Exception {
        var corpus = E30Corpus.open("T03-EDITS");
        long owner = seedOwner(Instant.parse(BASE_NOW), BASE_DEADLINE_SQL);
        jdbc.update("update student_profile set zone_id='UTC',preferred_period='EVENING' where user_id=?", owner);
        long task = jdbc.queryForObject(TASK_QUERY, Long.class, owner);
        jdbc.update("update academic_task set estimated_minutes=60,remaining_minutes=60 where id=?", task);
        var draft = publishSource(owner, task, RULE_BASED, false);
        long logical = firstAllocation(draft.revision()).logical();
        var shortened = editSession(draft, logical, "shorten",
                new Input(null, null, Instant.parse("2026-12-18T13:30:00Z"), null, null, null));
        var moved = editSession(shortened, logical, "move", new Input(task, Instant.parse("2026-12-18T15:00:00Z"),
                Instant.parse("2026-12-18T15:30:00Z"), false, null, null));
        commands.apply(owner, draft.plan(), moved.revision(), INPUT_VERSION, "apply-move");
        em.flush();
        em.clear();
        var later = Instant.parse("2026-12-18T17:00:00Z");
        when(clock.instant()).thenReturn(later);
        when(clock.withZone(org.mockito.ArgumentMatchers.any())).thenReturn(Clock.fixed(later, ZoneOffset.UTC));
        var past = editSession(moved, logical, "past",
                new Input(null, null, Instant.parse("2026-12-18T16:00:00Z"), null, null, null));
        var future = editSession(past, logical, "future", new Input(task, Instant.parse("2026-12-19T13:00:00Z"),
                Instant.parse("2026-12-19T14:00:00Z"), false, null, null));
        long next = firstAllocation(future.revision()).logical();
        assertThat(next).isNotEqualTo(logical);
        checkReschedule(corpus, "shorten", shortened, logical, "2026-12-18T13:30:00Z", 11310);
        checkReschedule(corpus, "move", moved, logical, "2026-12-18T15:30:00Z", 11190);
        checkReschedule(corpus, "past", past, logical, "2026-12-18T16:00:00Z", 11160);
        checkReschedule(corpus, "future", future, next, "2026-12-19T14:00:00Z", 9840);
        corpus.observeSummary(queries, "shorten");
        corpus.save(mapper);
    }

    private void checkReschedule(E30Corpus corpus, String slot, Setup s, long logical, String end, int minutes)
            throws Exception {
        var row = jdbc.queryForMap("select source,reason_facts from plan_session where revision_id=? "
                + "and logical_session_id=?", s.revision(), logical);
        assertThat(row.get(SOURCE_FIELD)).isEqualTo(MANUAL);
        var facts = mapper.readTree((String) row.get(REASON_FACTS));
        assertThat(facts.path(ORIGIN_FIELD).asLong()).isEqualTo(s.revision());
        assertThat(facts.path("decisionType").asString()).isEqualTo("MANUAL_RESCHEDULE");
        String expected = "Bạn đã đổi giờ học của phiên này. Theo thông tin được ghi trong lịch đã lưu, "
                + "phiên học kết thúc trước hạn nộp " + minutes + " phút.";
        readDecision(corpus, slot, s, logical, new DecisionOracle(expected, Instant.parse(end),
                BASE_DEADLINE, minutes));
    }

    @Test
    void draftAddAndReplace() throws Exception {
        var corpus = E30Corpus.open("T03-DRAFT");
        long owner = seedOwner(Instant.parse(BASE_NOW), BASE_DEADLINE_SQL);
        jdbc.update("update student_profile set zone_id='UTC',preferred_period='EVENING' where user_id=?", owner);
        long task = jdbc.queryForObject(TASK_QUERY, Long.class, owner);
        long course = jdbc.queryForObject(COURSE_QUERY, Long.class, owner);
        long replacement = addManualTask(owner, course, "Draft replacement", "2026-12-27 10:00:00");
        var draft = generateBase(owner);
        // Free one hour on each task through the draft editor after a complete GENERATE.
        for (long id : java.util.List.of(task, replacement)) {
            long remove = jdbc.queryForObject("select max(logical_session_id) from plan_session "
                    + "where revision_id=? and task_id=?", Long.class, draft.revision(), id);
            var removed = manual.edit(owner, draft.plan(), draft.revision(), remove, match(draft.revision()),
                    "free-" + id, Action.REMOVE, null);
            em.flush();
            em.clear();
            draft = new Setup(owner, draft.plan(), removed.revisionId());
        }
        Instant start = Instant.parse("2026-12-19T13:00:00Z");
        Instant end = Instant.parse("2026-12-19T14:00:00Z");
        var result = manual.edit(owner, draft.plan(), draft.revision(), null, match(draft.revision()), "draft-add",
                Action.ADD, new Input(task, start, end, false, null, null));
        em.flush();
        em.clear();
        var added = new Setup(owner, draft.plan(), result.revisionId());
        long logical = jdbc.queryForObject("select logical_session_id from plan_session where revision_id=? "
                + "and start_at=?", Long.class, added.revision(), java.sql.Timestamp.from(start));
        var replaced = editSession(added, logical, "draft-replace",
                new Input(replacement, start, end, false, null, null));
        long next = ((Number) manualRow(replaced.revision(), replacement).get(LOGICAL_FIELD)).longValue();
        assertThat(next).isNotEqualTo(logical);
        commands.apply(owner, draft.plan(), replaced.revision(), INPUT_VERSION, "apply-replace");
        em.flush();
        em.clear();
        readDecision(corpus, ADD_STEP, added, logical, new DecisionOracle(
                "Bạn đã thêm phiên học này vào lịch. Theo thông tin được ghi trong lịch đã lưu, "
                        + "phiên học kết thúc trước hạn nộp 9840 phút.", end, BASE_DEADLINE, 9840));
        readDecision(corpus, "replace", replaced, next, new DecisionOracle(
                "Bạn đã đổi nhiệm vụ của phiên học này. Theo thông tin được ghi trong lịch đã lưu, "
                        + "phiên học kết thúc trước hạn nộp 11280 phút.", end, "2026-12-27T10:00:00Z", 11280));
        corpus.observeSummary(queries, ADD_STEP);
        corpus.save(mapper);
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
