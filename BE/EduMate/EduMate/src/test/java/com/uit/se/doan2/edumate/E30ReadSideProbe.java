package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.InetSocketAddress;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

import com.sun.net.httpserver.HttpServer;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Test-only, synchronous request probe. Never enable on a shared MySQL server. */
final class E30ReadSideProbe {
    enum Endpoint { EXPLANATION, REVISION }
    enum Sample { MAIN, NEGATIVE_CONTROL }

    private static final Object SERVER_LOCK = new Object();
    private static String observedServerUuid;
    private static long observedLogRows;
    private static final Pattern WRITE = Pattern.compile(
            "(?is)^\\s*(?:/\\*.*?\\*/\\s*)*(INSERT|UPDATE|DELETE|REPLACE|CREATE|ALTER|DROP|TRUNCATE|"
            + "RENAME|GRANT|REVOKE|LOAD|CALL)\\b.*");
    private static final Pattern SELECT = Pattern.compile("(?is)^\\s*(?:/\\*.*?\\*/\\s*)*SELECT\\b.*");
    /** One loopback provider per test context. The native worker fixture also counts its HTTP handler. */
    static final class Witness {
        final AtomicInteger calls = new AtomicInteger();
        private HttpServer server;

        void register(DynamicPropertyRegistry registry) {
            if (!"true".equals(System.getenv("W10_READ_AUDIT"))) {
                return;
            }
            verifyDeclaredServer();
            try {
                server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
                server.createContext("/", exchange -> {
                    calls.incrementAndGet();
                    exchange.sendResponseHeaders(400, -1);
                    exchange.close();
                });
                server.start();
            } catch (java.io.IOException failure) {
                throw new IllegalStateException("Cannot start provider witness", failure);
            }
            registry.add("edumate.planning.provider", () -> "openai");
            registry.add("edumate.planning.endpoint", this::endpoint);
            registry.add("edumate.planning.model", () -> "w10-fixture");
            registry.add("edumate.planning.api-key", () -> "fixture");
            registry.add("edumate.planning.max-repairs", () -> 0);
        }

        String endpoint() {
            return "http://127.0.0.1:" + server.getAddress().getPort();
        }

        void stop() {
            if (server != null) {
                server.stop(0);
                server = null;
            }
        }
    }

    private final Witness witness;
    private long lastSelects;
    private final MockMvc mvc;
    private final JdbcTemplate jdbc;
    private final Environment environment;
    private final EntityManagerFactory entityManagerFactory;
    private final Object[] spies;
    private final boolean enabled;
    private int explanationRequests;
    private int revisionRequests;
    private long writes;
    private long flushes;
    private long entityWrites;

    E30ReadSideProbe(MockMvc mvc, JdbcTemplate jdbc, Environment environment,
            EntityManagerFactory entityManagerFactory, boolean enabled, Witness witness, Object... spies) {
        this.mvc = mvc;
        this.jdbc = jdbc;
        this.environment = environment;
        this.entityManagerFactory = entityManagerFactory;
        this.enabled = enabled;
        this.witness = witness;
        this.spies = spies.clone();
        if (enabled && (spies.length != 4 || entityManagerFactory == null || witness == null)) {
            throw new IllegalArgumentException(
                    "Audit requires HTTP witness, Hibernate, provider and three strategy spies");
        }
    }

    MvcResult perform(MockHttpServletRequestBuilder request, int expected, Endpoint endpoint) throws Exception {
        return perform(request, expected, endpoint, Sample.MAIN);
    }

    MvcResult perform(MockHttpServletRequestBuilder request, int expected, Endpoint endpoint, Sample sample)
            throws Exception {
        return perform(request, expected, endpoint, sample, (result, evidence) -> { });
    }

    @FunctionalInterface
    interface Observation {
        void add(MvcResult result, Map<String, Object> evidence) throws Exception;
    }

    long lastSelects() {
        return lastSelects;
    }

    MvcResult perform(MockHttpServletRequestBuilder request, int expected, Endpoint endpoint, Sample sample,
            Observation observation) throws Exception {
        if (endpoint == null) {
            throw new IllegalArgumentException("Endpoint is required");
        }
        if (sample == null) {
            throw new IllegalArgumentException("Sample is required");
        }
        if (!enabled) {
            return mvc.perform(request).andExpect(status().is(expected)).andReturn();
        }
        synchronized (SERVER_LOCK) {
            verifyIsolatedServer(jdbc, environment);
            assertThat(environment.getProperty("edumate.planning.endpoint")).isEqualTo(witness.endpoint());
            clearInvocations(spies);
            int outboundBefore = witness.calls.get();
            Map<String, TableFingerprint> beforeTables = databaseFingerprint(jdbc);
            MvcResult[] result = new MvcResult[1];
            var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
            boolean previouslyEnabled = statistics.isStatisticsEnabled();
            long observed;
            long requestFlushes;
            long requestEntityWrites;
            try {
                statistics.setStatisticsEnabled(true);
                long beforeFlush = statistics.getFlushCount();
                long beforeWrites = statistics.getEntityInsertCount() + statistics.getEntityUpdateCount()
                        + statistics.getEntityDeleteCount();
                var counts = capture(jdbc, environment, () -> result[0] = mvc.perform(request).andReturn());
                observed = counts.writes();
                lastSelects = counts.selects();
                requestFlushes = statistics.getFlushCount() - beforeFlush;
                requestEntityWrites = statistics.getEntityInsertCount() + statistics.getEntityUpdateCount()
                        + statistics.getEntityDeleteCount() - beforeWrites;
            } finally {
                statistics.setStatisticsEnabled(previouslyEnabled);
            }
            Map<String, TableFingerprint> afterTables = databaseFingerprint(jdbc);
            boolean databaseChanged = !beforeTables.equals(afterTables);
            if (endpoint == Endpoint.EXPLANATION) {
                explanationRequests++;
            } else if (endpoint == Endpoint.REVISION) {
                revisionRequests++;
            }
            writes += observed;
            flushes += requestFlushes;
            entityWrites += requestEntityWrites;
            long providerCalls = mockingDetails(spies[0]).getInvocations().size();
            long strategyCalls = 0;
            for (int i = 1; i < spies.length; i++) {
                strategyCalls += mockingDetails(spies[i]).getInvocations().size();
            }
            int outbound = witness.calls.get() - outboundBefore;
            var evidence = new LinkedHashMap<String, Object>(Map.of(
                    "endpoint", endpoint.name(), "sample", sample.name(),
                    "providerInteractions", providerCalls, "sqlWrites", observed,
                    "strategyInteractions", strategyCalls, "entityWrites", requestEntityWrites,
                    "dbChanged", databaseChanged, "outboundRequests", outbound,
                    "http", result[0].getResponse().getStatus(), "flushes", requestFlushes));
            observation.add(result[0], evidence);
            E30SideEffectEvidence.record(evidence);
            assertThat(outbound).as("Configured provider HTTP requests").isZero();
            System.out.printf("E30_READ endpoint=%s sample=%s http=%d sql_writes=%d "
                    + "hibernate_flushes=%d hibernate_entity_writes=%d provider_interactions=%d "
                    + "db_changed=%s%n",
                    endpoint, sample, result[0].getResponse().getStatus(), observed,
                    requestFlushes, requestEntityWrites, providerCalls, databaseChanged);
            assertThat(observed).as("SQL writes within the full request").isZero();
            assertThat(requestEntityWrites).as("Hibernate entity writes within the full request").isZero();
            assertThat(databaseChanged).as("Committed database fingerprint across request").isFalse();
            verifyNoInteractions(spies);
            assertThat(result[0].getResponse().getStatus()).isEqualTo(expected);
            return result[0];
        }
    }

    /** Run outside Q with a harmless rolled-back write, to validate the recorder. */
    void verifyWriteControl(CheckedAction control) throws Exception {
        if (!enabled) {
            throw new IllegalStateException("Control requires audit mode");
        }
        synchronized (SERVER_LOCK) {
            verifyIsolatedServer(jdbc, environment);
            long controlWrites = capture(jdbc, environment, control).writes();
            System.out.printf("E30_READ_CONTROL type=jdbc_write sql_writes=%d%n", controlWrites);
            assertThat(controlWrites)
                    .as("intentional write must be detected").isPositive();
        }
    }

    int explanationRequests() {
        return explanationRequests;
    }

    int revisionRequests() {
        return revisionRequests;
    }

    long writes() {
        return writes;
    }

    long flushes() {
        return flushes;
    }

    long entityWrites() {
        return entityWrites;
    }

    static void verifyIsolatedServer(JdbcTemplate jdbc, Environment environment) throws Exception {
        String url = System.getenv("DB_URL");
        String expectedUuid = System.getenv("W10_READ_AUDIT_SERVER_UUID");
        verifyDeclaredServer();
        try (var connection = jdbc.getDataSource().getConnection()) {
            IsolatedTestDatasource.verify(url, environment.getProperty("spring.datasource.url"),
                    connection.getMetaData().getURL(), connection.getCatalog());
        }
        String version = jdbc.queryForObject("SELECT VERSION()", String.class);
        if (version == null || !version.startsWith("8.4.")) {
            throw new IllegalStateException("Audit requires MySQL 8.4");
        }
        if (!expectedUuid.equalsIgnoreCase(jdbc.queryForObject("SELECT @@server_uuid", String.class))) {
            throw new IllegalStateException("Audit server UUID mismatch");
        }
        assertThat(jdbc.queryForObject("SELECT @@GLOBAL.general_log", Integer.class)).isZero();
        long count = jdbc.queryForObject("SELECT COUNT(*) FROM mysql.general_log", Long.class);
        if (observedServerUuid == null) {
            assertThat(count).as("Audit requires an initially empty log table").isZero();
            observedServerUuid = expectedUuid;
        } else {
            assertThat(expectedUuid).as("One server per audit JVM").isEqualToIgnoringCase(observedServerUuid);
            assertThat(count).as("Log table changed outside this audit").isEqualTo(observedLogRows);
        }
    }

    static void verifyDeclaredServer() {
        if (!"true".equals(System.getenv("W10_READ_AUDIT"))
                || !"true".equals(System.getenv("W10_READ_AUDIT_EXCLUSIVE"))
                || !isExplicitLocalServer(System.getenv("DB_URL"), System.getenv("W10_READ_AUDIT_DB_URL"),
                System.getenv("W10_READ_AUDIT_SERVER_UUID"))) {
            throw new IllegalStateException("Audit requires an explicitly identified local app_test server");
        }
    }

    private static boolean isExplicitLocalServer(String url, String expectedUrl, String expectedUuid) {
        return url != null && url.equals(expectedUrl)
                && url.matches("jdbc:mysql://(127\\.0\\.0\\.1|localhost):[0-9]+/app_test(\\?.*)?")
                && expectedUuid != null && expectedUuid.matches("[0-9a-fA-F-]{36}");
    }

    /** Fail closed when any base table lacks a supported checksum. Values are never printed. */
    static Map<String, TableFingerprint> databaseFingerprint(JdbcTemplate jdbc) {
        List<String> names = jdbc.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema=DATABASE() "
                + "AND table_type='BASE TABLE' ORDER BY table_name", String.class);
        if (names.isEmpty()) {
            throw new IllegalStateException("No base tables available for database fingerprint");
        }
        Map<String, TableFingerprint> fingerprint = new TreeMap<>();
        for (String name : names) {
            String table = "`" + name.replace("`", "``") + "`";
            Long rowCount = jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
            Long checksum = jdbc.queryForObject("CHECKSUM TABLE " + table, (result, row) -> {
                long value = result.getLong(2);
                return result.wasNull() ? null : value;
            });
            if (rowCount == null || checksum == null) {
                throw new IllegalStateException("Database fingerprint unsupported");
            }
            fingerprint.put(name, new TableFingerprint(rowCount, checksum));
        }
        return fingerprint;
    }

    static SqlCounts capture(JdbcTemplate jdbc, Environment environment, CheckedAction action) throws Exception {
        verifyIsolatedServer(jdbc, environment);
        String output = jdbc.queryForObject("SELECT @@GLOBAL.log_output", String.class);
        Timestamp start = jdbc.queryForObject("SELECT NOW(6)", Timestamp.class);
        try {
            jdbc.execute("SET GLOBAL log_output='TABLE'");
            jdbc.execute("SET GLOBAL general_log=ON");
            action.run();
        } finally {
            jdbc.execute("SET GLOBAL general_log=OFF");
            jdbc.execute("SET GLOBAL log_output='" + output.replace("'", "''") + "'");
            observedLogRows = jdbc.queryForObject("SELECT COUNT(*) FROM mysql.general_log", Long.class);
        }
        List<String> statements = jdbc.queryForList(
                "SELECT argument FROM mysql.general_log WHERE event_time>=? "
                + "AND command_type IN ('Query','Execute')", String.class, start);
        return new SqlCounts(statements.stream().filter(E30ReadSideProbe::isWrite).count(),
                statements.stream().filter(sql -> SELECT.matcher(sql).matches()).count());
    }

    static boolean isWrite(String statement) {
        return statement != null && WRITE.matcher(statement).matches();
    }

    record SqlCounts(long writes, long selects) { }
    record TableFingerprint(long rows, long checksum) { }

    @FunctionalInterface
    interface CheckedAction { void run() throws Exception; }
}
