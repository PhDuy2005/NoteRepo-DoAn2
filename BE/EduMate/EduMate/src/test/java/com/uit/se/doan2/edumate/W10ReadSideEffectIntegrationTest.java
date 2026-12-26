package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.InetSocketAddress;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.provider.MultiAgentPlanningStrategy;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.provider.SingleAgentPlanningStrategy;
import com.uit.se.doan2.edumate.planning.provider.WorkflowPlanningStrategy;
import com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository;

/** Opt-in: uses the MySQL server general log, so the entire server must be isolated. */
@SpringBootTest(
    properties = {"edumate.planning.worker-enabled=false", "edumate.planning.trace.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
@EnabledIfEnvironmentVariable(named = "W10_READ_AUDIT", matches = "true")
class W10ReadSideEffectIntegrationTest {
    private static final String DATA = "data";

  private static final String AUTH = "Authorization";
  private static final String REVISION = "/api/v1/plans/%d/revisions/%d";
  private static final String EXPLANATION = REVISION + "/sessions/%d/explanation";
  private static final String INSERT = "INSERT INTO ";
  private static final String PASSWORD = UUID.randomUUID().toString();
  private static final byte[] JWT = new byte[32];
  private static final AtomicInteger OUTBOUND = new AtomicInteger();
  private static HttpServer providerWitness;

  static {
    new SecureRandom().nextBytes(JWT);
  }

  @Autowired private MockMvc mvc;
  @Autowired private ObjectMapper mapper;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private Environment environment;
  @MockitoSpyBean private PlanningProvider provider;
  @MockitoSpyBean private WorkflowPlanningStrategy workflow;
  @MockitoSpyBean private SingleAgentPlanningStrategy single;
  @MockitoSpyBean private MultiAgentPlanningStrategy multi;
  @MockitoSpyBean private WeeklyStudyPlanRepository plans;

  private int explanationRequests;
  private int revisionRequests;
  private int negativeRequests;
  private int writes;
  private long lastSelectCount;

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    E30ReadSideProbe.verifyDeclaredServer();
    try {
      providerWitness = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      providerWitness.createContext("/", exchange -> {
        OUTBOUND.incrementAndGet();
        exchange.sendResponseHeaders(400, -1);
        exchange.close();
      });
      providerWitness.start();
    } catch (java.io.IOException failure) {
      throw new IllegalStateException("Cannot start provider witness", failure);
    }
    registry.add("edumate.planning.provider", () -> "openai");
    registry.add("edumate.planning.endpoint",
        () -> "http://127.0.0.1:" + providerWitness.getAddress().getPort());
    registry.add("edumate.planning.model", () -> "w10-fixture");
    registry.add("edumate.planning.api-key", () -> "fixture");
    registry.add("edumate.planning.max-repairs", () -> 0);
    registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(JWT));
    registry.add("BOOTSTRAP_ADMIN_USERNAME", () -> "w10_audit_disabled");
    registry.add("BOOTSTRAP_ADMIN_PASSWORD", () -> PASSWORD);
  }

  @AfterAll
  static void stopProviderWitness() {
    if (providerWitness != null) {
      providerWitness.stop(0);
    }
  }

  @BeforeEach
  void verifyDatasource() throws Exception {
    E30ReadSideProbe.verifyIsolatedServer(jdbc, environment);
  }

  private String account(String name, boolean profile) throws Exception {
    var credentials =
        mapper.writeValueAsString(
            Map.of("username", name, "password", PASSWORD, "confirmPassword", PASSWORD));
    mvc.perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(credentials))
        .andExpect(status().isCreated());
    var login =
        mvc.perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        mapper.writeValueAsString(Map.of("username", name, "password", PASSWORD))))
            .andExpect(status().isOk())
            .andReturn();
    String token =
        "Bearer "
            + mapper
                .readTree(login.getResponse().getContentAsString())
                .path(DATA)
                .path("accessToken")
                .asText();
    if (profile) {
      mvc.perform(
              post("/api/v1/profile")
                  .header(AUTH, token)
                  .header("Idempotency-Key", "profile")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"fullName\":\"Simulated Learner\"}"))
          .andExpect(status().isCreated());
    }
    return token;
  }

  private long id(String sql, Object... args) {
    return jdbc.queryForObject(sql, Long.class, args);
  }

  private void verifyRecorder(long ownerId) throws Exception {
    E30ReadSideProbe.verifyIsolatedServer(jdbc, environment);
    var counts = E30ReadSideProbe.capture(jdbc, environment, () -> jdbc.update(
        "UPDATE student_profile SET input_version=input_version WHERE user_id=?", ownerId));
    System.out.printf("W10_READ_CONTROL type=jdbc_write sql_writes=%d%n", counts.writes());
    assertThat(counts.writes())
        .as("recorder must detect an intentional JDBC write outside the request corpus")
        .isPositive();
  }

  private void verifyOutboundControl() {
    var week = LocalDate.of(2026, 12, 14);
    var snapshot = new PlanningSnapshot(1, week, week.atStartOfDay(), ZoneOffset.UTC,
        "v1", 180, 60, "ANY", List.of(),
        List.of(new PlanningSnapshot.TaskDemand(1, 1, week.plusDays(1).atStartOfDay(), 1, 60, 0)),
        List.of());
    int before = OUTBOUND.get();
    assertThatThrownBy(() -> provider.generate(snapshot, Instant.now().plusSeconds(5)))
        .isInstanceOf(IllegalStateException.class);
    int calls = OUTBOUND.get() - before;
    System.out.printf("W10_READ_CONTROL type=provider_loopback requests=%d%n", calls);
    assertThat(calls).as("configured provider must reach the loopback witness").isPositive();
  }

  /**
   * Capture server-side Query/Execute entries for the full synchronous filter/controller request.
   */
  private MvcResult measured(
      MockHttpServletRequestBuilder request, int expected, boolean explanation, boolean negative)
      throws Exception {
    E30ReadSideProbe.verifyIsolatedServer(jdbc, environment);
    clearInvocations(provider, workflow, single, multi);
    int outboundBefore = OUTBOUND.get();
    var beforeTables = E30ReadSideProbe.databaseFingerprint(jdbc);
    MvcResult[] resultHolder = new MvcResult[1];
    var counts = E30ReadSideProbe.capture(jdbc, environment,
        () -> resultHolder[0] = mvc.perform(request).andReturn());
    MvcResult result = resultHolder[0];
    var afterTables = E30ReadSideProbe.databaseFingerprint(jdbc);
    long observed = counts.writes();
    int outboundRequests = OUTBOUND.get() - outboundBefore;
    long providerCalls = mockingDetails(provider).getInvocations().size();
    long strategyCalls = 0;
    for (Object spy : List.of(workflow, single, multi)) {
      strategyCalls += mockingDetails(spy).getInvocations().size();
    }
    var evidence = new java.util.LinkedHashMap<String, Object>();
    evidence.put("endpoint", explanation ? "EXPLANATION" : "REVISION");
    evidence.put("sample", "MAIN");
    evidence.put("providerInteractions", providerCalls);
    evidence.put("strategyInteractions", strategyCalls);
    evidence.put("outboundRequests", outboundRequests);
    evidence.put("sqlWrites", observed);
    evidence.put("entityWrites", null); // This fixture does not collect Hibernate statistics.
    evidence.put("dbChanged", !afterTables.equals(beforeTables));
    if (negative) {
      String body = result.getResponse().getContentAsString();
      evidence.put("statusMismatch", result.getResponse().getStatus() != expected);
      evidence.put("leak", detectLeak(body));
    }
    E30SideEffectEvidence.record(evidence);
    assertThat(afterTables).as("Committed database fingerprint across request").isEqualTo(beforeTables);
    assertThat(result.getResponse().getStatus()).isEqualTo(expected);
    System.out.printf("W10_READ endpoint=%s http=%d sql_writes=%d loopback_requests=%d%n",
        explanation ? "EXPLANATION" : "REVISION", result.getResponse().getStatus(), observed,
        outboundRequests);
    lastSelectCount = counts.selects();
    writes += Math.toIntExact(observed);
    if (explanation) {
      explanationRequests++;
    } else {
      revisionRequests++;
    }
    if (negative) {
      negativeRequests++;
      String body = result.getResponse().getContentAsString();
      assertThat(mapper.readTree(body).path(DATA).isNull()).isTrue();
      assertThat(body).doesNotContain("untrusted fixture", "DEADLINE_DISTANCE");
    }
    assertThat(observed).as("SQL writes across the request including filters").isZero();
    assertThat(outboundRequests).as("Requests to configured loopback provider").isZero();
    verifyNoInteractions(provider, workflow, single, multi);
    return result;
  }

  private Boolean detectLeak(String body) {
    if (body.contains("untrusted fixture") || body.contains("DEADLINE_DISTANCE")) {
      return true;
    }
    try {
      var parsed = mapper.readTree(body);
      if (parsed != null && parsed.has(DATA)) {
        return !parsed.path(DATA).isNull();
      }
    } catch (RuntimeException ignored) {
      // Unknown response content must not suppress independent side-effect observations.
    }
    return null;
  }

  private Map<String, Object> comparison(MvcResult actual, MvcResult missing, boolean explanation)
      throws Exception {
    String actualBody = actual.getResponse().getContentAsString();
    String missingBody = missing.getResponse().getContentAsString();
    String requestId = "\"requestId\":\"[^\"]*\"";
    var actualJson = mapper.readTree(actualBody);
    var missingJson = mapper.readTree(missingBody);
    var evidence = new java.util.LinkedHashMap<String, Object>();
    evidence.put("endpoint", explanation ? "EXPLANATION" : "REVISION");
    evidence.put("sample", "MAIN");
    evidence.put("kind", "EXISTENCE_COMPARISON");
    evidence.put("statusMismatch", actual.getResponse().getStatus() != missing.getResponse().getStatus());
    evidence.put("codeMismatch", !actualJson.path("error").path("code").asText()
        .equals(missingJson.path("error").path("code").asText()));
    evidence.put("bodyMismatch", !actualBody.replaceAll(requestId, "\"requestId\":\"<request>\"")
        .equals(missingBody.replaceAll(requestId, "\"requestId\":\"<request>\"")));
    return evidence;
  }

  private void compareMissing(MvcResult actual, MvcResult missing, boolean explanation)
      throws Exception {
    var evidence = comparison(actual, missing, explanation);
    E30SideEffectEvidence.record(evidence);
    assertThat(evidence).containsEntry("statusMismatch", false)
        .containsEntry("codeMismatch", false).containsEntry("bodyMismatch", false);
  }

  @Test
  void bothReadsDoNotWriteOrInvokePlanningProvidersAcrossScopes() throws Exception {
    String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    String ownerName = "audit_a_" + suffix;
    String otherName = "audit_b_" + suffix;
    String owner = account(ownerName, true);
    String other = account(otherName, true);
    String noProfile = account("audit_c_" + suffix, false);
    String adminName = "audit_d_" + suffix;
    String admin = account(adminName, true);
    long ownerId = id("SELECT id FROM app_user WHERE username=?", ownerName);
    long adminId = id("SELECT id FROM app_user WHERE username=?", adminName);
    jdbc.update("DELETE FROM user_role WHERE user_id=?", adminId);
    jdbc.update(
        "INSERT INTO user_role(user_id,role_id) SELECT ?,id FROM app_role WHERE code='ADMIN'",
        adminId);
    jdbc.update(
        INSERT
            + "weekly_study_plan(owner_id,week_start,created_at,updated_at) "
            + "VALUES (?,'2026-12-14',NOW(),NOW())",
        ownerId);
    long plan = id("SELECT id FROM weekly_study_plan WHERE owner_id=?", ownerId);
    jdbc.update(
        INSERT
            + "weekly_study_plan(owner_id,week_start,created_at,updated_at) "
            + "VALUES (?,'2026-12-21',NOW(),NOW())",
        ownerId);
    long otherPlan =
        id(
            "SELECT id FROM weekly_study_plan WHERE owner_id=? AND week_start='2026-12-21'",
            ownerId);
    jdbc.update(
        INSERT
            + "plan_revision(owner_id,plan_id,revision_no,state,source,input_version,"
            + "cutoff_at,created_at,rules_version,zone_id)"
            + " VALUES (?,?,1,'DRAFT','GENERATE',0,NOW(),NOW(),'v1','UTC')",
        ownerId,
        plan);
    long revision = id("SELECT id FROM plan_revision WHERE plan_id=?", plan);
    jdbc.update("UPDATE weekly_study_plan SET draft_revision_id=? WHERE id=?", revision, plan);
    jdbc.update(INSERT + "course(owner_id,name,color) VALUES (?,'Simulated','#4765BC')", ownerId);
    long course = id("SELECT id FROM course WHERE owner_id=?", ownerId);
    jdbc.update(
        INSERT
            + "academic_task(owner_id,course_id,title,type,deadline_at,estimated_minutes,"
            + "remaining_minutes,importance_tenths)"
            + " VALUES (?,?,'Simulated','OTHER','2099-01-01',60,60,10)",
        ownerId,
        course);
    long task = id("SELECT id FROM academic_task WHERE owner_id=?", ownerId);
    jdbc.update(
        INSERT + "study_session(owner_id,plan_id,created_at) VALUES (?,?,NOW())", ownerId, plan);
    long logical = id("SELECT id FROM study_session WHERE plan_id=?", plan);
    String facts =
        "{\"code\":\"AVAILABLE_BEFORE_DEADLINE\",\"durationMinutes\":60,"
            + "\"deadlineAt\":\"2026-12-14T15:00:00Z\",\"minutesBeforeDeadline\":120,"
            + "\"preferredPeriodMatched\":false,\"text\":\"untrusted fixture\"}";
    jdbc.update(
        INSERT
            + "plan_session(owner_id,plan_id,revision_id,logical_session_id,task_id,start_at,"
            + "end_at,pinned,source,reason_facts,created_at)"
            + " VALUES (?,?,?,?,?,'2026-12-14 12:00:00','2026-12-14"
            + " 13:00:00',false,'RULE_BASED',?,NOW())",
        ownerId,
        plan,
        revision,
        logical,
        task,
        facts);
    jdbc.update(
        INSERT + "study_session(owner_id,plan_id,created_at) VALUES (?,?,NOW())", ownerId, plan);
    long missingFacts = id("SELECT MAX(id) FROM study_session WHERE plan_id=?", plan);
    jdbc.update(
        INSERT
            + "plan_session(owner_id,plan_id,revision_id,logical_session_id,task_id,start_at,"
            + "end_at,pinned,source,reason_facts,created_at)"
            + " VALUES (?,?,?,?,?,'2026-12-14 14:00:00','2026-12-14"
            + " 15:00:00',false,'RULE_BASED',NULL,NOW())",
        ownerId,
        plan,
        revision,
        missingFacts,
        task);
    verifyRecorder(ownerId);
    verifyOutboundControl();
    String explain = EXPLANATION.formatted(plan, revision, logical);
    String rev = REVISION.formatted(plan, revision);
    var grounded = measured(get(explain).header(AUTH, owner), 200, true, false);
    assertThat(
            mapper
                .readTree(grounded.getResponse().getContentAsString())
                .path(DATA)
                .path("status")
                .asText())
        .isEqualTo("GROUNDED");
    var insufficient =
        measured(
            get(EXPLANATION.formatted(plan, revision, missingFacts)).header(AUTH, owner),
            200,
            true,
            false);
    assertThat(
            mapper
                .readTree(insufficient.getResponse().getContentAsString())
                .path(DATA)
                .path("status")
                .asText())
        .isEqualTo("INSUFFICIENT_EVIDENCE");
    measured(get(explain).header(AUTH, owner), 200, true, false);
    var twoRows = measured(get(rev).header(AUTH, owner), 200, false, false);
    assertThat(mapper.readTree(twoRows.getResponse().getContentAsString()).path(DATA).path("sessions").size())
        .isEqualTo(2);
    measured(get(rev).header(AUTH, owner), 200, false, false);
    long twoRowSelects = lastSelectCount;
    assertThat(twoRowSelects).isPositive();
    for (String token : new String[] {"", other, noProfile, admin, owner}) {
      int expected = token.isEmpty() ? 401 : token.equals(admin) ? 403 : 404;
      String existingExplain = token.equals(owner)
          ? EXPLANATION.formatted(otherPlan, revision, logical) : explain;
      String existingRevision = token.equals(owner)
          ? REVISION.formatted(otherPlan, revision) : rev;
      var existingE = get(existingExplain);
      var missingE = get(EXPLANATION.formatted(Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE));
      var existingR = get(existingRevision);
      var missingR = get(REVISION.formatted(Long.MAX_VALUE, Long.MAX_VALUE));
      if (!token.isEmpty()) {
        existingE.header(AUTH, token);
        missingE.header(AUTH, token);
        existingR.header(AUTH, token);
        missingR.header(AUTH, token);
      }
      var actualE = measured(existingE, expected, true, true);
      var absentE = measured(missingE, expected, true, true);
      compareMissing(actualE, absentE, true);
      var actualR = measured(existingR, expected, false, true);
      var absentR = measured(missingR, expected, false, true);
      compareMissing(actualR, absentR, false);
    }
    measured(get(EXPLANATION.formatted(plan, revision, 0)).header(AUTH, owner), 400, true, false);
    measured(get(REVISION.formatted(plan, Long.MAX_VALUE)).header(AUTH, owner), 404, false, false);
    measured(
        get(EXPLANATION.formatted(plan, revision, Long.MAX_VALUE)).header(AUTH, owner),
        404,
        true,
        false);
    for (int i = 0; i < 8; i++) {
      jdbc.update(
          INSERT + "study_session(owner_id,plan_id,created_at) VALUES (?,?,NOW())", ownerId, plan);
      long extraLogical = id("SELECT MAX(id) FROM study_session WHERE plan_id=?", plan);
      jdbc.update(
          INSERT
              + "plan_session(owner_id,plan_id,revision_id,logical_session_id,task_id,start_at,"
              + "end_at,pinned,source,reason_facts,created_at) VALUES (?,?,?,?,?,"
              + "'2026-12-14 12:00:00','2026-12-14 13:00:00',false,'RULE_BASED',?,NOW())",
          ownerId, plan, revision, extraLogical, task, facts);
    }
    var tenRows = measured(get(rev).header(AUTH, owner), 200, false, false);
    long tenRowSelects = lastSelectCount;
    assertThat(mapper.readTree(tenRows.getResponse().getContentAsString()).path(DATA).path("sessions").size())
        .isEqualTo(10);
    E30SummaryEvidence.record("selects", java.util.List.of(twoRowSelects, tenRowSelects));
    assertThat(tenRowSelects).as("revision reads must not grow with the number of sessions")
        .isEqualTo(twoRowSelects);
    doThrow(new IllegalStateException("synthetic storage failure"))
        .when(plans)
        .findByOwnerIdAndId(ownerId, plan);
    measured(get(explain).header(AUTH, owner), 500, true, false);
    measured(get(rev).header(AUTH, owner), 500, false, false);
    assertThat(explanationRequests).isEqualTo(16);
    assertThat(revisionRequests).isEqualTo(15);
    assertThat(negativeRequests).isEqualTo(20);
    assertThat(writes).isZero();
    System.out.printf(
        "W10 T06 explanation=%d revision=%d security-negative=%d writes=%d provider=0 "
            + "T09-selects-2=%d T09-selects-10=%d%n",
        explanationRequests, revisionRequests, negativeRequests, writes, twoRowSelects, tenRowSelects);
  }
}
