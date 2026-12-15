package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.course.service.CourseArchiveImpactReader;
import com.uit.se.doan2.edumate.profile.repository.CommandReceiptRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
class CourseApiIntegrationTest {
    private static final String DATA_FIELD = "data";
    private static final String INPUT_ONE = "\"input-1\"";
    private static final String ARCHIVE = "/archive";
    private static final String AUTH = "Authorization";
    private static final String KEY = "Idempotency-Key";
    private static final String MATCH = "If-Match";
    private static final String INPUT_VERSION_HEADER = "X-Input-Version";
    private static final String CODE_ERROR_PATH = "$.error.code";
    private static final String COURSES = "/api/v1/courses";
    private static final String PROFILE = "/api/v1/profile";
    private static final String PASSWORD = "course-test-password-123";
    private static final byte[] JWT_KEY = new byte[32];
    static {
        new java.security.SecureRandom().nextBytes(JWT_KEY);
    }
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private Environment environment;
    @MockitoSpyBean private CommandReceiptRepository receipts;
    @MockitoSpyBean private CourseArchiveImpactReader impactReader;
    @MockitoSpyBean private com.uit.se.doan2.edumate.course.service.CourseTaskArchiveCommand taskArchive;

    @BeforeEach
    void verifyEffectiveIsolatedDatasource() throws Exception {
        try (var connection = jdbc.getDataSource().getConnection()) {
            IsolatedTestDatasource.verify(System.getenv("DB_URL"),
                    environment.getProperty("spring.datasource.url"),
                    connection.getMetaData().getURL(), connection.getCatalog());
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        String url = System.getenv("DB_URL");
        if (!IsolatedTestDatasource.isAllowed(url)) {
            throw new IllegalStateException("Expected isolated local test database");
        }
        registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(JWT_KEY));
        registry.add("BOOTSTRAP_ADMIN_USERNAME", () -> "course_test_admin_disabled");
        registry.add("BOOTSTRAP_ADMIN_PASSWORD", () -> PASSWORD);
    }

    @Test
    void sixEndpointsOwnerScopePaginationAndArchiveReplay() throws Exception {
        String a = user();
        String b = user();
        profile(a);
        profile(b);
        mvc.perform(get(COURSES).header(AUTH, a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isArray()).andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(20)).andExpect(header().string(INPUT_VERSION_HEADER, "0"));
        MvcResult created = mvc.perform(post(COURSES).header(AUTH, a).header(KEY, "course-create")
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"  Môn W3  \","
                        + "\"code\":\"    \",\"instructor\":null,\"color\":\"#4765BC\"}"))
                .andExpect(status().isCreated()).andExpect(header().string(INPUT_VERSION_HEADER, "1"))
                .andExpect(jsonPath("$.data.name").value("Môn W3"))
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.nullValue())).andReturn();
        long id = mapper.readTree(created.getResponse().getContentAsString()).path(DATA_FIELD).path("id").asLong();
        mvc.perform(get(COURSES + "/" + id).header(AUTH, a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(id));
        mvc.perform(get(COURSES + "/" + id).header(AUTH, b)).andExpect(status().isNotFound())
                .andExpect(jsonPath(CODE_ERROR_PATH).value("RESOURCE_NOT_FOUND"));
        mvc.perform(get(COURSES + "?page=0&size=0").header(AUTH, a)).andExpect(status().isBadRequest());
        mvc.perform(patch(COURSES + "/" + id).header(AUTH, a).header(KEY, "course-edit")
                .header(MATCH, INPUT_ONE).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"CS101\",\"instructor\":\"Dr. A\"}"))
                .andExpect(status().isOk()).andExpect(header().string(INPUT_VERSION_HEADER, "2"));
        MvcResult patchReplay = mvc.perform(patch(COURSES + "/" + id).header(AUTH, a).header(KEY, "course-edit")
                .header(MATCH, INPUT_ONE).contentType(MediaType.APPLICATION_JSON)
                .content("{\"instructor\":\" Dr. A \",\"code\":\" CS101 \"}"))
                .andExpect(status().isOk()).andExpect(header().string(INPUT_VERSION_HEADER, "2")).andReturn();
        assertThat(patchReplay.getResponse().getContentAsString()).contains("CS101");
        mvc.perform(get(COURSES + "/" + id + "/archive-impact").header(AUTH, a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.linkedTaskIds").isEmpty())
                .andExpect(jsonPath("$.data.affectedTaskIds").isEmpty())
                .andExpect(jsonPath("$.data.affectedSessionIds").isEmpty())
                .andExpect(jsonPath("$.data.blocked").value(false));
        MvcResult preview = mvc.perform(get(COURSES + "/" + id + "/archive-impact").header(AUTH, a)).andReturn();
        String fingerprint = mapper.readTree(preview.getResponse().getContentAsString())
                .path(DATA_FIELD).path("confirmationFingerprint").asText();
        mvc.perform(post(COURSES + "/" + id + ARCHIVE).header(AUTH, a).header(KEY, "missing-confirm")
                .header(MATCH, "\"input-2\"").contentType(MediaType.APPLICATION_JSON)
                .content("{\"confirm\":false}"))
                .andExpect(status().isConflict()).andExpect(jsonPath(CODE_ERROR_PATH)
                        .value("ARCHIVE_CONFIRMATION_REQUIRED"));
        String archive = "{\"confirm\":true,\"confirmationFingerprint\":\"" + fingerprint + "\"}";
        MvcResult archived = mvc.perform(post(COURSES + "/" + id + ARCHIVE).header(AUTH, a)
                .header(KEY, "course-archive").header(MATCH, "\"input-2\"")
                .contentType(MediaType.APPLICATION_JSON).content(archive))
                .andExpect(status().isOk()).andExpect(header().string(INPUT_VERSION_HEADER, "3"))
                .andExpect(jsonPath("$.data.course.archivedAt").isNotEmpty()).andReturn();
        MvcResult replay = mvc.perform(post(COURSES + "/" + id + ARCHIVE).header(AUTH, a)
                .header(KEY, "course-archive").header(MATCH, "\"input-2\"")
                .contentType(MediaType.APPLICATION_JSON).content(archive)).andExpect(status().isOk()).andReturn();
        assertThat(replay.getResponse().getContentAsString())
                    .isEqualTo(archived.getResponse().getContentAsString());
        mvc.perform(get(COURSES).header(AUTH, a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
        mvc.perform(get(COURSES + "?archived=true").header(AUTH, a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id").value(id));
    }

    @Test
    void rejectsInvalidInputAndStaleMutationWithoutChangingVersion() throws Exception {
        String token = user();
        profile(token);
        mvc.perform(post(COURSES).header(AUTH, token).header(KEY, "bad-color")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Course\",\"color\":\"blue\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath(CODE_ERROR_PATH).value("VALIDATION_FAILED"));
        mvc.perform(post(COURSES).header(AUTH, token).header(KEY, "unknown")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Course\",\"color\":\"#123456\",\"ownerId\":1}"))
                .andExpect(status().isBadRequest());
        MvcResult created = mvc.perform(post(COURSES).header(AUTH, token).header(KEY, "valid")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Course\",\"color\":\"#123456\"}"))
                .andExpect(status().isCreated()).andReturn();
        long id = mapper.readTree(created.getResponse().getContentAsString()).path(DATA_FIELD).path("id").asLong();
        mvc.perform(patch(COURSES + "/" + id).header(AUTH, token).header(KEY, "stale")
                .header(MATCH, "\"input-0\"").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Changed\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath(CODE_ERROR_PATH).value("STALE_INPUT"));
        mvc.perform(patch(COURSES + "/" + id).header(AUTH, token).header(KEY, "missing-precondition")
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Changed\"}"))
                .andExpect(status().isPreconditionRequired());
        mvc.perform(get(COURSES + "/" + id).header(AUTH, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Course"));
        assertThat(jdbc.queryForObject("SELECT input_version FROM student_profile WHERE user_id = "
                + "(SELECT owner_id FROM course WHERE id = " + id + ")", Long.class)).isEqualTo(1L);
    }

    @Test
    void receiptFailureRollsBackCourseAndOwnerVersion() throws Exception {
        String token = user();
        profile(token);
        doThrow(new IllegalStateException("simulated receipt failure")).when(receipts).save(any());
        try {
            mvc.perform(post(COURSES).header(AUTH, token).header(KEY, "rollback")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"Rollback\",\"color\":\"#4765BC\"}"))
                    .andExpect(status().isInternalServerError());
        } finally {
            reset(receipts);
        }
        mvc.perform(get(COURSES).header(AUTH, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
        mvc.perform(get(PROFILE).header(AUTH, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.inputVersion").value(0));
    }

    @Test
    void changedImpactRejectsFingerprintAndReplayDoesNotConsultProvider() throws Exception {
        String token = user();
        profile(token);
        MvcResult created = mvc.perform(post(COURSES).header(AUTH, token).header(KEY, "impact-create")
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Impact\",\"color\":\"#4765BC\"}"))
                .andExpect(status().isCreated()).andReturn();
        long id = mapper.readTree(created.getResponse().getContentAsString()).path(DATA_FIELD).path("id").asLong();
        try {
            doReturn(new CourseArchiveImpactReader.Dependencies(List.of(11L), List.of(11L), List.of(), false))
                    .when(impactReader).read(anyLong(), anyLong());
            MvcResult preview = mvc.perform(get(COURSES + "/" + id + "/archive-impact").header(AUTH, token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.linkedTaskIds[0]").value(11)).andReturn();
            String fingerprint = mapper.readTree(preview.getResponse().getContentAsString())
                    .path(DATA_FIELD).path("confirmationFingerprint").asText();
            String body = "{\"confirm\":true,\"confirmationFingerprint\":\"" + fingerprint + "\"}";
            doReturn(new CourseArchiveImpactReader.Dependencies(List.of(11L), List.of(11L), List.of(), true))
                    .when(impactReader).read(anyLong(), anyLong());
            mvc.perform(post(COURSES + "/" + id + ARCHIVE).header(AUTH, token).header(KEY, "blocked")
                    .header(MATCH, INPUT_ONE).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isConflict()).andExpect(jsonPath(CODE_ERROR_PATH)
                            .value("ARCHIVE_CONFIRMATION_REQUIRED"));
            doReturn(new CourseArchiveImpactReader.Dependencies(List.of(12L), List.of(12L), List.of(), false))
                    .when(impactReader).read(anyLong(), anyLong());
            mvc.perform(post(COURSES + "/" + id + ARCHIVE).header(AUTH, token).header(KEY, "changed")
                    .header(MATCH, INPUT_ONE).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isConflict()).andExpect(jsonPath(CODE_ERROR_PATH)
                            .value("ARCHIVE_CONFIRMATION_REQUIRED"));
            doReturn(new CourseArchiveImpactReader.Dependencies(List.of(11L), List.of(11L), List.of(), false))
                    .when(impactReader).read(anyLong(), anyLong());
            MvcResult archived = mvc.perform(post(COURSES + "/" + id + ARCHIVE).header(AUTH, token)
                    .header(KEY, "success").header(MATCH, INPUT_ONE)
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk()).andReturn();
            doThrow(new AppException(HttpStatus.SERVICE_UNAVAILABLE, "ARCHIVE_IMPACT_UNAVAILABLE", "unavailable"))
                    .when(impactReader).read(anyLong(), anyLong());
            MvcResult replay = mvc.perform(post(COURSES + "/" + id + ARCHIVE).header(AUTH, token)
                    .header(KEY, "success").header(MATCH, INPUT_ONE)
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk()).andReturn();
            assertThat(replay.getResponse().getContentAsString())
                    .isEqualTo(archived.getResponse().getContentAsString());
            assertThat(jdbc.queryForObject("SELECT input_version FROM student_profile WHERE user_id = "
                    + "(SELECT owner_id FROM course WHERE id = ?)", Long.class, id)).isEqualTo(2L);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM command_receipt WHERE operation = 'COURSE_ARCHIVE' "
                    + "AND owner_id = (SELECT owner_id FROM course WHERE id = ?)", Long.class, id)).isEqualTo(1L);
        } finally {
            reset(impactReader);
        }
    }

    @Test
    void providerFailureAfterMutationRollsBackArchiveVersionAndReceipt() throws Exception {
        String token = user();
        profile(token);
        MvcResult created = mvc.perform(post(COURSES).header(AUTH, token).header(KEY, "rollback-create")
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Rollback\",\"color\":\"#4765BC\"}"))
                .andExpect(status().isCreated()).andReturn();
        long id = mapper.readTree(created.getResponse().getContentAsString()).path(DATA_FIELD).path("id").asLong();
        MvcResult preview = mvc.perform(get(COURSES + "/" + id + "/archive-impact").header(AUTH, token))
                .andExpect(status().isOk()).andReturn();
        String fingerprint = mapper.readTree(preview.getResponse().getContentAsString())
                .path(DATA_FIELD).path("confirmationFingerprint").asText();
        try {
            doThrow(new AppException(HttpStatus.SERVICE_UNAVAILABLE, "ARCHIVE_IMPACT_UNAVAILABLE", "unavailable"))
                    .when(taskArchive).archiveUnfinished(anyLong(), anyLong(), any());
            mvc.perform(post(COURSES + "/" + id + ARCHIVE).header(AUTH, token).header(KEY, "rollback-archive")
                    .header(MATCH, INPUT_ONE).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"confirm\":true,\"confirmationFingerprint\":\"" + fingerprint + "\"}"))
                    .andExpect(status().isServiceUnavailable());
            assertThat(jdbc.queryForObject("SELECT archived_at FROM course WHERE id = ?", java.sql.Timestamp.class, id))
                    .isNull();
            assertThat(jdbc.queryForObject("SELECT input_version FROM student_profile WHERE user_id = "
                    + "(SELECT owner_id FROM course WHERE id = ?)", Long.class, id)).isEqualTo(1L);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM command_receipt WHERE operation = 'COURSE_ARCHIVE' "
                    + "AND owner_id = (SELECT owner_id FROM course WHERE id = ?)", Long.class, id)).isZero();
        } finally {
            reset(taskArchive);
        }
    }

    private String user() throws Exception {
        String name = "w3_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("username", name, "password", PASSWORD,
                        "confirmPassword", PASSWORD)))).andExpect(status().isCreated());
        MvcResult login = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("username", name, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        String accessToken = mapper.readTree(login.getResponse().getContentAsString())
                .path(DATA_FIELD).path("accessToken").asText();
        return "Bearer " + accessToken;
    }

    private void profile(String token) throws Exception {
        mvc.perform(post(PROFILE).header(AUTH, token).header(KEY, "profile")
                .contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"W3 test student\"}"))
                .andExpect(status().isCreated());
    }
}
