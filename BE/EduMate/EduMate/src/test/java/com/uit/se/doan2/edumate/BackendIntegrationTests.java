package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.SignedJWT;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.security.CurrentUser;
import com.uit.se.doan2.edumate.user.domain.dto.request.RegisterRequest;
import com.uit.se.doan2.edumate.user.service.UserService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BackendIntegrationTests {
    private static final String PASSWORD = "test-password-with-length";
    private static final String AUTH = "/api/v1/auth";
    private static final String USERNAME = "username";
    private static final String REGISTER = "/register";
    private static final String ERROR_CODE = "$.error.code";
    private static final String PASSWORD_FIELD = "password";
    private static final String SESSION_USER = "session_user";
    private static final String ACCOUNT = "/account";
    private static final String AUTHORIZATION = "Authorization";
    private static final String BEARER = "Bearer ";
    private static final String LOGIN = "/login";
    private static final String REFRESH = "/refresh";
    private static final String SESSION_HEADER = "X-Edumate-Session";
    private static final String REFRESH_COOKIE = "edumate_refresh";
    private static final String VERSION = "ver";
    private static final String MANAGED_USER = "managed_user";
    private static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    private static final String IF_MATCH = "If-Match";
    private static final String USERS = "/api/v1/users";
    private static final byte[] KEY = new byte[32];

    static {
        new java.security.SecureRandom().nextBytes(KEY);
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper mapper;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PasswordEncoder encoder;
    @Autowired
    private UserService users;
    @Autowired
    private ApplicationContext context;

    @DynamicPropertySource
    static void isolatedConfiguration(DynamicPropertyRegistry registry) {
        String url = System.getenv("DB_URL");
        if (url == null || !url.matches("jdbc:mysql://(127\\.0\\.0\\.1|localhost):[0-9]+/"
                + "(app_test|edumate_test)(\\?.*)?")) {
            throw new IllegalStateException("Tests require a local isolated app_test or edumate_test database");
        }
        registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(KEY));
        registry.add("BOOTSTRAP_ADMIN_USERNAME", () -> "should_not_exist");
        registry.add("BOOTSTRAP_ADMIN_PASSWORD", () -> PASSWORD);
    }

    @BeforeEach
    void cleanIsolatedDatabase() {
        SecurityContextHolder.clearContext();
        try (Connection connection = jdbc.getDataSource().getConnection()) {
            assertEffectiveDatasourceIsIsolated(connection);
            deleteIfTableExists(connection, "planning_run_replan_signal");
            deleteIfTableExists(connection, "weekly_replan_signal_ack");
            deleteIfTableExists(connection, "session_check_in");
            deleteIfTableExists(connection, "weekly_progress_snapshot");
            deleteIfTableExists(connection, "planning_run");
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("UPDATE weekly_study_plan SET active_revision_id=NULL, draft_revision_id=NULL");
                statement.executeUpdate("UPDATE plan_session SET override_origin_allocation_id=NULL");
                statement.executeUpdate("UPDATE plan_revision SET base_active_revision_id=NULL");
            }
            deleteIfTableExists(connection, "plan_warning");
            deleteIfTableExists(connection, "plan_session");
            deleteIfTableExists(connection, "study_session");
            deleteIfTableExists(connection, "plan_revision");
            deleteIfTableExists(connection, "weekly_study_plan");
            deleteIfTableExists(connection, "manual_override_audit");
            deleteIfTableExists(connection, "busy_block");
            deleteIfTableExists(connection, "academic_task");
            deleteIfTableExists(connection, "course");
            deleteIfTableExists(connection, "command_receipt");
            deleteIfTableExists(connection, "student_profile");
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("DELETE FROM user_role");
                statement.executeUpdate("DELETE FROM app_user");
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Refusing fixture cleanup: could not safely clean "
                    + "the isolated test database", exception);
        }
    }

    /** Validate the connection Spring will actually use, not only DB_URL before overrides. */
    private void assertEffectiveDatasourceIsIsolated(Connection connection) throws SQLException {
        String configuredUrl = System.getenv("DB_URL");
        if (!isAllowedTestUrl(configuredUrl)) {
            throw new IllegalStateException("Refusing fixture cleanup: DB_URL must target "
                    + "local app_test or edumate_test");
        }
        String effectiveUrl = connection.getMetaData().getURL();
        String catalog = connection.getCatalog();
        String configuredCatalog = configuredCatalog(configuredUrl);
        if (!isAllowedTestUrl(effectiveUrl) || !sameEndpoint(configuredUrl, effectiveUrl)
                || !List.of("app_test", "edumate_test").contains(catalog)
                || !configuredCatalog.equals(catalog)) {
            throw new IllegalStateException("Refusing fixture cleanup: effective Spring datasource is not "
                    + "the configured local test database");
        }
    }

    private boolean isAllowedTestUrl(String url) {
        return url != null && url.matches("jdbc:mysql://(127\\.0\\.0\\.1|localhost):[0-9]+/"
                + "(app_test|edumate_test)(\\?.*)?");
    }

    private String configuredCatalog(String url) {
        return url.substring(url.indexOf('/', "jdbc:mysql://".length()) + 1).split("[?/]", 2)[0];
    }

    private boolean sameEndpoint(String expected, String actual) {
        return expected.split("\\?", 2)[0].equals(actual.split("\\?", 2)[0]);
    }

    private void deleteIfTableExists(Connection connection, String table) throws SQLException {
        try (var lookup = connection.prepareStatement("SELECT COUNT(*) FROM information_schema.tables "
                + "WHERE table_schema = DATABASE() AND table_name = ?")) {
            lookup.setString(1, table);
            try (var result = lookup.executeQuery()) {
                result.next();
                if (result.getInt(1) > 0) {
                    try (var statement = connection.createStatement()) {
                        statement.executeUpdate("DELETE FROM " + table);
                    }
                }
            }
        }
    }

    @Test
    void migrationsSeedRolesAndRegistrationStoresOnlyHash() throws Exception {
        assertThat(context.containsBean("adminBootstrapService")).isFalse();
        assertThat(context.containsBean("bootstrapRunner")).isFalse();
        assertThat(jdbc.queryForList("SELECT version FROM flyway_schema_history WHERE success = 1", String.class))
                .contains("1", "2", "3", "4", "5", "6", "7", "7.1", "8", "9");
        assertThat(jdbc.queryForList("SELECT code FROM app_role ORDER BY code", String.class))
                .containsExactly("ADMIN", "USER");
        JsonNode user = register("  Mixed.User  ");
        assertThat(user.path(USERNAME).asText()).isEqualTo("mixed.user");
        assertThat(user.path("roles").toString()).isEqualTo("[\"USER\"]");
        assertThat(user.has("passwordHash")).isFalse();
        String hash = jdbc.queryForObject("SELECT password_hash FROM app_user", String.class);
        assertThat(encoder.matches(PASSWORD, hash)).isTrue();
        assertThat(Instant.parse(user.path("createdAt").asText())).isBeforeOrEqualTo(Instant.now());
    }

    @ParameterizedTest
    @ValueSource(strings = {"roles", "enabled", "passwordHash", "tokenVersion", "admin"})
    void registrationRejectsUnknownOrPrivilegedFields(String field) throws Exception {
        Map<String, Object> body = registration("unknown_field");
        body.put(field, true);
        mvc.perform(post(AUTH + REGISTER).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body))).andExpect(status().isBadRequest())
                .andExpect(jsonPath(ERROR_CODE).value("VALIDATION_FAILED"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM app_user", Integer.class)).isZero();
    }

    @Test
    void invalidPasswordsAndDuplicateNormalizationAreRejected() throws Exception {
        for (String password : List.of("short", "ÃƒÂ§Ã¢â‚¬Â¢Ã…â€™".repeat(25))) {
            Map<String, Object> body = registration("invalid_password");
            body.put(PASSWORD_FIELD, password);
            body.put("confirmPassword", password);
            mvc.perform(post(AUTH + REGISTER).contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(body))).andExpect(status().isBadRequest());
        }
        Map<String, Object> mismatch = registration("mismatch");
        mismatch.put("confirmPassword", PASSWORD + "x");
        mvc.perform(post(AUTH + REGISTER).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(mismatch))).andExpect(status().isBadRequest());
        register("duplicate");
        mvc.perform(post(AUTH + REGISTER).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(registration(" DUPLICATE "))))
                .andExpect(status().isConflict()).andExpect(jsonPath(ERROR_CODE).value("USERNAME_TAKEN"));
    }

    @Test
    void concurrentDuplicateCreatesExactlyOneUser() throws Exception {
        List<Integer> results = simultaneous(() -> mvc.perform(post(AUTH + REGISTER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(registration("concurrent"))))
                .andReturn().getResponse().getStatus());
        assertThat(results).containsExactlyInAnyOrder(201, 409);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM app_user", Integer.class)).isEqualTo(1);
    }

    @Test
    void loginAccountAndAllSessionLogoutUseRealBearerTokens() throws Exception {
        JsonNode user = register(SESSION_USER);
        String first = login(SESSION_USER);
        String second = login(SESSION_USER);
        SignedJWT signed = SignedJWT.parse(first);
        assertThat(signed.getJWTClaimsSet().getSubject()).isEqualTo(user.path("id").asText());
        assertThat(signed.getJWTClaimsSet().getAudience()).containsExactly("edumate-test-api");
        assertThat(signed.getJWTClaimsSet().getClaims()).doesNotContainKeys("roles", PASSWORD_FIELD, "passwordHash");
        mvc.perform(get(AUTH + ACCOUNT).header(AUTHORIZATION, BEARER + first))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.username").value(SESSION_USER))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().doesNotExist("Set-Cookie"));
        mvc.perform(post(AUTH + "/logout").header(AUTHORIZATION, BEARER + first))
                .andExpect(status().isNoContent());
        for (String token : List.of(first, second)) {
            assertUnauthenticated(token);
        }
        mvc.perform(get(AUTH + ACCOUNT).header(AUTHORIZATION, BEARER + login(SESSION_USER)))
                .andExpect(status().isOk());
    }

    @Test
    void invalidCredentialsHaveEquivalentErrors() throws Exception {
        register("disabled_user");
        jdbc.update("UPDATE app_user SET enabled = false");
        List<String> errors = new ArrayList<>();
        for (String username : List.of("disabled_user", "absent_user")) {
            MvcResult result = mvc.perform(post(AUTH + LOGIN).contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(Map.of(USERNAME, username, PASSWORD_FIELD, PASSWORD))))
                    .andExpect(status().isUnauthorized()).andReturn();
            JsonNode error = mapper.readTree(result.getResponse().getContentAsString());
            errors.add(error.path("error").path("code").asText() + error.path("message").asText());
        }
        assertThat(errors.getFirst()).isEqualTo(errors.getLast());
        mvc.perform(post(AUTH + LOGIN).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(USERNAME, "disabled_user", PASSWORD_FIELD, "wrong"))))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath(ERROR_CODE).value("INVALID_CREDENTIALS"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing-exp", "missing-iat", "missing-jti", "missing-sub", "missing-ver",
        "expired", "future-iat", "future-nbf", "issuer", "audience", "fractional-ver", "negative-ver",
        "overflow-ver", "bad-sub", "bad-jti", "long-lifetime", "wrong-key", "wrong-alg", "string-ver",
        "malformed-exp", "malformed-iat", "malformed-sub", "malformed-jti", "malformed-aud"})
    void rejectsInvalidSignedClaims(String scenario) throws Exception {
        JsonNode user = register("claims_user");
        Map<String, Object> claims = validClaims(user.path("id").asLong());
        byte[] signingKey = KEY;
        JWSAlgorithm algorithm = JWSAlgorithm.HS256;
        if (scenario.startsWith("missing-")) {
            claims.remove(scenario.substring(8));
        } else {
            switch (scenario) {
                case "expired" -> markExpired(claims);
                case "future-iat" -> claims.put("iat", Instant.now().plusSeconds(120).getEpochSecond());
                case "future-nbf" -> claims.put("nbf", Instant.now().plusSeconds(120).getEpochSecond());
                case "wrong-key" -> signingKey = new byte[32];
                case "wrong-alg" -> {
                    algorithm = JWSAlgorithm.HS384;
                    signingKey = new byte[48];
                }
                default -> mutateClaim(claims, scenario);
            }
        }
        assertUnauthenticated(sign(claims, signingKey, algorithm));
    }

    @Test
    void missingMalformedTamperedAndUnsignedTokensAreDenied() throws Exception {
        register("bad_token");
        mvc.perform(get(AUTH + ACCOUNT)).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"));
        String token = login("bad_token");
        assertUnauthenticated("malformed");
        String[] segments = token.split("\\.");
        segments[2] = (segments[2].startsWith("A") ? "B" : "A") + segments[2].substring(1);
        assertUnauthenticated(String.join(".", segments));
        String unsigned = Base64.getUrlEncoder().withoutPadding().encodeToString(
                "{\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8)) + "." + segments[1] + ".";
        assertUnauthenticated(unsigned);
    }

    @Test
    void usersCannotAccessAnyAdminEndpointIncludingOwnIdOrService() throws Exception {
        JsonNode user = register("regular_user");
        String token = login("regular_user");
        String path = USERS + "/" + user.path("id").asLong();
        mvc.perform(get(USERS).header(AUTHORIZATION, BEARER + token)).andExpect(status().isForbidden());
        mvc.perform(get(path).header(AUTHORIZATION, BEARER + token)).andExpect(status().isForbidden());
        mvc.perform(patch(path + "/status").header(AUTHORIZATION, BEARER + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isForbidden());
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new CurrentUser(user.path("id").asLong(), "regular_user", 0), null,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        try {
            assertThatThrownBy(() -> users.list(0, 20)).isInstanceOf(AccessDeniedException.class);
        } finally {
            SecurityContextHolder.clearContext();
        }
        Map<String, Object> forged = validClaims(user.path("id").asLong());
        forged.put("roles", List.of("ADMIN"));
        mvc.perform(get(USERS).header(AUTHORIZATION, BEARER + sign(forged, KEY, JWSAlgorithm.HS256)))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminPaginationStatusRevocationAndLiveRoles() throws Exception {
        long adminId = administrator("administrator");
        JsonNode user = register(MANAGED_USER);
        long userId = user.path("id").asLong();
        String adminToken = login("administrator");
        String userToken = login(MANAGED_USER);
        mvc.perform(get(USERS).header(AUTHORIZATION, BEARER + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value(adminId));
        for (String query : List.of("?page=-1", "?size=0", "?size=101", "?page=bad")) {
            mvc.perform(get(USERS + query).header(AUTHORIZATION, BEARER + adminToken))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get(USERS + "/" + userId).header(AUTHORIZATION, BEARER + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.username").value(MANAGED_USER));
        mvc.perform(get(USERS + "/999999").header(AUTHORIZATION, BEARER + adminToken))
                .andExpect(status().isNotFound());
        setStatus(adminToken, adminId, false, 403);
        long otherAdmin = administrator("other_admin");
        setStatus(adminToken, otherAdmin, false, 403);
        setStatus(adminToken, userId, false, 200);
        assertUnauthenticated(userToken);
        mvc.perform(post(AUTH + LOGIN).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(USERNAME, MANAGED_USER, PASSWORD_FIELD, PASSWORD))))
                .andExpect(status().isUnauthorized());
        setStatus(adminToken, userId, true, 200);
        assertUnauthenticated(userToken);
        login(MANAGED_USER);
        jdbc.update("DELETE FROM user_role WHERE user_id = ?", adminId);
        jdbc.update("INSERT INTO user_role SELECT ?, id FROM app_role WHERE code = 'USER'", adminId);
        mvc.perform(get(USERS).header(AUTHORIZATION, BEARER + adminToken)).andExpect(status().isForbidden());
    }

    @Test
    void concurrentLogoutAndStatusCannotRestoreTokensOrLoseVersions() throws Exception {
        administrator("race_admin");
        long userId = register("race_user").path("id").asLong();
        String admin = login("race_admin");
        String token = login("race_user");
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var logout = executor.submit(() -> {
                start.await();
                return mvc.perform(post(AUTH + "/logout").header(AUTHORIZATION, BEARER + token))
                        .andReturn().getResponse().getStatus();
            });
            var disable = executor.submit(() -> {
                start.await();
                setStatus(admin, userId, false, 200);
                return true;
            });
            start.countDown();
            int logoutStatus = logout.get(20, TimeUnit.SECONDS);
            assertThat(disable.get(20, TimeUnit.SECONDS)).isTrue();
            assertThat(logoutStatus).isIn(204, 401);
            assertThat(jdbc.queryForObject("SELECT token_version FROM app_user WHERE id = ?", Long.class, userId))
                    .isEqualTo(logoutStatus == 204 ? 2L : 1L);
        }
        assertUnauthenticated(token);
    }

    @Test
    void errorEnvelopeHeadersAndCorsAreConsistent() throws Exception {
        register("http_user");
        String token = login("http_user");
        mvc.perform(get("/missing").header(AUTHORIZATION, BEARER + token))
                .andExpect(status().isNotFound()).andExpect(jsonPath(ERROR_CODE).value("RESOURCE_NOT_FOUND"));
        mvc.perform(put(AUTH + ACCOUNT).header(AUTHORIZATION, BEARER + token))
                .andExpect(status().isMethodNotAllowed()).andExpect(header().exists("Allow"))
                .andExpect(jsonPath(ERROR_CODE).value("METHOD_NOT_ALLOWED"));
        mvc.perform(post(AUTH + REGISTER).contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.fieldErrors").isMap());
        mvc.perform(post(AUTH + REGISTER).contentType(MediaType.TEXT_PLAIN).content("invalid"))
                .andExpect(status().isUnsupportedMediaType());
        MvcResult result = mvc.perform(get(AUTH + ACCOUNT).header("X-Request-Id", "untrusted"))
                .andExpect(status().isUnauthorized()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath(ERROR_CODE).value("UNAUTHENTICATED")).andReturn();
        String requestId = result.getResponse().getHeader("X-Request-Id");
        assertThat(UUID.fromString(requestId)).isNotNull();
        assertThat(mapper.readTree(result.getResponse().getContentAsString()).path("error").path("requestId").asText())
                .isEqualTo(requestId);
        mvc.perform(options(AUTH + LOGIN).header("Origin", "https://client.example.test")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://client.example.test"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        mvc.perform(options(AUTH + REFRESH).header("Origin", "https://client.example.test")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", SESSION_HEADER))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        mvc.perform(options(AUTH + ACCOUNT).header("Origin", "https://client.example.test")
                .header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", AUTHORIZATION))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
        mvc.perform(options(AUTH + LOGIN).header("Origin", "https://evil.example.test")
                .header("Access-Control-Request-Method", "POST")).andExpect(status().isForbidden())
                .andExpect(jsonPath(ERROR_CODE).value("ACCESS_DENIED"));
    }

    @Test
    void profileReplayOwnershipVersionAndValidation() throws Exception {
        register("profile_a");
        register("profile_b");
        String a = login("profile_a");
        String b = login("profile_b");
        String url = "/api/v1/profile";
        String createKey = "create-a";
        String body = "{\"fullName\":\"Student A\",\"studentCode\":\"123\",\"major\":\"CS\"}";
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get(url).header(AUTHORIZATION, BEARER + a))
                .andExpect(status().isNotFound()).andExpect(jsonPath(ERROR_CODE).value("PROFILE_REQUIRED"));
        MvcResult created = mvc.perform(post(url).header(AUTHORIZATION, BEARER + a)
                .header(IDEMPOTENCY_KEY, createKey).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.inputVersion").value(0))
                .andExpect(jsonPath("$.data.preferredPeriod").value("ANY")).andReturn();
        mvc.perform(patch(url).header(AUTHORIZATION, BEARER + a).header(IF_MATCH, "\"input-0\"")
                .contentType(MediaType.APPLICATION_JSON).content("{\"major\":null}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.inputVersion").value(1))
                .andExpect(jsonPath("$.data.major").doesNotExist())
                .andExpect(jsonPath("$.data.studentCode").value("123"));
        MvcResult replay = mvc.perform(post(url).header(AUTHORIZATION, BEARER + a)
                .header(IDEMPOTENCY_KEY, createKey).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        assertThat(mapper.readTree(replay.getResponse().getContentAsString()))
                .isEqualTo(mapper.readTree(created.getResponse().getContentAsString()));
        mvc.perform(post(url).header(AUTHORIZATION, BEARER + a).header(IDEMPOTENCY_KEY, createKey)
                .contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"Changed\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath(ERROR_CODE).value("IDEMPOTENCY_CONFLICT"));
        for (String changed : List.of(
                "{\"fullName\":\"Student A\",\"studentCode\":\"123\",\"major\":\"CS\",\"notes\":null}",
                "{\"fullName\":\"Student A\",\"studentCode\":\"123\",\"major\":\"CS\","
                        + "\"targetSessionMinutes\":60}")) {
            mvc.perform(post(url).header(AUTHORIZATION, BEARER + a).header(IDEMPOTENCY_KEY, createKey)
                    .contentType(MediaType.APPLICATION_JSON).content(changed))
                    .andExpect(status().isConflict()).andExpect(jsonPath(ERROR_CODE).value("IDEMPOTENCY_CONFLICT"));
        }
        mvc.perform(post(url).header(AUTHORIZATION, BEARER + a).header(IDEMPOTENCY_KEY, createKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"major\":\"CS\",\"studentCode\":\"123\",\"fullName\":\"Student A\"}"))
                .andExpect(status().isCreated());
        mvc.perform(patch(url).header(AUTHORIZATION, BEARER + a).header(IF_MATCH, "\"input-1\"")
                .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":1}"))
                .andExpect(status().isBadRequest());
        for (String invalid : List.of("60.0", "\"60\"", "null", "4294967356")) {
            mvc.perform(patch(url).header(AUTHORIZATION, BEARER + a).header(IF_MATCH, "\"input-1\"")
                    .contentType(MediaType.APPLICATION_JSON).content("{\"targetSessionMinutes\":" + invalid + "}"))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(patch(url).header(AUTHORIZATION, BEARER + a).contentType(MediaType.APPLICATION_JSON)
                .content("{\"notes\":\"x\"}")).andExpect(status().isPreconditionRequired());
        mvc.perform(patch(url).header(AUTHORIZATION, BEARER + a).header(IF_MATCH, "invalid")
                .contentType(MediaType.APPLICATION_JSON).content("{\"notes\":\"x\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch(url).header(AUTHORIZATION, BEARER + a).header(IF_MATCH, "\"input-0\"")
                .contentType(MediaType.APPLICATION_JSON).content("{\"notes\":\"x\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath(ERROR_CODE).value("STALE_INPUT"));
        mvc.perform(patch(url).header(AUTHORIZATION, BEARER + a).header(IF_MATCH, "\"input-1\"")
                .contentType(MediaType.APPLICATION_JSON).content("{\"targetSessionMinutes\":29}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors.targetSessionMinutes").exists());
        mvc.perform(patch(url).header(AUTHORIZATION, BEARER + a).header(IF_MATCH, "\"input-1\"")
                .contentType(MediaType.APPLICATION_JSON).content("{\"ownerId\":1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(url).header(AUTHORIZATION, BEARER + b)).andExpect(status().isNotFound());
        administrator("profile_admin");
        mvc.perform(get(url).header(AUTHORIZATION, BEARER + login("profile_admin")))
                .andExpect(status().isForbidden());
    }

    @Test
    void profilePreferenceBounds() throws Exception {
        register("profile_bounds");
        String token = login("profile_bounds");
        String url = "/api/v1/profile";
        mvc.perform(post(url).header(AUTHORIZATION, BEARER + token).header(IDEMPOTENCY_KEY, "bounds")
                .contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"Bounds\"}"))
                .andExpect(status().isCreated());
        int version = 0;
        for (String body : List.of("{\"targetSessionMinutes\":30,\"maxDailyMinutes\":60}",
                "{\"targetSessionMinutes\":120,\"maxDailyMinutes\":720}")) {
            mvc.perform(patch(url).header(AUTHORIZATION, BEARER + token)
                    .header(IF_MATCH, "\"input-" + version++ + "\"")
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        }
        for (String body : List.of("{\"targetSessionMinutes\":29}", "{\"targetSessionMinutes\":121}",
                "{\"maxDailyMinutes\":59}", "{\"maxDailyMinutes\":721}",
                "{\"preferredPeriod\":\"NIGHT\"}")) {
            mvc.perform(patch(url).header(AUTHORIZATION, BEARER + token).header(IF_MATCH, "\"input-2\"")
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
        mvc.perform(get(url).header(AUTHORIZATION, BEARER + token))
                .andExpect(jsonPath("$.data.inputVersion").value(2))
                .andExpect(jsonPath("$.data.targetSessionMinutes").value(120))
                .andExpect(jsonPath("$.data.maxDailyMinutes").value(720));
    }

    @Test
    void profileConcurrentWritesSerialize() throws Exception {
        register("profile_race");
        String token = login("profile_race");
        String url = "/api/v1/profile";
        try (var executor = Executors.newFixedThreadPool(2)) {
            CountDownLatch start = new CountDownLatch(1);
            List<Callable<Integer>> requests = new ArrayList<>();
            for (int index = 0; index < 2; index++) {
                final String key = "race-" + index;
                requests.add(() -> {
                    start.await();
                    return mvc.perform(post(url).header(AUTHORIZATION, BEARER + token)
                            .header(IDEMPOTENCY_KEY, key).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"fullName\":\"Race\"}")).andReturn().getResponse().getStatus();
                });
            }
            var first = executor.submit(requests.get(0));
            var second = executor.submit(requests.get(1));
            start.countDown();
            assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(201, 409);
            CountDownLatch updateStart = new CountDownLatch(1);
            List<Callable<Integer>> updates = new ArrayList<>();
            for (int index = 0; index < 2; index++) {
                final String value = "note-" + index;
                updates.add(() -> {
                    updateStart.await();
                    return mvc.perform(patch(url).header(AUTHORIZATION, BEARER + token)
                            .header(IF_MATCH, "\"input-0\"").contentType(MediaType.APPLICATION_JSON)
                            .content(mapper.writeValueAsString(Map.of("notes", value))))
                            .andReturn().getResponse().getStatus();
                });
            }
            var left = executor.submit(updates.get(0));
            var right = executor.submit(updates.get(1));
            updateStart.countDown();
            assertThat(List.of(left.get(), right.get())).containsExactlyInAnyOrder(200, 409);
        }
        mvc.perform(get(url).header(AUTHORIZATION, BEARER + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.inputVersion").value(1));
    }

    private long administrator(String username) {
        users.register(new RegisterRequest(username, PASSWORD, PASSWORD));
        Long id = jdbc.queryForObject("SELECT id FROM app_user WHERE username = ?", Long.class, username);
        jdbc.update("DELETE FROM user_role WHERE user_id = ?", id);
        jdbc.update("INSERT INTO user_role SELECT ?, id FROM app_role WHERE code = 'ADMIN'", id);
        return id;
    }

    private JsonNode register(String username) throws Exception {
        MvcResult result = mvc.perform(post(AUTH + REGISTER).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(registration(username))))
                .andExpect(status().isCreated()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private Map<String, Object> registration(String username) {
        Map<String, Object> body = new HashMap<>();
        body.put(USERNAME, username);
        body.put(PASSWORD_FIELD, PASSWORD);
        body.put("confirmPassword", PASSWORD);
        return body;
    }

    private String login(String username) throws Exception {
        return sessionData(loginResult(username)).path("accessToken").asText();
    }

    private MvcResult loginResult(String username) throws Exception {
        return mvc.perform(post(AUTH + LOGIN).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(USERNAME, username, PASSWORD_FIELD, PASSWORD))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.expiresIn").value(900)).andReturn();
    }

    private JsonNode sessionData(MvcResult result) throws Exception {
        return mapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private void assertUnauthenticated(String token) throws Exception {
        mvc.perform(get(AUTH + ACCOUNT).header(AUTHORIZATION, BEARER + token))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath(ERROR_CODE).value("UNAUTHENTICATED"));
    }

    @Test
    void refreshesAnExpiredAccessTokenAndRevokesTheSessionOnReuse() throws Exception {
        long ownerId = register(SESSION_USER).path("id").asLong();
        MvcResult login = loginResult(SESSION_USER);
        JsonNode initial = sessionData(login);
        String sessionId = initial.path("sessionId").asText();
        Cookie cookie = login.getResponse().getCookie(REFRESH_COOKIE);
        assertThat(cookie).isNotNull();
        assertThat(login.getResponse().getHeader("Set-Cookie")).contains("HttpOnly", "Secure", "SameSite=Strict",
                "Path=/api/v1/auth");
        assertThat(initial.toString()).doesNotContain(cookie.getValue(), "refreshToken");

        Map<String, Object> expiredClaims = validClaims(ownerId);
        markExpired(expiredClaims);
        mvc.perform(get(AUTH + ACCOUNT).header(AUTHORIZATION, BEARER + sign(expiredClaims, KEY, JWSAlgorithm.HS256)))
                .andExpect(status().isUnauthorized()).andExpect(header().string("X-Edumate-Auth-Rejected", "1"));
        mvc.perform(post(AUTH + REFRESH).cookie(cookie)).andExpect(status().isUnauthorized());

        MvcResult refresh = mvc.perform(post(AUTH + REFRESH).cookie(cookie).header(SESSION_HEADER, sessionId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.sessionId").value(sessionId)).andReturn();
        Cookie rotated = refresh.getResponse().getCookie(REFRESH_COOKIE);
        assertThat(rotated).isNotNull();
        assertThat(rotated.getValue()).isNotEqualTo(cookie.getValue());
        String accessToken = sessionData(refresh).path("accessToken").asText();
        mvc.perform(get(AUTH + ACCOUNT).header(AUTHORIZATION, BEARER + accessToken)).andExpect(status().isOk());

        mvc.perform(post(AUTH + REFRESH).cookie(cookie).header(SESSION_HEADER, sessionId))
                .andExpect(status().isUnauthorized());
        assertUnauthenticated(accessToken);
        mvc.perform(post(AUTH + REFRESH).cookie(rotated).header(SESSION_HEADER, sessionId))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cookieLogoutRevokesRefreshAndAccessTokensWithoutAnAccessTokenInTheRequest() throws Exception {
        register(SESSION_USER);
        MvcResult login = loginResult(SESSION_USER);
        JsonNode data = sessionData(login);
        Cookie cookie = login.getResponse().getCookie(REFRESH_COOKIE);
        String sessionId = data.path("sessionId").asText();
        assertThat(cookie).isNotNull();
        mvc.perform(post(AUTH + "/logout").cookie(cookie)).andExpect(status().isUnauthorized());
        mvc.perform(post(AUTH + "/logout").cookie(cookie).header(SESSION_HEADER, sessionId))
                .andExpect(status().isNoContent())
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=0")));
        assertUnauthenticated(data.path("accessToken").asText());
        mvc.perform(post(AUTH + REFRESH).cookie(cookie).header(SESSION_HEADER, sessionId))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsExpiredRefreshTokensAndKeepsTheRefreshDeadlineAcrossRotation() throws Exception {
        register(SESSION_USER);
        MvcResult login = loginResult(SESSION_USER);
        String sessionId = sessionData(login).path("sessionId").asText();
        Cookie cookie = login.getResponse().getCookie(REFRESH_COOKIE);
        assertThat(cookie).isNotNull();
        MvcResult refresh = mvc.perform(post(AUTH + REFRESH).cookie(cookie).header(SESSION_HEADER, sessionId))
                .andExpect(status().isOk()).andReturn();
        assertThat(jdbc.queryForObject("SELECT COUNT(DISTINCT expires_at) FROM auth_refresh_token", Integer.class))
                .isEqualTo(1);
        jdbc.update("UPDATE auth_refresh_token SET expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND");
        Cookie rotated = refresh.getResponse().getCookie(REFRESH_COOKIE);
        assertThat(rotated).isNotNull();
        mvc.perform(post(AUTH + REFRESH).cookie(rotated).header(SESSION_HEADER, sessionId))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void concurrentRefreshWithTheSameCookieRotatesAtMostOnce() throws Exception {
        register(SESSION_USER);
        MvcResult login = loginResult(SESSION_USER);
        String sessionId = sessionData(login).path("sessionId").asText();
        Cookie cookie = login.getResponse().getCookie(REFRESH_COOKIE);
        assertThat(cookie).isNotNull();
        List<Integer> statuses = simultaneous(() -> mvc.perform(post(AUTH + REFRESH)
                .cookie(cookie).header(SESSION_HEADER, sessionId)).andReturn().getResponse().getStatus());
        assertThat(statuses).containsExactlyInAnyOrder(200, 401);
        assertUnauthenticated(sessionData(login).path("accessToken").asText());
    }

    private void setStatus(String token, long id, boolean enabled, int expected) throws Exception {
        mvc.perform(patch(USERS + "/" + id + "/status").header(AUTHORIZATION, BEARER + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":" + enabled + "}"))
                .andExpect(status().is(expected));
    }

    private void mutateClaim(Map<String, Object> claims, String scenario) {
        Map<String, Map.Entry<String, Object>> mutations = Map.ofEntries(
                Map.entry("issuer", Map.entry("iss", "other")),
                Map.entry("audience", Map.entry("aud", List.of("other"))),
                Map.entry("fractional-ver", Map.entry(VERSION, 0.5)),
                Map.entry("negative-ver", Map.entry(VERSION, -1)),
                Map.entry("overflow-ver", Map.entry(VERSION, new java.math.BigInteger("9223372036854775808"))),
                Map.entry("string-ver", Map.entry(VERSION, "0")),
                Map.entry("bad-sub", Map.entry("sub", "01")),
                Map.entry("bad-jti", Map.entry("jti", "bad")),
                Map.entry("long-lifetime", Map.entry("exp", Instant.now().plusSeconds(2000).getEpochSecond())),
                Map.entry("malformed-exp", Map.entry("exp", "tomorrow")),
                Map.entry("malformed-iat", Map.entry("iat", "yesterday")),
                Map.entry("malformed-sub", Map.entry("sub", List.of("1"))),
                Map.entry("malformed-jti", Map.entry("jti", 7)),
                Map.entry("malformed-aud", Map.entry("aud", 7)));
        Map.Entry<String, Object> mutation = mutations.get(scenario);
        claims.put(mutation.getKey(), mutation.getValue());
    }

    private Map<String, Object> validClaims(long id) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("iss", "edumate-test");
        claims.put("aud", List.of("edumate-test-api"));
        claims.put("sub", Long.toString(id));
        claims.put("iat", Instant.now().getEpochSecond());
        claims.put("exp", Instant.now().plusSeconds(900).getEpochSecond());
        claims.put("jti", UUID.randomUUID().toString());
        claims.put(VERSION, 0);
        return claims;
    }

    private void markExpired(Map<String, Object> claims) {
        Instant now = Instant.now();
        claims.put("iat", now.minusSeconds(1000).getEpochSecond());
        claims.put("exp", now.minusSeconds(100).getEpochSecond());
    }

    private String sign(Map<String, Object> claims, byte[] key, JWSAlgorithm algorithm) throws JOSEException {
        String payload = mapper.writeValueAsString(claims);
        JWSObject jwt = new JWSObject(new JWSHeader.Builder(algorithm).type(JOSEObjectType.JWT).build(),
                new com.nimbusds.jose.Payload(payload));
        jwt.sign(new MACSigner(key));
        return jwt.serialize();
    }

    private List<Integer> simultaneous(Callable<Integer> operation) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Integer> task = () -> {
                start.await();
                return operation.call();
            };
            var first = executor.submit(task);
            var second = executor.submit(task);
            start.countDown();
            return List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
        }
    }
}
