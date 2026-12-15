package com.uit.se.doan2.edumate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import tools.jackson.databind.ObjectMapper;



@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
class TaskApiIntegrationTest {
    private static final String DATA_FIELD = "data";
    private static final String COURSES = "/api/v1/courses";
    private static final String COURSE_PATH = "/api/v1/courses/";
    private static final String KEY = "Idempotency-Key";
    private static final String MATCH = "If-Match";
    private static final String COURSE_JSON = "{\"courseId\":";
    private static final String INPUT_TWO = "\"input-2\"";
    private static final String TASK_PATH = "/api/v1/tasks/";
    private static final String TASKS = "/api/v1/tasks";
    private static final String AUTH = "Authorization";
    private static final String INPUT_ONE = "\"input-1\"";
    private static final String PASSWORD = "task-test-password-123";
    private static final byte[] JWT_KEY = new byte[32];

    static {
        new java.security.SecureRandom().nextBytes(JWT_KEY);
    }

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private Environment environment;

    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    private com.uit.se.doan2.edumate.profile.repository.CommandReceiptRepository receipts;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        if (!IsolatedTestDatasource.isAllowed(System.getenv("DB_URL"))) {
            throw new IllegalStateException("Expected isolated local test database");
        }
        registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(JWT_KEY));
        registry.add("BOOTSTRAP_ADMIN_USERNAME", () -> "task_test_admin_disabled");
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

    private String user() throws Exception {
        String username = "task_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String credentials =
                mapper.writeValueAsString(
                        Map.of(
                                "username",
                                username,
                                "password",
                                PASSWORD,
                                "confirmPassword",
                                PASSWORD));
        mvc.perform(
                        post("/api/v1/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(credentials))
                .andExpect(status().isCreated());
        var result =
                mvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                mapper.writeValueAsString(
                                                        Map.of(
                                                                "username",
                                                                username,
                                                                "password",
                                                                PASSWORD))))
                        .andExpect(status().isOk())
                        .andReturn();
        String token =
                "Bearer "
                        + mapper.readTree(result.getResponse().getContentAsString())
                                .path(DATA_FIELD).path("accessToken")
                                .asText();
        mvc.perform(
                        post("/api/v1/profile")
                                .header(AUTH, token)
                                .header(KEY, "profile")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"fullName\":\"Task test\"}"))
                .andExpect(status().isCreated());
        return token;
    }

    @Test
    void ownerIsolationValidationReplayAndCourseCascade() throws Exception {
        String a = user();
        String b = user();
        var course =
                mvc.perform(
                                post(COURSES)
                                        .header(AUTH, a)
                                        .header(KEY, "course")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"name\":\"Mathematics\",\"color\":\"#4765BC\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        long courseId =
                mapper.readTree(course.getResponse().getContentAsString()).path(DATA_FIELD).path("id").asLong();
        String body =
                COURSE_JSON
                        + courseId
                        + ",\"title\":\"Assignment\",\"type\":\"ASSIGNMENT\","
                        + "\"deadlineAt\":\"2099-01-01T10:00:00Z\",\"estimatedMinutes\":90,\"importance\":3.5}";
        var created =
                mvc.perform(
                                post(TASKS)
                                        .header(AUTH, a)
                                        .header(MATCH, INPUT_ONE)
                                        .header(KEY, "task")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(body))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.data.remainingMinutes").value(90))
                        .andReturn();
        long id = mapper.readTree(created.getResponse().getContentAsString()).path(DATA_FIELD).path("id").asLong();
        mvc.perform(
                        post(TASKS)
                                .header(AUTH, a)
                                .header(MATCH, INPUT_ONE)
                                .header(KEY, "task")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(id));
        mvc.perform(get(TASK_PATH + id).header(AUTH, b))
                .andExpect(status().isNotFound());
        mvc.perform(
                        patch(TASK_PATH + id)
                                .header(AUTH, a)
                                .header(MATCH, INPUT_ONE)
                                .header(KEY, "stale")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"New\"}"))
                .andExpect(status().isConflict());
        var impact =
                mvc.perform(
                                get(COURSE_PATH + courseId + "/archive-impact")
                                        .header(AUTH, a))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.data.affectedTaskIds[0]").value(id))
                        .andReturn();
        String fingerprint =
                mapper.readTree(impact.getResponse().getContentAsString())
                        .path(DATA_FIELD).path("confirmationFingerprint")
                        .asText();
        mvc.perform(
                        post(COURSE_PATH + courseId + "/archive")
                                .header(AUTH, a)
                                .header(MATCH, INPUT_TWO)
                                .header(KEY, "archive")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"confirm\":true,\"confirmationFingerprint\":\""
                                                + fingerprint
                                                + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.impact.affectedTaskIds[0]").value(id));
        mvc.perform(get(TASK_PATH + id).header(AUTH, a))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.remainingMinutes").value(90))
                .andExpect(jsonPath("$.data.archivedAt").isNotEmpty());
    }

    @Test
    void validationCompletionAndArchiveReplay() throws Exception {
        String token = user();
        var course =
                mvc.perform(
                                post(COURSES)
                                        .header(AUTH, token)
                                        .header(KEY, "course2")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Physics\",\"color\":\"#4765BC\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        long courseId =
                mapper.readTree(course.getResponse().getContentAsString()).path(DATA_FIELD).path("id").asLong();
        String base =
                COURSE_JSON
                        + courseId
                        + ",\"title\":\"Project\",\"type\":\"PROJECT\","
                        + "\"deadlineAt\":\"2099-01-01T10:00:00Z\",\"estimatedMinutes\":60,\"importance\":";
        mvc.perform(
                        post(TASKS)
                                .header(AUTH, token)
                                .header(MATCH, INPUT_ONE)
                                .header(KEY, "bad-importance")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(base + "3.55}"))
                .andExpect(status().isBadRequest());
        mvc.perform(
                        post(TASKS)
                                .header(AUTH, token)
                                .header(MATCH, INPUT_ONE)
                                .header(KEY, "bad-type")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(base + "\"3.5\"}"))
                .andExpect(status().isBadRequest());
        var task =
                mvc.perform(
                                post(TASKS)
                                        .header(AUTH, token)
                                        .header(MATCH, INPUT_ONE)
                                        .header(KEY, "valid")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(base + "3.5}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        long id = mapper.readTree(task.getResponse().getContentAsString()).path(DATA_FIELD).path("id").asLong();
        mvc.perform(
                        post(TASK_PATH + id + "/complete")
                                .header(AUTH, token)
                                .header(MATCH, INPUT_TWO)
                                .header(KEY, "complete")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.remainingMinutes").value(0));
        mvc.perform(
                        post(TASK_PATH + id + "/complete")
                                .header(AUTH, token)
                                .header(MATCH, INPUT_TWO)
                                .header(KEY, "complete")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));
        var preview =
                mvc.perform(
                                get(TASK_PATH + id + "/archive-impact")
                                        .header(AUTH, token))
                        .andExpect(status().isOk())
                        .andReturn();
        String fingerprint =
                mapper.readTree(preview.getResponse().getContentAsString())
                        .path(DATA_FIELD).path("confirmationFingerprint")
                        .asText();
        String payload = "{\"confirmationFingerprint\":\"" + fingerprint + "\"}";
        for (int n = 0; n < 2; n++) {
            mvc.perform(
                            post(TASK_PATH + id + "/archive")
                                    .header(AUTH, token)
                                    .header(MATCH, "\"input-3\"")
                                    .header(KEY, "archive-task")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(payload))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.archivedAt").isNotEmpty());
        }
    }

    @Test
    void concurrentCommandsUseOneInputVersion() throws Exception {
        String token = user();
        var course =
                mvc.perform(
                                post(COURSES)
                                        .header(AUTH, token)
                                        .header(KEY, "race-course")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Race\",\"color\":\"#4765BC\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        long courseId =
                mapper.readTree(course.getResponse().getContentAsString()).path(DATA_FIELD).path("id").asLong();
        String body =
                COURSE_JSON
                        + courseId
                        + ",\"title\":\"Race task\",\"type\":\"OTHER\","
                        + "\"deadlineAt\":\"2099-01-01T10:00:00Z\",\"estimatedMinutes\":60,\"importance\":1.0}";
        var gate = new java.util.concurrent.CountDownLatch(1);
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Integer> first =
                    () -> {
                        gate.await();
                        return mvc.perform(
                                        post(TASKS)
                                                .header(AUTH, token)
                                                .header(MATCH, INPUT_ONE)
                                                .header(KEY, "race-a")
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(body))
                                .andReturn()
                                .getResponse()
                                .getStatus();
                    };
            java.util.concurrent.Callable<Integer> second =
                    () -> {
                        gate.await();
                        return mvc.perform(
                                        post(TASKS)
                                                .header(AUTH, token)
                                                .header(MATCH, INPUT_ONE)
                                                .header(KEY, "race-b")
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(body))
                                .andReturn()
                                .getResponse()
                                .getStatus();
                    };
            var a = executor.submit(first);
            var b = executor.submit(second);
            gate.countDown();
            org.assertj.core.api.Assertions.assertThat(java.util.List.of(a.get(), b.get()))
                    .containsExactlyInAnyOrder(201, 409);
        } finally {
            executor.close();
        }
    }

    @Test
    void courseArchiveRollsBackTaskAndCourseWhenReceiptFails() throws Exception {
        String token = user();
        var course =
                mvc.perform(
                                post(COURSES)
                                        .header(AUTH, token)
                                        .header(KEY, "rollback-course")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Rollback\",\"color\":\"#4765BC\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        long courseId =
                mapper.readTree(course.getResponse().getContentAsString()).path(DATA_FIELD).path("id").asLong();
        String body =
                COURSE_JSON
                        + courseId
                        + ",\"title\":\"Rollback task\",\"type\":\"OTHER\","
                        + "\"deadlineAt\":\"2099-01-01T10:00:00Z\",\"estimatedMinutes\":60,\"importance\":1.0}";
        var created =
                mvc.perform(
                                post(TASKS)
                                        .header(AUTH, token)
                                        .header(MATCH, INPUT_ONE)
                                        .header(KEY, "rollback-task")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(body))
                        .andExpect(status().isCreated())
                        .andReturn();
        long taskId =
                mapper.readTree(created.getResponse().getContentAsString()).path(DATA_FIELD).path("id").asLong();
        var preview =
                mvc.perform(
                                get(COURSE_PATH + courseId + "/archive-impact")
                                        .header(AUTH, token))
                        .andExpect(status().isOk())
                        .andReturn();
        String fingerprint =
                mapper.readTree(preview.getResponse().getContentAsString())
                        .path(DATA_FIELD).path("confirmationFingerprint")
                        .asText();
        org.mockito.Mockito.doThrow(new IllegalStateException("injected receipt failure"))
                .when(receipts)
                .save(org.mockito.ArgumentMatchers.any());
        try {
            mvc.perform(
                            post(COURSE_PATH + courseId + "/archive")
                                    .header(AUTH, token)
                                    .header(MATCH, INPUT_TWO)
                                    .header(KEY, "rollback-archive")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            "{\"confirm\":true,\"confirmationFingerprint\":\""
                                                    + fingerprint
                                                    + "\"}"))
                    .andExpect(status().isInternalServerError());
        } finally {
            org.mockito.Mockito.reset(receipts);
        }
        mvc.perform(get(COURSE_PATH + courseId).header(AUTH, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.archivedAt").isEmpty())
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                                .string("X-Input-Version", "2"));
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM command_receipt WHERE operation = 'COURSE_ARCHIVE' AND owner_id = "
                        + "(SELECT owner_id FROM course WHERE id = ?)", Long.class, courseId)).isZero();
        mvc.perform(get(TASK_PATH + taskId).header(AUTH, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.archivedAt").isEmpty())
                .andExpect(jsonPath("$.data.remainingMinutes").value(60));
    }

    @Test
    void reassignRacesCourseConfirmationWithoutOrphaningTask() throws Exception {
        String token = user();
        var first =
                mvc.perform(
                                post(COURSES)
                                        .header(AUTH, token)
                                        .header(KEY, "race-source")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Source\",\"color\":\"#4765BC\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        var second =
                mvc.perform(
                                post(COURSES)
                                        .header(AUTH, token)
                                        .header(KEY, "race-target")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Target\",\"color\":\"#4765BC\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        long a = mapper.readTree(first.getResponse().getContentAsString()).path(DATA_FIELD).path("id").asLong();
        long b = mapper.readTree(second.getResponse().getContentAsString()).path(DATA_FIELD).path("id").asLong();
        String body =
                COURSE_JSON
                        + a
                        + ",\"title\":\"Race\",\"type\":\"OTHER\","
                        + "\"deadlineAt\":\"2099-01-01T10:00:00Z\",\"estimatedMinutes\":60,\"importance\":1.0}";
        var task =
                mvc.perform(
                                post(TASKS)
                                        .header(AUTH, token)
                                        .header(MATCH, INPUT_TWO)
                                        .header(KEY, "race-task")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(body))
                        .andExpect(status().isCreated())
                        .andReturn();
        long taskId = mapper.readTree(task.getResponse().getContentAsString()).path(DATA_FIELD).path("id").asLong();
        var preview =
                mvc.perform(
                                get(COURSE_PATH + a + "/archive-impact")
                                        .header(AUTH, token))
                        .andExpect(status().isOk())
                        .andReturn();
        String fingerprint =
                mapper.readTree(preview.getResponse().getContentAsString())
                        .path(DATA_FIELD).path("confirmationFingerprint")
                        .asText();
        var gate = new java.util.concurrent.CountDownLatch(1);
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var move =
                    executor.submit(
                            () -> {
                                gate.await();
                                return mvc.perform(
                                                patch(TASK_PATH + taskId)
                                                        .header(AUTH, token)
                                                        .header(MATCH, "\"input-3\"")
                                                        .header(KEY, "move")
                                                        .contentType(MediaType.APPLICATION_JSON)
                                                        .content(COURSE_JSON + b + "}"))
                                        .andReturn()
                                        .getResponse()
                                        .getStatus();
                            });
            var archive =
                    executor.submit(
                            () -> {
                                gate.await();
                                return mvc.perform(
                                                post(COURSE_PATH + a + "/archive")
                                                        .header(AUTH, token)
                                                        .header(MATCH, "\"input-3\"")
                                                        .header(KEY, "archive-race")
                                                        .contentType(MediaType.APPLICATION_JSON)
                                                        .content(
                                                                "{\"confirm\":true,\"confirmationFingerprint\":\""
                                                                        + fingerprint
                                                                        + "\"}"))
                                        .andReturn()
                                        .getResponse()
                                        .getStatus();
                            });
            gate.countDown();
            int moveStatus = move.get();
            int archiveStatus = archive.get();
            org.assertj.core.api.Assertions.assertThat(java.util.List.of(moveStatus, archiveStatus))
                    .containsExactlyInAnyOrder(200, 409);
            var actual =
                    mvc.perform(get(TASK_PATH + taskId).header(AUTH, token))
                            .andExpect(status().isOk())
                            .andReturn();
            var json = mapper.readTree(actual.getResponse().getContentAsString());
            if (moveStatus == 200) {
                org.assertj.core.api.Assertions.assertThat(json.path(DATA_FIELD).path("courseId").asLong())
                        .isEqualTo(b);
                org.assertj.core.api.Assertions.assertThat(json.path(DATA_FIELD).path("archivedAt").isNull())
                        .isTrue();
            } else {
                org.assertj.core.api.Assertions.assertThat(json.path(DATA_FIELD).path("courseId").asLong())
                        .isEqualTo(a);
                org.assertj.core.api.Assertions.assertThat(json.path(DATA_FIELD).path("archivedAt").isNull())
                        .isFalse();
            }
        } finally {
            executor.close();
        }
    }
}
