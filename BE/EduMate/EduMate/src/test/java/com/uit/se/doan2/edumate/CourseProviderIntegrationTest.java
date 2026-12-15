package com.uit.se.doan2.edumate;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.course.service.CourseArchiveDependencyProvider;
import com.uit.se.doan2.edumate.course.service.CourseArchiveImpactReader.Dependencies;

@SpringBootTest(properties = "edumate.course.archive-impact.session=INTEGRATED")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(CourseProviderIntegrationTest.Configuration.class)
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
class CourseProviderIntegrationTest {
    private static final String PASSWORD = "course-test-password-123";
    private static final String AUTH = "Authorization";
    private static final String COURSES = "/api/v1/courses";
    private static final byte[] JWT_KEY = new byte[32];
    static {
        new java.security.SecureRandom().nextBytes(JWT_KEY);
    }
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @MockitoSpyBean private TestTaskProvider provider;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        if (!IsolatedTestDatasource.isAllowed(System.getenv("DB_URL"))) {
            throw new IllegalStateException("Expected isolated local test database");
        }
        registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(JWT_KEY));
        registry.add("BOOTSTRAP_ADMIN_USERNAME", () -> "course_provider_test_admin_disabled");
        registry.add("BOOTSTRAP_ADMIN_PASSWORD", () -> PASSWORD);
    }

    @Test
    void realReaderUsesIntegratedProviderAndFailsClosed() throws Exception {
        String username = "provider_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String credentials = mapper.writeValueAsString(Map.of("username", username, "password", PASSWORD,
                "confirmPassword", PASSWORD));
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(credentials))
                .andExpect(status().isCreated());
        var login = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        String token = "Bearer " + mapper.readTree(login.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();
        mvc.perform(post("/api/v1/profile").header(AUTH, token).header("Idempotency-Key", "profile")
                .contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"Provider test\"}"))
                .andExpect(status().isCreated());
        var created = mvc.perform(post(COURSES).header(AUTH, token).header("Idempotency-Key", "course")
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Course\",\"color\":\"#4765BC\"}"))
                .andExpect(status().isCreated()).andReturn();
        long id = mapper.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();
        String url = COURSES + "/" + id + "/archive-impact";
        mvc.perform(get(url).header(AUTH, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.linkedTaskIds").isEmpty());
        doReturn(new Dependencies(List.of(77L), List.of(77L), List.of(), false))
                .when(provider).read(anyLong(), anyLong());
        mvc.perform(get(url).header(AUTH, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.linkedTaskIds[0]").value(77));
        doThrow(new IllegalStateException("unavailable")).when(provider).read(anyLong(), anyLong());
        mvc.perform(get(url).header(AUTH, token)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("ARCHIVE_IMPACT_UNAVAILABLE"));
        doReturn(new Dependencies(List.of(), List.of(), List.of(), false))
                .when(provider).read(anyLong(), anyLong());
        var preview = mvc.perform(get(url).header(AUTH, token)).andExpect(status().isOk()).andReturn();
        String fingerprint = mapper.readTree(preview.getResponse().getContentAsString())
                .path("data").path("confirmationFingerprint").asText();
        mvc.perform(post(COURSES + "/" + id + "/archive").header(AUTH, token)
                .header("Idempotency-Key", "archive").header("If-Match", "\"input-1\"")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"confirm\":true,\"confirmationFingerprint\":\"" + fingerprint + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.course.archivedAt").isNotEmpty());
    }

    @TestConfiguration
    static class Configuration {
        @Bean
        TestTaskProvider taskProvider() {
            return new TestTaskProvider();
        }
    }

    static class TestTaskProvider implements CourseArchiveDependencyProvider {
        @Override
        public Module module() {
            return Module.SESSION;
        }

        @Override
        public Dependencies read(long ownerId, long courseId) {
            return new Dependencies(List.of(), List.of(), List.of(), false);
        }
    }
}
