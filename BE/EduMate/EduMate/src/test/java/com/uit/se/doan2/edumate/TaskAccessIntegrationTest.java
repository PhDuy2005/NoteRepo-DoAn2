package com.uit.se.doan2.edumate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.SecureRandom;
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
class TaskAccessIntegrationTest {
    private static final String MATCH = "If-Match";
    private static final String KEY = "Idempotency-Key";
    private static final String TASKS = "/api/v1/tasks";
    private static final String AUTH = "Authorization";
    private static final String PASSWORD = UUID.randomUUID().toString();
    private static final byte[] JWT_KEY = new byte[32];

    static {
        new SecureRandom().nextBytes(JWT_KEY);
    }

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private Environment environment;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        if (!IsolatedTestDatasource.isAllowed(System.getenv("DB_URL"))) {
            throw new IllegalStateException("Expected isolated local test database");
        }
        registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(JWT_KEY));
        registry.add("BOOTSTRAP_ADMIN_USERNAME", () -> "task_access_admin_disabled");
        registry.add("BOOTSTRAP_ADMIN_PASSWORD", () -> PASSWORD);
    }

    @BeforeEach
    void verifyDatasource() throws Exception {
        try (var connection = jdbc.getDataSource().getConnection()) {
            IsolatedTestDatasource.verify(
                    System.getenv("DB_URL"), environment.getProperty("spring.datasource.url"),
                    connection.getMetaData().getURL(), connection.getCatalog());
        }
    }

    private String register() throws Exception {
        String username = "access_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("username", username,
                                "password", PASSWORD, "confirmPassword", PASSWORD))))
                .andExpect(status().isCreated());
        return username;
    }

    private String login(String username) throws Exception {
        var result = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        String accessToken = mapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();
        return "Bearer " + accessToken;
    }

    private String user() throws Exception {
        String token = login(register());
        mvc.perform(post("/api/v1/profile").header(AUTH, token)
                        .header(KEY, "profile").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Linh Nguyen\"}"))
                .andExpect(status().isCreated());
        return token;
    }

    private long course(String token, String key) throws Exception {
        var result = mvc.perform(post("/api/v1/courses").header(AUTH, token)
                        .header(KEY, key).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Simulated mathematics\",\"color\":\"#4765BC\"}"))
                .andExpect(status().isCreated()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long create(String token, long courseId, int version, String key, String deadline) throws Exception {
        String body = "{\"courseId\":" + courseId + ",\"title\":\"Simulated exercise\","
                + "\"type\":\"OTHER\",\"deadlineAt\":\"" + deadline + "\","
                + "\"estimatedMinutes\":60,\"importance\":1.0}";
        var result = mvc.perform(post(TASKS).header(AUTH, token)
                        .header(MATCH, "\"input-" + version + "\"")
                        .header(KEY, key).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    @Test
    void authenticationProfileAndRoleBoundaries() throws Exception {
        mvc.perform(get(TASKS)).andExpect(status().isUnauthorized());
        String username = register();
        String token = login(username);
        mvc.perform(get(TASKS).header(AUTH, token))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("PROFILE_REQUIRED"));
        jdbc.update("DELETE ur FROM user_role ur JOIN app_user u ON u.id = ur.user_id WHERE u.username = ?", username);
        jdbc.update("INSERT INTO user_role (user_id, role_id) SELECT u.id, r.id FROM app_user u "
                + "JOIN app_role r ON r.code = 'ADMIN' WHERE u.username = ?", username);
        token = login(username);
        mvc.perform(get(TASKS).header(AUTH, token)).andExpect(status().isForbidden());
    }

    @Test
    void foreignCourseAndPatchValidation() throws Exception {
        String owner = user();
        String other = user();
        long courseId = course(owner, "course");
        String body = "{\"courseId\":" + courseId + ",\"title\":\"Exercise\",\"type\":\"OTHER\","
                + "\"deadlineAt\":\"2099-01-01T10:00:00Z\",\"estimatedMinutes\":60,\"importance\":1.0}";
        mvc.perform(post(TASKS).header(AUTH, other).header(MATCH, "\"input-0\"")
                        .header(KEY, "foreign").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound());
        long id = create(owner, courseId, 1, "task", "2099-01-01T10:00:00Z");
        for (String invalid : new String[] {"{\"title\":null}", "{\"unknown\":1}",
                "{\"estimatedMinutes\":2147483648}"}) {
            mvc.perform(patch("/api/v1/tasks/" + id).header(AUTH, owner)
                            .header(MATCH, "\"input-2\"").header(KEY, UUID.randomUUID().toString())
                            .contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(patch("/api/v1/tasks/" + id).header(AUTH, owner)
                        .header(MATCH, "\"input-2\"").header(KEY, "valid-patch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Revised exercise\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.title").value("Revised exercise"))
                .andExpect(jsonPath("$.data.estimatedMinutes").value(60))
                .andExpect(jsonPath("$.data.courseId").value(courseId));
    }

    @Test
    void filtersAndPaginationAreDeterministic() throws Exception {
        String token = user();
        long first = course(token, "first-course");
        long second = course(token, "second-course");
        long a = create(token, first, 2, "task-a", "2099-01-01T10:00:00Z");
        long b = create(token, first, 3, "task-b", "2099-01-01T10:00:00Z");
        create(token, second, 4, "task-c", "2099-02-01T10:00:00Z");
        mvc.perform(post("/api/v1/tasks/" + b + "/complete").header(AUTH, token)
                        .header(MATCH, "\"input-5\"").header(KEY, "complete")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
        mvc.perform(get(TASKS).header(AUTH, token).param("courseId", Long.toString(first))
                        .param("status", "COMPLETED").param("deadlineFrom", "2099-01-01T00:00:00Z")
                        .param("deadlineTo", "2099-01-02T00:00:00Z"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(b));
        for (int page = 0; page < 2; page++) {
            mvc.perform(get(TASKS).header(AUTH, token)
                            .param("courseId", Long.toString(first)).param("size", "1")
                            .param("page", Integer.toString(page)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(2))
                    .andExpect(jsonPath("$.data.items[0].id").value(page == 0 ? a : b));
        }
    }
}
