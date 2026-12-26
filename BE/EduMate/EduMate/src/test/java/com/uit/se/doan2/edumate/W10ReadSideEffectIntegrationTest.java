package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.EntityManagerFactory;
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
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.course.domain.entity.Course;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.provider.MultiAgentPlanningStrategy;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.provider.SingleAgentPlanningStrategy;
import com.uit.se.doan2.edumate.planning.provider.WorkflowPlanningStrategy;
import com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository;
import com.uit.se.doan2.edumate.security.JwtProperties;
import com.uit.se.doan2.edumate.security.JwtTokenService;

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
  private static final E30ReadSideProbe.Witness WITNESS = new E30ReadSideProbe.Witness();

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

  @Autowired private EntityManagerFactory emf;
  @Autowired private JwtEncoder encoder;
  @Autowired private JwtProperties jwtProperties;
  private E30ReadSideProbe probe;
  private Map<String, String> principals;

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    WITNESS.register(registry);
    registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(JWT));
    registry.add("BOOTSTRAP_ADMIN_USERNAME", () -> "w10_audit_disabled");
    registry.add("BOOTSTRAP_ADMIN_PASSWORD", () -> PASSWORD);
  }

  @AfterAll
  static void stopProviderWitness() {
    WITNESS.stop();
  }

  @BeforeEach
  void verifyDatasource() throws Exception {
    E30ReadSideProbe.verifyIsolatedServer(jdbc, environment);
    probe = new E30ReadSideProbe(mvc, jdbc, environment, emf, true, WITNESS, provider, workflow, single, multi);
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

  private long seedTask(long ownerId) {
    jdbc.update(INSERT + "course(owner_id,name,color) VALUES (?,'Simulated','#4765BC')", ownerId);
    long course = id("SELECT id FROM course WHERE owner_id=?", ownerId);
    jdbc.update(
        INSERT
            + "academic_task(owner_id,course_id,title,type,deadline_at,estimated_minutes,"
            + "remaining_minutes,importance_tenths)"
            + " VALUES (?,?,'Simulated','OTHER','2099-01-01',60,60,10)",
        ownerId,
        course);
    return id("SELECT id FROM academic_task WHERE owner_id=?", ownerId);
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
    int before = WITNESS.calls.get();
    assertThatThrownBy(() -> provider.generate(snapshot, Instant.now().plusSeconds(5)))
        .isInstanceOf(IllegalStateException.class);
    int calls = WITNESS.calls.get() - before;
    System.out.printf("W10_READ_CONTROL type=provider_loopback requests=%d%n", calls);
    assertThat(calls).as("configured provider must reach the loopback witness").isPositive();
  }

  private void verifyOrmControl(long course) throws Exception {
    var stats = emf.unwrap(org.hibernate.SessionFactory.class).getStatistics();
    boolean enabled = stats.isStatisticsEnabled();
    try (var em = emf.createEntityManager()) {
      stats.setStatisticsEnabled(true);
      long before = stats.getEntityUpdateCount();
      probe.verifyWriteControl(() -> {
        em.getTransaction().begin();
        try {
          em.find(Course.class, course).update("Rollback", null, null, "#4765BC");
          em.flush();
        } finally {
          em.getTransaction().rollback();
        }
      });
      long updates = stats.getEntityUpdateCount() - before;
      System.out.printf("W10_READ_CONTROL type=orm_rollback entity_updates=%d%n", updates);
      assertThat(updates).isPositive();
    } finally {
      stats.setStatisticsEnabled(enabled);
    }
  }

  private MvcResult measured(String scenario, String path, String token, int expected, String code)
      throws Exception {
    var endpoint = path.endsWith("/explanation")
        ? E30ReadSideProbe.Endpoint.EXPLANATION : E30ReadSideProbe.Endpoint.REVISION;
    var request = get(path);
    if (!token.isEmpty()) {
      request.header(AUTH, token);
    }
    var result = probe.perform(request, expected, endpoint, E30ReadSideProbe.Sample.MAIN, (response, row) -> {
      row.put("scenario", scenario);
      row.put("principal", principals.get(token));
      row.put("path", response.getRequest().getRequestURI());
      String body = response.getResponse().getContentAsString();
      if (expected != 200) {
        row.put("leak", detectLeak(body));
        row.put("statusMismatch", response.getResponse().getStatus() != expected);
      }
      try {
        var json = mapper.readTree(body);
        row.put("code", json.path("error").path("code").asText(""));
        row.put("branch", json.path(DATA).path("status").asText(""));
        if (expected == 200 && endpoint == E30ReadSideProbe.Endpoint.REVISION && scenario.equals("HISTORY")) {
          row.put("allocationId", json.path(DATA).path("sessions").path(0).path("allocationId").asLong());
        }
      } catch (RuntimeException ignored) {
        // Keep independent counters even if the response cannot be decoded.
      }
    });
    var json = mapper.readTree(result.getResponse().getContentAsString());
    if (expected != 200) {
      assertThat(json.path("error").path("code").asText()).isEqualTo(code);
      assertThat(detectLeak(result.getResponse().getContentAsString())).isFalse();
    } else {
      assertThat(result.getResponse().getHeader("X-Input-Version")).isEqualTo("7");
      if (endpoint == E30ReadSideProbe.Endpoint.EXPLANATION) {
        assertThat(json.path(DATA).path("status").asText()).isEqualTo(code);
      } else {
        assertThat(json.path(DATA).path("inputVersion").asLong(-1)).isZero();
        boolean historical = scenario.equals("HISTORY");
        assertThat(json.path(DATA).path("state").asText()).isEqualTo(historical ? "SUPERSEDED" : "DRAFT");
        assertThat(json.path(DATA).path("stale").asBoolean()).isEqualTo(!historical);
      }
    }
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

  private void pair(String scenario, String path, String missingPath, String token, int expected, String code)
      throws Exception {
    var actual = measured(scenario, path, token, expected, code);
    var missing = measured(scenario + "_ABSENT", missingPath, token, expected, code);
    var evidence = comparison(actual, missing, path.endsWith("/explanation"));
    evidence.put("scenario", scenario);
    E30SideEffectEvidence.record(evidence);
    assertThat(evidence).containsEntry("statusMismatch", false)
        .containsEntry("codeMismatch", false).containsEntry("bodyMismatch", false);
  }

  private void binding(String path, String owner) throws Exception {
    String[] segments = path.split("/");
    for (int index : new int[] {4, 6, 8}) {
      if (index >= segments.length) {
        break;
      }
      String original = segments[index];
      for (String value : List.of("x", "9223372036854775808", "0", "-1")) {
        segments[index] = value;
        measured("BIND_" + index + "_" + value, String.join("/", segments), owner, 400, "VALIDATION_FAILED");
      }
      segments[index] = original;
    }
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
    String rolelessName = "audit_e_" + suffix;
    String roleless = account(rolelessName, true);
    jdbc.update("DELETE FROM user_role WHERE user_id=?", id("SELECT id FROM app_user WHERE username=?", rolelessName));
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
    long task = seedTask(ownerId);
    jdbc.update(
        INSERT + "study_session(owner_id,plan_id,created_at) VALUES (?,?,NOW())", ownerId, plan);
    long logical = id("SELECT id FROM study_session WHERE plan_id=?", plan);
    jdbc.update(INSERT + "study_session(owner_id,plan_id,created_at) VALUES (?,?,NOW())", ownerId, otherPlan);
    long foreignSession = id("SELECT id FROM study_session WHERE plan_id=?", otherPlan);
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
    jdbc.update("UPDATE student_profile SET input_version=7 WHERE user_id=?", ownerId);
    jdbc.update(INSERT + "plan_revision(owner_id,plan_id,revision_no,state,source,input_version,"
        + "cutoff_at,created_at,rules_version,zone_id) VALUES (?,?,2,'SUPERSEDED','GENERATE',0,NOW(),NOW(),'v1','UTC')",
        ownerId, plan);
    long history = id("SELECT id FROM plan_revision WHERE plan_id=? AND revision_no=2", plan);
    // Keep the allocation probe distinct from every logical ID used in the matrix.
    long allocation = id("SELECT GREATEST(MAX(id), ?) + 100 FROM plan_session", missingFacts);
    jdbc.update(INSERT + "plan_session(id,owner_id,plan_id,revision_id,logical_session_id,task_id,start_at,"
        + "end_at,pinned,source,created_at) SELECT ?,owner_id,plan_id,?,logical_session_id,task_id,start_at,"
        + "end_at,pinned,source,NOW() FROM plan_session WHERE revision_id=? AND logical_session_id=?",
        allocation, history, revision, logical);
    long otherId = id("SELECT id FROM app_user WHERE username=?", otherName);
    jdbc.update("UPDATE student_profile SET input_version=7 WHERE user_id=?", otherId);
    jdbc.update(INSERT + "weekly_study_plan(owner_id,week_start,created_at,updated_at) "
        + "VALUES (?,'2026-12-14',NOW(),NOW())", otherId);
    long bPlan = id("SELECT id FROM weekly_study_plan WHERE owner_id=?", otherId);
    jdbc.update(INSERT + "plan_revision(owner_id,plan_id,revision_no,state,source,input_version,"
        + "cutoff_at,created_at,rules_version,zone_id) VALUES (?,?,1,'DRAFT','GENERATE',0,NOW(),NOW(),'v1','UTC')",
        otherId, bPlan);
    long bRevision = id("SELECT id FROM plan_revision WHERE plan_id=?", bPlan);
    jdbc.update("UPDATE weekly_study_plan SET draft_revision_id=? WHERE id=?", bRevision, bPlan);
    jdbc.update(INSERT + "study_session(owner_id,plan_id,created_at) VALUES (?,?,NOW())", otherId, bPlan);
    long bSession = id("SELECT id FROM study_session WHERE plan_id=?", bPlan);
    jdbc.update(INSERT + "plan_session(owner_id,plan_id,revision_id,logical_session_id,task_id,start_at,"
        + "end_at,pinned,source,created_at) VALUES (?,?,?,?,?,'2026-12-14 12:00:00',"
        + "'2026-12-14 13:00:00',false,'RULE_BASED',NOW())",
        otherId, bPlan, bRevision, bSession, seedTask(otherId));
    verifyRecorder(ownerId);
    verifyOrmControl(id("SELECT id FROM course WHERE owner_id=?", ownerId));
    verifyOutboundControl();
    var past = java.time.Clock.fixed(Instant.now().minus(jwtProperties.accessTokenTtl()).minusSeconds(300),
        ZoneOffset.UTC);
    String expired = "Bearer " + new JwtTokenService(encoder, jwtProperties, past)
        .issue(ownerId, id("SELECT token_version FROM app_user WHERE id=?", ownerId));
    principals = Map.of(owner, "OWNER", other, "OTHER_OWNER", admin, "ADMIN", roleless, "ROLELESS",
        "", "ANONYMOUS", expired, "EXPIRED", noProfile, "NO_PROFILE");
    String explain = EXPLANATION.formatted(plan, revision, logical);
    String rev = REVISION.formatted(plan, revision);
    String insufficient = EXPLANATION.formatted(plan, revision, missingFacts);
    for (int i = 0; i < 2; i++) {
      measured("GROUNDED_" + i, explain, owner, 200, "GROUNDED");
      measured("INSUFFICIENT_" + i, insufficient, owner, 200, "INSUFFICIENT_EVIDENCE");
      var twoRows = measured("DRAFT_" + i, rev, owner, 200, "");
      assertThat(mapper.readTree(twoRows.getResponse().getContentAsString()).path(DATA).path("sessions").size())
          .isEqualTo(2);
    }
    long twoRowSelects = probe.lastSelects();
    assertThat(twoRowSelects).isPositive();
    measured("HISTORY", REVISION.formatted(plan, history), owner, 200, "");
    measured("HISTORY", EXPLANATION.formatted(plan, history, logical), owner, 200, "INSUFFICIENT_EVIDENCE");
    long absent = Long.MAX_VALUE;
    String notFound = "RESOURCE_NOT_FOUND";
    for (boolean explanation : new boolean[] {true, false}) {
      String path = explanation ? explain : rev;
      String missing = explanation ? EXPLANATION.formatted(absent, absent, absent) : REVISION.formatted(absent, absent);
      String bPath = explanation ? EXPLANATION.formatted(bPlan, bRevision, bSession)
          : REVISION.formatted(bPlan, bRevision);
      measured("B_OWN", bPath, other, 200, explanation ? "INSUFFICIENT_EVIDENCE" : "");
      pair("A_READ_B", bPath, missing, owner, 404, notFound);
      pair("FOREIGN_REVISION", explanation ? EXPLANATION.formatted(plan, bRevision, logical)
          : REVISION.formatted(plan, bRevision), explanation ? EXPLANATION.formatted(plan, absent, logical)
          : REVISION.formatted(plan, absent), owner, 404, notFound);
      pair("ANONYMOUS", path, missing, "", 401, "UNAUTHENTICATED");
      pair("EXPIRED", path, missing, expired, 401, "UNAUTHENTICATED");
      pair("ADMIN", path, missing, admin, 403, "ACCESS_DENIED");
      pair("ROLELESS", path, missing, roleless, 403, "ACCESS_DENIED");
      pair("NO_PROFILE", path, missing, noProfile, 404, "PROFILE_REQUIRED");
      pair("OTHER_OWNER", path, missing, other, 404, notFound);
      pair("WRONG_WEEK", explanation ? EXPLANATION.formatted(otherPlan, revision, logical)
          : REVISION.formatted(otherPlan, revision), explanation ? EXPLANATION.formatted(absent, revision, logical)
          : REVISION.formatted(absent, revision), owner, 404, notFound);
      measured("MISSING_REVISION", explanation ? EXPLANATION.formatted(plan, absent, logical)
          : REVISION.formatted(plan, absent), owner, 404, notFound);
      binding(path, owner);
    }
    pair("FOREIGN_SESSION", EXPLANATION.formatted(plan, revision, bSession),
        EXPLANATION.formatted(plan, revision, absent), owner, 404, notFound);
    pair("CROSS_PLAN_SESSION", EXPLANATION.formatted(plan, revision, foreignSession),
        EXPLANATION.formatted(plan, revision, absent), owner, 404, notFound);
    pair("CROSS_REVISION_SESSION", EXPLANATION.formatted(plan, history, missingFacts),
        EXPLANATION.formatted(plan, history, absent), owner, 404, notFound);
    pair("ALLOCATION", EXPLANATION.formatted(plan, history, allocation),
        EXPLANATION.formatted(plan, history, absent), owner, 404, notFound);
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
    var tenRows = measured("TEN_ROWS", rev, owner, 200, "");
    long tenRowSelects = probe.lastSelects();
    assertThat(mapper.readTree(tenRows.getResponse().getContentAsString()).path(DATA).path("sessions").size())
        .isEqualTo(10);
    E30SummaryEvidence.record("selects", java.util.List.of(twoRowSelects, tenRowSelects));
    assertThat(tenRowSelects).as("revision reads must not grow with the number of sessions")
        .isEqualTo(twoRowSelects);
    doThrow(new IllegalStateException("synthetic storage failure"))
        .when(plans)
        .findByOwnerIdAndId(ownerId, plan);
    measured("STORAGE", explain, owner, 500, "INTERNAL_ERROR");
    measured("STORAGE", rev, owner, 500, "INTERNAL_ERROR");
  }
}
