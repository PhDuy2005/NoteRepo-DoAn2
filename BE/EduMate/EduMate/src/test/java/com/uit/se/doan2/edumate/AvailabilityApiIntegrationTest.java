package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.availability.repository.ManualOverrideAuditRepository;
import com.uit.se.doan2.edumate.profile.repository.CommandReceiptRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AvailabilityApiIntegrationTest {
    private static final String AUTHORIZATION = "Authorization";
    private static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    private static final String IF_MATCH = "If-Match";
    private static final String VERSION_ZERO = "\"input-0\"";
    private static final String VERSION_ONE = "\"input-1\"";
    private static final String PROFILE = "/api/v1/profile";
    private static final String URL = "/api/v1/availability/blocks";
    private static final String PASSWORD = "test-password-with-length";
    private static final byte[] KEY = new byte[32];
    static {
        new java.security.SecureRandom().nextBytes(KEY);
    }
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @MockitoSpyBean private ManualOverrideAuditRepository audits;
    @MockitoSpyBean private CommandReceiptRepository receipts;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        String url = System.getenv("DB_URL");
        if (url == null || !url.matches("jdbc:mysql://(127\\.0\\.0\\.1|localhost):[0-9]+/"
                + "(app_test|edumate_test)(\\?.*)?")) {
            throw new IllegalStateException("Expected isolated local test database");
        }
        registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(KEY));
        registry.add("BOOTSTRAP_ADMIN_USERNAME", () -> "should_not_exist");
        registry.add("BOOTSTRAP_ADMIN_PASSWORD", () -> PASSWORD);
    }

    @Test
    void conflictConfirmationReplayOwnershipAndArchive() throws Exception {
        String a = user();
        String b = user();
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        mvc.perform(get(URL).header(AUTHORIZATION, b)).andExpect(status().isNotFound());
        profile(a);
        profile(b);
        String first = "{\"title\":\"L?p h?c\",\"kind\":\"WEEKLY\",\"weekday\":1,"
                + "\"startMinute\":540,\"endMinute\":660}";
        MvcResult created = mvc.perform(post(URL).header(AUTHORIZATION, a).header(IDEMPOTENCY_KEY, "first")
                .header(IF_MATCH, VERSION_ZERO).contentType(MediaType.APPLICATION_JSON).content(first))
                .andExpect(status().isCreated()).andReturn();
        long id = mapper.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();
        String overlap = "{\"title\":\"Kh?c\",\"kind\":\"ONE_OFF\",\"localDate\":\"2027-01-04\","
                + "\"startMinute\":600,\"endMinute\":720}";
        MvcResult conflict = mvc.perform(post(URL).header(AUTHORIZATION, a).header(IDEMPOTENCY_KEY, "warning")
                .header(IF_MATCH, VERSION_ONE).contentType(MediaType.APPLICATION_JSON).content(overlap))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("BUSY_CONFLICT"))
                .andExpect(jsonPath("$.error.details.conflicts[0].id").value(id)).andReturn();
        String fp = mapper.readTree(conflict.getResponse().getContentAsString())
                .path("error").path("details").path("confirmationFingerprint").asText();
        String confirmed = overlap.substring(0, overlap.length() - 1)
                + ",\"confirmBusyOverlap\":true,\"confirmationFingerprint\":\"" + fp + "\"}";
        mvc.perform(post(URL).header(AUTHORIZATION, a).header(IDEMPOTENCY_KEY, "confirmed")
                .header(IF_MATCH, VERSION_ONE).contentType(MediaType.APPLICATION_JSON).content(confirmed))
                .andExpect(status().isCreated());
        MvcResult replay = mvc.perform(post(URL).header(AUTHORIZATION, a).header(IDEMPOTENCY_KEY, "first")
                .header(IF_MATCH, VERSION_ZERO).contentType(MediaType.APPLICATION_JSON).content(first))
                .andExpect(status().isCreated()).andReturn();
        assertThat(replay.getResponse().getContentAsString()).isEqualTo(created.getResponse().getContentAsString());
        mvc.perform(delete(URL + "/" + id).header(AUTHORIZATION, b).header(IDEMPOTENCY_KEY, "other")
                .header(IF_MATCH, VERSION_ZERO)).andExpect(status().isNotFound());
        mvc.perform(delete(URL + "/" + id).header(AUTHORIZATION, a).header(IDEMPOTENCY_KEY, "delete")
                .header(IF_MATCH, "\"input-2\"")).andExpect(status().isNoContent());
        mvc.perform(delete(URL + "/" + id).header(AUTHORIZATION, a).header(IDEMPOTENCY_KEY, "delete")
                .header(IF_MATCH, "\"input-2\"")).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/availability/slots?weekStart=2027-01-04").header(AUTHORIZATION, a))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.availableMinutes").value(6600))
                .andExpect(jsonPath("$.data.sleepStartMinute").value(1380));
    }

    @Test
    void profileAndAvailabilityWritesSerializeOnOwner() throws Exception {
        String token = user();
        profile(token);
        var gate = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var profileWrite = pool.submit(() -> {
                gate.await();
                return mvc.perform(patch(PROFILE).header(AUTHORIZATION, token)
                        .header(IF_MATCH, VERSION_ZERO).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"T?n m?i\"}")).andReturn().getResponse().getStatus();
            });
            var busyWrite = pool.submit(() -> {
                gate.await();
                return mvc.perform(post(URL).header(AUTHORIZATION, token).header(IDEMPOTENCY_KEY, "race")
                        .header(IF_MATCH, VERSION_ZERO).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"B?n\",\"kind\":\"WEEKLY\",\"weekday\":2,"
                                + "\"startMinute\":600,\"endMinute\":660}"))
                        .andReturn().getResponse().getStatus();
            });
            gate.countDown();
            assertThat(java.util.List.of(profileWrite.get(), busyWrite.get())).contains(409)
                    .anyMatch(code -> code == 200 || code == 201);
        }
        mvc.perform(get(PROFILE).header(AUTHORIZATION, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.inputVersion").value(1));
    }

    @Test
    void failedReceiptRollsBackBlockAndVersion() throws Exception {
        String token = user();
        profile(token);
        String body = "{\"title\":\"B?n\",\"kind\":\"WEEKLY\",\"weekday\":2,"
                + "\"startMinute\":600,\"endMinute\":660}";
        mvc.perform(post(URL).header(AUTHORIZATION, token).header(IDEMPOTENCY_KEY, "initial")
                .header(IF_MATCH, VERSION_ZERO).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        MvcResult warning = mvc.perform(post(URL).header(AUTHORIZATION, token).header(IDEMPOTENCY_KEY, "warning")
                .header(IF_MATCH, VERSION_ONE).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict()).andReturn();
        String fp = mapper.readTree(warning.getResponse().getContentAsString())
                .path("error").path("details").path("confirmationFingerprint").asText();
        String confirmed = body.substring(0, body.length() - 1)
                + ",\"confirmBusyOverlap\":true,\"confirmationFingerprint\":\"" + fp + "\"}";
        int receiptsBefore = countReceipts();
        int auditsBefore = countAudits();
        doThrow(new IllegalStateException("simulated receipt failure")).when(receipts).save(any());
        try {
            mvc.perform(post(URL).header(AUTHORIZATION, token).header(IDEMPOTENCY_KEY, "rollback")
                    .header(IF_MATCH, VERSION_ONE).contentType(MediaType.APPLICATION_JSON).content(confirmed))
                    .andExpect(status().isInternalServerError());
        } finally {
            reset(receipts);
        }
        verify(audits).save(any());
        assertThat(countReceipts()).isEqualTo(receiptsBefore);
        assertThat(countAudits()).isEqualTo(auditsBefore);
        mvc.perform(get(URL).header(AUTHORIZATION, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        mvc.perform(get(PROFILE).header(AUTHORIZATION, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.inputVersion").value(1));
    }

    @Test
    void failedAuditRollsBackConfirmedBlockAndVersion() throws Exception {
        String token = user();
        profile(token);
        String body = "{\"title\":\"B?n\",\"kind\":\"WEEKLY\",\"weekday\":2,"
                + "\"startMinute\":600,\"endMinute\":660}";
        mvc.perform(post(URL).header(AUTHORIZATION, token).header(IDEMPOTENCY_KEY, "initial")
                .header(IF_MATCH, VERSION_ZERO).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        MvcResult warning = mvc.perform(post(URL).header(AUTHORIZATION, token).header(IDEMPOTENCY_KEY, "warning")
                .header(IF_MATCH, VERSION_ONE).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict()).andReturn();
        String fp = mapper.readTree(warning.getResponse().getContentAsString())
                .path("error").path("details").path("confirmationFingerprint").asText();
        String confirmed = body.substring(0, body.length() - 1)
                + ",\"confirmBusyOverlap\":true,\"confirmationFingerprint\":\"" + fp + "\"}";
        int receiptsBefore = countReceipts();
        int auditsBefore = countAudits();
        doThrow(new IllegalStateException("simulated audit failure")).when(audits).save(any());
        try {
            mvc.perform(post(URL).header(AUTHORIZATION, token).header(IDEMPOTENCY_KEY, "confirmed")
                    .header(IF_MATCH, VERSION_ONE).contentType(MediaType.APPLICATION_JSON).content(confirmed))
                    .andExpect(status().isInternalServerError());
        } finally {
            reset(audits);
        }
        assertThat(countReceipts()).isEqualTo(receiptsBefore);
        assertThat(countAudits()).isEqualTo(auditsBefore);
        mvc.perform(get(URL).header(AUTHORIZATION, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        mvc.perform(get(PROFILE).header(AUTHORIZATION, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.inputVersion").value(1));
    }

    private int countReceipts() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM command_receipt", Integer.class);
    }

    private int countAudits() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM manual_override_audit", Integer.class);
    }

    private String user() throws Exception {
        String name = "w2_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("username", name, "password", PASSWORD,
                        "confirmPassword", PASSWORD)))).andExpect(status().isCreated());
        MvcResult result = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("username", name, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        String accessToken = mapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();
        return "Bearer " + accessToken;
    }
    private void profile(String token) throws Exception {
        mvc.perform(post(PROFILE).header(AUTHORIZATION, token).header(IDEMPOTENCY_KEY, "profile")
                .contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"Sinh vi?n gi? l?p\"}"))
                .andExpect(status().isCreated());
    }
}
