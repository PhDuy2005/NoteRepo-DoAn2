package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;
import com.uit.se.doan2.edumate.progress.service.WeeklyProgressReader;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
@Transactional
class PlanningQueryIntegrationTest {
  private static final String AUTH = "Authorization";
  private static final String INSERT_INTO = "INSERT INTO";
  private static final String REVISION_PATH = "/api/v1/plans/{planId}/revisions/{revisionId}";
  private static final String HISTORY_PATH = "/api/v1/plans/{planId}/revisions";
  private static final String PASSWORD = UUID.randomUUID().toString();
  private static final byte[] JWT_KEY = new byte[32];

  static {
    new SecureRandom().nextBytes(JWT_KEY);
  }

  @Autowired private MockMvc mvc;
  @Autowired private ObjectMapper mapper;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private Environment environment;
  @Autowired private PlanSessionRepository allocations;
  @Autowired private WeeklyProgressReader progress;

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    if (!IsolatedTestDatasource.isAllowed(System.getenv("DB_URL"))) {
      throw new IllegalStateException("Expected isolated local test database");
    }
    registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(JWT_KEY));
    registry.add("BOOTSTRAP_ADMIN_USERNAME", () -> "planning_disabled");
    registry.add("BOOTSTRAP_ADMIN_PASSWORD", () -> PASSWORD);
  }

  @BeforeEach
  void verifyDatasource() throws Exception {
    try (var connection = jdbc.getDataSource().getConnection()) {
      IsolatedTestDatasource.verify(
          System.getenv("DB_URL"),
          environment.getProperty("spring.datasource.url"),
          connection.getMetaData().getURL(),
          connection.getCatalog());
    }
  }

  private void verifyHistory(String owner, String other, long planId, long latest, long previous)
      throws Exception {
    mvc.perform(get(HISTORY_PATH, planId).param("size", "1").header(AUTH, owner))
        .andExpect(status().isOk())
        .andExpect(header().string("Cache-Control", "no-store"))
        .andExpect(jsonPath("$.data.items[0].revisionId").value(latest))
        .andExpect(jsonPath("$.data.totalElements").value(2));
    mvc.perform(get(HISTORY_PATH, planId).param("page", "1").param("size", "1").header(AUTH, owner))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.items[0].revisionId").value(previous));
    mvc.perform(get(HISTORY_PATH, planId).param("size", "101").header(AUTH, owner))
        .andExpect(status().isBadRequest());
    mvc.perform(get(HISTORY_PATH, planId).header(AUTH, other)).andExpect(status().isNotFound());
    mvc.perform(get(HISTORY_PATH, planId)).andExpect(status().isUnauthorized());
  }

  private String user(String username) throws Exception {
    mvc.perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    mapper.writeValueAsString(
                        Map.of(
                            "username",
                            username,
                            "password",
                            PASSWORD,
                            "confirmPassword",
                            PASSWORD))))
        .andExpect(status().isCreated());
    var result =
        mvc.perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        mapper.writeValueAsString(
                            Map.of("username", username, "password", PASSWORD))))
            .andExpect(status().isOk())
            .andReturn();
    String token =
        "Bearer "
            + mapper
                .readTree(result.getResponse().getContentAsString())
                .path("data")
                .path("accessToken")
                .asText();
    mvc.perform(
            post("/api/v1/profile")
                .header(AUTH, token)
                .header("Idempotency-Key", "profile")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Simulated Learner\"}"))
        .andExpect(status().isCreated());
    return token;
  }

  @Test
  void readsOwnRevisionAndHidesOtherOwnersIdentifiers() throws Exception {
    String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    String username = "plan_a_" + suffix;
    String owner = user(username);
    String otherName = "plan_b_" + suffix;
    String other = user(otherName);
    Long otherId =
        jdbc.queryForObject("SELECT id FROM app_user WHERE username=?", Long.class, otherName);
    jdbc.update(
        "INSERT INTO user_role(user_id,role_id) SELECT ?,id FROM app_role WHERE code='ADMIN'",
        otherId);
    Long ownerId =
        jdbc.queryForObject("SELECT id FROM app_user WHERE username=?", Long.class, username);
    jdbc.update(
        "INSERT INTO weekly_study_plan(owner_id,week_start,created_at,updated_at) "
            + "VALUES (?,'2026-12-14',NOW(),NOW())",
        ownerId);
    Long planId =
        jdbc.queryForObject(
            "SELECT id FROM weekly_study_plan WHERE owner_id=?", Long.class, ownerId);
    jdbc.update(
        INSERT_INTO
            + " plan_revision(owner_id,plan_id,revision_no,state,source,input_version,cutoff_at,created_at,"
            + "rules_version,zone_id) VALUES (?,?,1,'DRAFT','GENERATE',0,NOW(),NOW(),'v1','UTC')",
        ownerId,
        planId);
    Long revisionId =
        jdbc.queryForObject("SELECT id FROM plan_revision WHERE plan_id=?", Long.class, planId);
    jdbc.update("UPDATE weekly_study_plan SET draft_revision_id=? WHERE id=?", revisionId, planId);
    jdbc.update(
        INSERT_INTO
            + " plan_revision(owner_id,plan_id,revision_no,state,source,input_version,cutoff_at,created_at,"
            + "rules_version,zone_id) VALUES (?,?,2,'ACTIVE','GENERATE',0,NOW(),NOW(),'v1','UTC')",
        ownerId,
        planId);
    Long baseId =
        jdbc.queryForObject(
            "SELECT id FROM plan_revision WHERE plan_id=? AND revision_no=2", Long.class, planId);
    jdbc.update(
        "UPDATE plan_revision SET base_active_revision_id=? WHERE id=?", baseId, revisionId);
    jdbc.update("UPDATE weekly_study_plan SET active_revision_id=? WHERE id=?", baseId, planId);
    jdbc.update(
        "INSERT INTO course(owner_id,name,color) VALUES (?,'Simulated','#4765BC')", ownerId);
    Long courseId =
        jdbc.queryForObject("SELECT id FROM course WHERE owner_id=?", Long.class, ownerId);
    jdbc.update(
        INSERT_INTO
            + " academic_task(owner_id,course_id,title,type,deadline_at,estimated_minutes,"
            + "remaining_minutes,importance_tenths)"
            + " VALUES (?,?,'Study','OTHER','2099-01-01',60,60,10)",
        ownerId,
        courseId);
    Long taskId =
        jdbc.queryForObject("SELECT id FROM academic_task WHERE owner_id=?", Long.class, ownerId);
    jdbc.update(
        "INSERT INTO study_session(owner_id,plan_id,created_at) VALUES (?,?,NOW())",
        ownerId,
        planId);
    Long logicalId =
        jdbc.queryForObject("SELECT id FROM study_session WHERE plan_id=?", Long.class, planId);
    String insert =
        INSERT_INTO
            + " plan_session(owner_id,plan_id,revision_id,logical_session_id,task_id,start_at,end_at,"
            + "pinned,source,reason_facts,created_at) VALUES"
            + " (?,?,?,?,?,?,?,false,'RULE_BASED',?,NOW())";
    jdbc.update(
        insert,
        ownerId,
        planId,
        baseId,
        logicalId,
        taskId,
        "2026-12-14 09:00:00",
        "2026-12-14 10:00:00",
        "{\"reason\":\"fixture\"}");
    jdbc.update(
        insert,
        ownerId,
        planId,
        revisionId,
        logicalId,
        taskId,
        "2026-12-14 10:00:00",
        "2026-12-14 11:00:00",
        "{\"reason\":\"fixture\"}");
    jdbc.update(
        "INSERT INTO study_session(owner_id,plan_id,created_at) VALUES (?,?,NOW())",
        ownerId,
        planId);
    Long legacyLogical =
        jdbc.queryForObject(
            "SELECT MAX(id) FROM study_session WHERE plan_id=?", Long.class, planId);
    String legacyFacts =
        "{\"code\":\"AVAILABLE_BEFORE_DEADLINE\",\"durationMinutes\":60,"
            + "\"deadlineAt\":\"2026-12-14T15:00:00Z\",\"minutesBeforeDeadline\":120,"
            + "\"preferredPeriodMatched\":false,\"text\":\"old untrusted text\"}";
    jdbc.update(
        insert,
        ownerId,
        planId,
        baseId,
        legacyLogical,
        taskId,
        "2026-12-14 12:00:00",
        "2026-12-14 13:00:00",
        legacyFacts);
    jdbc.update(
        insert,
        ownerId,
        planId,
        revisionId,
        legacyLogical,
        taskId,
        "2026-12-14 12:00:00",
        "2026-12-14 13:00:00",
        legacyFacts);
    jdbc.update(
        "UPDATE plan_session SET explanation_origin_revision_id=? WHERE revision_id=? AND"
            + " logical_session_id=?",
        baseId,
        revisionId,
        legacyLogical);
    jdbc.update(
        INSERT_INTO
            + " plan_warning(owner_id,plan_id,revision_id,code,severity,task_id,minutes,evidence_json,created_at)"
            + " VALUES (?,?,?,'SHORTFALL','WARNING',?,30,?,NOW())",
        ownerId,
        planId,
        revisionId,
        taskId,
        "{\"fixture\":true}");

    mvc.perform(get("/api/v1/weeks/2026-12-14/plan").header(AUTH, owner))
        .andExpect(status().isOk())
        .andExpect(header().string("Cache-Control", "no-store"))
        .andExpect(header().exists("X-Input-Version"))
        .andExpect(jsonPath("$.data.planId").value(planId))
        .andExpect(jsonPath("$.data.draftRevisionId").value(revisionId));
    String explanationPath =
        "/api/v1/plans/{planId}/revisions/{revisionId}/sessions/{logicalId}/explanation";
    var explanation =
        mvc.perform(get(explanationPath, planId, revisionId, logicalId).header(AUTH, owner))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(header().exists("X-Input-Version"))
            .andExpect(jsonPath("$.data.status").value("INSUFFICIENT_EVIDENCE"))
            .andExpect(jsonPath("$.data.factors").isEmpty())
            .andReturn();
    var explanationData =
        mapper.readTree(explanation.getResponse().getContentAsString()).path("data");
    assertThat(explanationData.has("text")).isTrue();
    assertThat(explanationData.path("text").isNull()).isTrue();
    var legacyOriginal =
        mvc.perform(get(explanationPath, planId, baseId, legacyLogical).header(AUTH, owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("GROUNDED"))
            .andReturn();
    var legacyCopy =
        mvc.perform(get(explanationPath, planId, revisionId, legacyLogical).header(AUTH, owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("GROUNDED"))
            .andReturn();
    var originalData =
        mapper.readTree(legacyOriginal.getResponse().getContentAsString()).path("data");
    var copyData = mapper.readTree(legacyCopy.getResponse().getContentAsString()).path("data");
    assertThat(copyData.path("text")).isEqualTo(originalData.path("text"));
    assertThat(copyData.path("factors")).isEqualTo(originalData.path("factors"));
    mvc.perform(get(explanationPath, planId, revisionId, logicalId).header(AUTH, other))
        .andExpect(status().isNotFound());
    mvc.perform(get(explanationPath, planId, revisionId, logicalId))
        .andExpect(status().isUnauthorized());
    mvc.perform(get(explanationPath, planId, revisionId, 0).header(AUTH, owner))
        .andExpect(status().isBadRequest());
    mvc.perform(get(explanationPath, planId, revisionId, "not-a-number").header(AUTH, owner))
        .andExpect(status().isBadRequest());
    mvc.perform(get(explanationPath, planId, revisionId, Long.MAX_VALUE).header(AUTH, owner))
        .andExpect(status().isNotFound());
    var specResponse = mvc.perform(get("/v3/api-docs").header(AUTH, owner)).andReturn();
    if (specResponse.getResolvedException() != null) {
      throw specResponse.getResolvedException();
    }
    assertThat(specResponse.getResponse().getStatus()).isEqualTo(200);
    var spec = mapper.readTree(specResponse.getResponse().getContentAsString());
    var path =
        spec.path("paths")
            .path(
                "/api/v1/plans/{planId}/revisions/{revisionId}/sessions/{logicalSessionId}/explanation")
            .path("get");
    assertThat(path.path("operationId").asText()).isEqualTo("getSessionExplanation");
    assertThat(path.path("responses").path("200").path("headers").has("X-Input-Version")).isTrue();
    assertThat(
            spec.path("components")
                .path("schemas")
                .path("W10Grounded")
                .path("additionalProperties")
                .asBoolean())
        .isFalse();
    assertThat(spec.path("components").path("schemas").path("W10Explanation").path("oneOf").size())
        .isEqualTo(2);
    assertThat(
            spec.path("components")
                .path("schemas")
                .path("W10Revision")
                .path("properties")
                .has("weeklyStrategySummary"))
        .isTrue();
    verifyHistory(owner, other, planId, baseId, revisionId);
    mvc.perform(get(REVISION_PATH, planId, revisionId).header(AUTH, owner))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.revisionId").value(revisionId))
        .andExpect(jsonPath("$.data.sessions").isArray())
        .andExpect(jsonPath("$.data.sessions[0].logicalSessionId").value(logicalId))
        .andExpect(jsonPath("$.data.sessions[0].reasonFacts.reason").value("fixture"))
        .andExpect(jsonPath("$.data.warnings[0].code").value("SHORTFALL"))
        .andExpect(jsonPath("$.data.warnings[0].evidence.fixture").value(true))
        .andExpect(jsonPath("$.data.diff.moved[0]").value(logicalId));
    mvc.perform(get(REVISION_PATH, planId, revisionId).header(AUTH, other))
        .andExpect(status().isNotFound());
    mvc.perform(get("/api/v1/weeks/2026-12-14/plan").header(AUTH, other))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.planId").doesNotExist());
    mvc.perform(get(REVISION_PATH, planId, revisionId)).andExpect(status().isUnauthorized());
    jdbc.update(
        "INSERT INTO weekly_study_plan(owner_id,week_start,created_at,updated_at) "
            + "VALUES (?,'2026-12-21',NOW(),NOW())",
        ownerId);
    Long otherPlan =
        jdbc.queryForObject(
            "SELECT id FROM weekly_study_plan WHERE owner_id=? AND week_start='2026-12-21'",
            Long.class,
            ownerId);
    mvc.perform(get(REVISION_PATH, otherPlan, revisionId).header(AUTH, owner))
        .andExpect(status().isNotFound());
    mvc.perform(get("/api/v1/weeks/2026-12-15/plan").header(AUTH, owner))
        .andExpect(status().isBadRequest());
    checkLedgerProjection(owner, ownerId, planId, baseId, revisionId, logicalId);
    assertThat(
            progress
                .read(
                    otherId,
                    planId,
                    Instant.parse("2026-12-14T00:00:00Z"),
                    Instant.parse("2026-12-21T00:00:00Z"),
                    Instant.parse("2026-12-14T11:00:00Z"))
                .eligibleAllocations())
        .isEmpty();
  }

  private void checkLedgerProjection(
      String token, long ownerId, long planId, long activeId, long draftId, long logicalId)
      throws Exception {
    long executedId =
        jdbc.queryForObject(
            "SELECT id FROM plan_session WHERE revision_id=? AND logical_session_id=?",
            Long.class,
            activeId,
            logicalId);
    jdbc.update("UPDATE plan_revision SET applied_at='2026-12-14 08:00:00' WHERE id=?", activeId);
    jdbc.update(
        """
        INSERT INTO session_check_in(owner_id,plan_id,logical_session_id,executed_allocation_id,outcome,
          actual_minutes,credited_minutes,remaining_before,remaining_after,recorded_at)
        VALUES (?,?,?,?,'PARTIALLY_COMPLETED',12,12,60,48,'2026-12-14 10:30:00')
        """,
        ownerId,
        planId,
        logicalId,
        executedId);

    mvc.perform(get(REVISION_PATH, planId, activeId).header(AUTH, token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.sessions[0].checkIn.outcome").value("PARTIALLY_COMPLETED"))
        .andExpect(jsonPath("$.data.sessions[0].checkIn.actualMinutes").value(12));
    mvc.perform(get(REVISION_PATH, planId, draftId).header(AUTH, token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.sessions[0].checkIn").doesNotExist());

    var weekStart = Instant.parse("2026-12-14T00:00:00Z");
    var weekEnd = Instant.parse("2026-12-21T00:00:00Z");
    assertThat(
            allocations.startedAtEffectiveRevision(
                ownerId, planId, weekStart, weekEnd, Instant.parse("2026-12-14T08:59:59Z")))
        .isEmpty();
    assertThat(
            allocations.startedAtEffectiveRevision(
                ownerId, planId, weekStart, weekEnd, Instant.parse("2026-12-14T09:00:00Z")))
        .extracting(PlanSession::getId)
        .containsExactly(executedId);

    // A later applied revision must not rewrite the allocation effective at the original start.
    jdbc.update("UPDATE plan_revision SET state='SUPERSEDED' WHERE id=?", activeId);
    jdbc.update(
        "UPDATE plan_revision SET state='ACTIVE',applied_at='2026-12-14 09:30:00' WHERE id=?",
        draftId);
    jdbc.update(
        "UPDATE weekly_study_plan SET active_revision_id=?,draft_revision_id=null WHERE id=?",
        draftId,
        planId);
    var effective =
        allocations.startedAtEffectiveRevision(
            ownerId, planId, weekStart, weekEnd, Instant.parse("2026-12-14T11:00:00Z"));
    assertThat(effective.getFirst().getId()).isEqualTo(executedId);

    var beforeEnd =
        progress.read(ownerId, planId, weekStart, weekEnd, Instant.parse("2026-12-14T09:59:59Z"));
    assertThat(beforeEnd.eligibleSessionCount()).isZero();
    assertThat(beforeEnd.completionRate()).isNull();
    var beforeReport =
        progress.read(ownerId, planId, weekStart, weekEnd, Instant.parse("2026-12-14T10:29:59Z"));
    assertThat(beforeReport.eligibleAllocations())
        .containsExactlyEntriesOf(Map.of(logicalId, executedId));
    assertThat(beforeReport.partialActualMinutes()).isZero();
    assertThat(beforeReport.missedCount()).isZero();
    assertThat(beforeReport.completionRate()).isZero();
    var atReport =
        progress.read(ownerId, planId, weekStart, weekEnd, Instant.parse("2026-12-14T10:30:00Z"));
    assertThat(atReport.eligibleAllocations()).isEqualTo(beforeReport.eligibleAllocations());
    assertThat(atReport.partialActualMinutes()).isEqualTo(12);
    assertThat(atReport.missedCount()).isZero();
    assertThat(atReport.completionRate()).isZero();
  }
}
