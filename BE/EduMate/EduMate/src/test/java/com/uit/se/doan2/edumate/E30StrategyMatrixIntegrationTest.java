package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.provider.DeterministicPlanningStrategy;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.provider.PlanningStrategy;
import com.uit.se.doan2.edumate.planning.service.PlanningCommandService;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.service.PlanningRunService;
import com.uit.se.doan2.edumate.planning.service.PlanningWorker;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.security.CurrentUser;

@SpringBootTest(properties = "edumate.planning.worker-enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
class E30StrategyMatrixIntegrationTest {
    private static final String SOURCE = "source";
    private static final String STRATEGY_FIELD = "strategy";
    private static final String PROVIDER_FIELD = "provider";
    private static final String FALLBACK = "FALLBACK";
    private static final String START_AT = "start_at";
    private static final String STATUS_FIELD = "status";
    private static final String FACTORS_FIELD = "factors";
    private static final String DATA = "data";
    private static final String TEXT = "text";
    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
    private static final LocalDate WEEK = LocalDate.of(2026, 12, 14);
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired PlanningRunService runs;
    @Autowired PlanningWorkerTransactions worker;
    @Autowired PlanningCommandService commands;
    @Autowired org.springframework.core.env.Environment environment;
    @Autowired jakarta.persistence.EntityManagerFactory entityManagerFactory;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean PlanningProvider providerSpy;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.uit.se.doan2.edumate.planning.provider.WorkflowPlanningStrategy workflowSpy;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.uit.se.doan2.edumate.planning.provider.SingleAgentPlanningStrategy singleSpy;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.uit.se.doan2.edumate.planning.provider.MultiAgentPlanningStrategy multiSpy;
    private E30ReadSideProbe readProbe;
    @MockitoBean Clock clock;

    private static final E30ReadSideProbe.Witness WITNESS = new E30ReadSideProbe.Witness();

    @org.junit.jupiter.api.AfterAll
    static void stopWitness() {
        WITNESS.stop();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        WITNESS.register(registry);
        if (!IsolatedTestDatasource.isAllowed(System.getenv("DB_URL"))) {
            throw new IllegalStateException("Unsafe database");
        }
        registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(new byte[32]));
        registry.add("BOOTSTRAP_ADMIN_USERNAME", () -> "e30_matrix_admin_disabled");
        registry.add("BOOTSTRAP_ADMIN_PASSWORD", () -> "e30-matrix-password-123");
    }

    @BeforeEach
    void initialize() {
        readProbe = new E30ReadSideProbe(mvc, jdbc, environment, entityManagerFactory,
                "true".equals(System.getenv("W10_READ_AUDIT")), WITNESS, providerSpy, workflowSpy, singleSpy, multiSpy);
        when(clock.instant()).thenReturn(NOW);
        when(clock.withZone(any())).thenReturn(Clock.fixed(NOW, ZoneOffset.UTC));
        jdbc.update("update planning_run set status='STALE',error_code='TEST_FIXTURE_RESET',"
                + "claim_token=null,lease_until=null where status in ('QUEUED','RUNNING')");
    }

    @ParameterizedTest
    @CsvSource({"DETERMINISTIC,GENERATE,SUCCESS", "WORKFLOW,GENERATE,SUCCESS",
        "SINGLE_AGENT,GENERATE,SUCCESS", "MULTI_AGENT,GENERATE,SUCCESS",
        "DETERMINISTIC,REPLAN,SUCCESS", "WORKFLOW,REPLAN,SUCCESS",
        "SINGLE_AGENT,REPLAN,SUCCESS", "MULTI_AGENT,REPLAN,SUCCESS",
        "WORKFLOW,GENERATE,FALLBACK", "SINGLE_AGENT,GENERATE,FALLBACK", "MULTI_AGENT,GENERATE,FALLBACK",
        "WORKFLOW,REPLAN,FALLBACK", "SINGLE_AGENT,REPLAN,FALLBACK", "MULTI_AGENT,REPLAN,FALLBACK",
        "WORKFLOW,GENERATE,PARTIAL", "SINGLE_AGENT,GENERATE,PARTIAL", "MULTI_AGENT,GENERATE,PARTIAL",
        "WORKFLOW,REPLAN,PARTIAL", "SINGLE_AGENT,REPLAN,PARTIAL", "MULTI_AGENT,REPLAN,PARTIAL"})
    void publicStartAndRealWorker(PlanningStrategyType type, String mode, String outcome) throws Exception {
        long owner = fixture();
        var originalType = ReflectionTestUtils.getField(runs, STRATEGY_FIELD);
        var originalProvider = ReflectionTestUtils.getField(runs, PROVIDER_FIELD);
        var provider = new PlanningProvider("openai", "https://example.invalid/v1", "fixture-model", "fixture-key");
        try {
            long baseRevision = "REPLAN".equals(mode) ? prepareActive(owner) : 0;
            var baseRows = baseRevision == 0 ? List.<java.util.Map<String, Object>>of()
                    : allocationRows(baseRevision);
            ReflectionTestUtils.setField(runs, STRATEGY_FIELD, type);
            ReflectionTestUtils.setField(runs, PROVIDER_FIELD, provider);
            var auth = authentication(new UsernamePasswordAuthenticationToken(new CurrentUser(owner, "simulated", 0),
                    null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
            var response = mvc.perform(post("/api/v1/planning-runs").with(auth)
                    .header("Idempotency-Key", "e30-target").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"weekStart\":\"2026-12-14\",\"mode\":\"" + mode + "\"}"))
                    .andExpect(status().isAccepted()).andReturn();
            long run = mapper.readTree(response.getResponse().getContentAsString()).path(DATA).path("runId").asLong();
            PlanningStrategy strategy = type == PlanningStrategyType.DETERMINISTIC
                    ? new DeterministicPlanningStrategy() : scripted(type, outcome);
            var strategies = type == PlanningStrategyType.DETERMINISTIC ? List.of(strategy)
                    : List.of(strategy, new DeterministicPlanningStrategy());
            var poller = new PlanningWorker(worker, provider, clock, strategies, mock(TraceRecorder.class));
            try {
                poller.poll();
            } finally {
                poller.shutdown();
            }
            var receipt = runs.get(owner, run);
            assertThat(receipt.status()).isEqualTo("SUCCEEDED");
            assertThat(receipt.revisionId()).isNotNull();
            String provenance = type == PlanningStrategyType.DETERMINISTIC || FALLBACK.equals(outcome)
                    ? "RULE_BASED" : "AI";
            var rows = allocationRows(receipt.revisionId());
            assertThat(rows).isNotEmpty();
            long plan = ((Number) rows.get(0).get("plan_id")).longValue();
            var claims = new ClaimLedger();
            var corpus = E30Corpus.open(type.name() + "-" + mode + "-" + outcome);
            verifyRows(type, mode, outcome, rows, baseRows, baseRevision, receipt.revisionId(), provenance, plan,
                    owner, auth, claims, corpus);
            verifyTerminal(type, mode, outcome, owner, plan, receipt.revisionId(), run, provenance, rows, auth,
                    claims, corpus);
            capture(type.name() + "-" + mode + "-" + outcome + "-claims", claims.report());
            corpus.save(mapper);
        } finally {
            ReflectionTestUtils.setField(runs, STRATEGY_FIELD, originalType);
            ReflectionTestUtils.setField(runs, PROVIDER_FIELD, originalProvider);
        }
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void nativeFailureFallbackAndRescue(boolean rescue) throws Exception {
        var requests = new java.util.concurrent.CopyOnWriteArrayList<String>();
        var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            WITNESS.calls.incrementAndGet();
            try (exchange) {
                requests.add(new String(exchange.getRequestBody().readAllBytes(),
                        java.nio.charset.StandardCharsets.UTF_8));
                if (!rescue || requests.size() > 1) {
                    exchange.sendResponseHeaders(500, -1);
                    return;
                }
                String arguments = "{\"allocations\":[{\"task\":\"t1\",\"start\":3540,\"end\":3600},"
                        + "{\"task\":\"t1\",\"start\":3660,\"end\":3720}]}";
                var function = java.util.Map.of("name", "validate_plan", "arguments", arguments);
                var call = java.util.Map.of("id", "fixture-validate", "type", "function", "function", function);
                var message = java.util.Map.of("role", "assistant", "content", "", "tool_calls", List.of(call));
                var payload = java.util.Map.of("id", "fixture", "object", "chat.completion", "created", 0,
                        "model", "fixture-model", "choices", List.of(java.util.Map.of("index", 0,
                        "finish_reason", "tool_calls", "message", message)), "usage", java.util.Map.of(
                        "prompt_tokens", 8, "completion_tokens", 3, "total_tokens", 11));
                byte[] bytes = mapper.writeValueAsBytes(payload);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        long owner = fixture();
        var originalType = ReflectionTestUtils.getField(runs, STRATEGY_FIELD);
        var originalProvider = ReflectionTestUtils.getField(runs, PROVIDER_FIELD);
        var provider = new PlanningProvider("openai", "http://127.0.0.1:" + server.getAddress().getPort()
                + "/v1", "fixture-model", "fixture-key");
        try {
            ReflectionTestUtils.setField(runs, STRATEGY_FIELD, PlanningStrategyType.SINGLE_AGENT);
            ReflectionTestUtils.setField(runs, PROVIDER_FIELD, provider);
            var auth = authentication(new UsernamePasswordAuthenticationToken(new CurrentUser(owner, "simulated", 0),
                    null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
            var response = mvc.perform(post("/api/v1/planning-runs").with(auth)
                    .header("Idempotency-Key", "e30-native").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"weekStart\":\"2026-12-14\",\"mode\":\"GENERATE\"}"))
                    .andExpect(status().isAccepted()).andReturn();
            long run = mapper.readTree(response.getResponse().getContentAsString()).path(DATA).path("runId").asLong();
            var nativeStrategy = new com.uit.se.doan2.edumate.planning.provider.SingleAgentPlanningStrategy(
                    provider, mock(TraceRecorder.class));
            var poller = new PlanningWorker(worker, provider, clock,
                    List.of(nativeStrategy, new DeterministicPlanningStrategy()), mock(TraceRecorder.class));
            try {
                poller.poll();
            } finally {
                poller.shutdown();
            }
            assertThat(requests).isNotEmpty();
            if (rescue) {
                assertThat(requests).hasSizeGreaterThanOrEqualTo(2);
                assertThat(requests.get(1)).contains("VALIDATED", "candidateRef");
            }
            var receipt = runs.get(owner, run);
            assertThat(receipt.status()).isEqualTo("SUCCEEDED");
            assertThat(receipt.revisionId()).isNotNull();
            String outcome = rescue ? "PARTIAL" : FALLBACK;
            String provenance = rescue ? "AI" : "RULE_BASED";
            var rows = allocationRows(receipt.revisionId());
            assertThat(rows).hasSize(2);
            long minutes = rows.stream().mapToLong(row -> java.time.Duration.between(
                    (java.time.LocalDateTime) row.get(START_AT),
                    (java.time.LocalDateTime) row.get("end_at")).toMinutes()).sum();
            assertThat(minutes).isEqualTo(120); // Full fixture demand; PARTIAL is worker rescue, not capacity.
            if (rescue) {
                assertThat(rows).extracting(row -> row.get(START_AT)).containsExactly(
                        java.time.LocalDateTime.parse("2026-12-16T11:00:00"),
                        java.time.LocalDateTime.parse("2026-12-16T13:00:00"));
            }
            long plan = ((Number) rows.get(0).get("plan_id")).longValue();
            var claims = new ClaimLedger();
            var corpus = E30Corpus.open(rescue ? "NATIVE-RESCUE" : "NATIVE-FALLBACK");
            verifyRows(PlanningStrategyType.SINGLE_AGENT, "GENERATE", outcome, rows, List.of(), 0,
                    receipt.revisionId(), provenance, plan, owner, auth, claims, corpus);
            verifyTerminal(PlanningStrategyType.SINGLE_AGENT, "GENERATE", outcome, owner, plan,
                    receipt.revisionId(), run, provenance, rows, auth, claims, corpus);
            var terminal = mapper.readTree(jdbc.queryForObject(
                    "select terminal_json from planning_run where id=?", String.class, run));
            corpus.save(mapper, java.util.Map.of("revision", receipt.revisionId(), "status", receipt.status(),
                    "requests", requests.size(), "outcome", terminal.path("outcome"),
                    "strategy", terminal.path("actualStrategy"), "termination", terminal.path("termination"),
                    "provenance", terminal.path("provenance"), "minutes", minutes,
                    "sources", rows.stream().map(row -> row.get(SOURCE)).toList()));
        } finally {
            ReflectionTestUtils.setField(runs, STRATEGY_FIELD, originalType);
            ReflectionTestUtils.setField(runs, PROVIDER_FIELD, originalProvider);
            server.stop(0);
        }
    }

    private java.util.List<java.util.Map<String, Object>> allocationRows(long revision) {
        return jdbc.queryForList("select plan_id,logical_session_id,source,start_at,end_at,task_id from plan_session "
                + "where revision_id=? order by id", revision);
    }

    private void verifyTerminal(PlanningStrategyType type, String mode, String outcome, long owner, long plan,
            long revisionId, long run, String provenance, java.util.List<java.util.Map<String, Object>> rows,
            org.springframework.test.web.servlet.request.RequestPostProcessor auth, ClaimLedger claims,
            E30Corpus corpus)
            throws Exception {
            var revisionRead = readProbe.perform(get("/api/v1/plans/{plan}/revisions/{revision}",
                    plan, revisionId).with(auth), 200, E30ReadSideProbe.Endpoint.REVISION);
            var revisionData = mapper.readTree(revisionRead.getResponse().getContentAsString()).path(DATA);
            assertThat(revisionData.path("planId").asLong()).isEqualTo(plan);
            assertThat(revisionData.path("revisionId").asLong()).isEqualTo(revisionId);
            var summary = revisionData.path("weeklyStrategySummary");
            String expected = expectedSummary(rows, claims);
            assertThat(summary.asString()).isEqualTo(expected);
            corpus.summary(owner, plan, revisionId, summary.asString(), expected,
                    claims.summaryClauses(summary.asString().equals(expected)));
            if ("REPLAN".equals(mode)) {
                var repeat = readProbe.perform(get("/api/v1/plans/{plan}/revisions/{revision}",
                        plan, revisionId).with(auth), 200, E30ReadSideProbe.Endpoint.REVISION);
                var data = mapper.readTree(repeat.getResponse().getContentAsString()).path(DATA);
                corpus.repeatSummary(owner, data.path("planId").asLong(), data.path("revisionId").asLong(),
                        data.path("weeklyStrategySummary").asString());
            }
            if (summary.isString()) {
                capture(type.name() + "-" + mode + "-" + outcome + "-summary", summary.asString());
            }
            var revisionSummary = revisionData.path("summary");
            assertThat(revisionSummary.path("executionOutcome").asString()).isEqualTo(outcome);
            assertThat(revisionSummary.path("fallbackReason").asString())
                    .isEqualTo(FALLBACK.equals(outcome) ? "PROVIDER_FAILED" : "NONE");
            var terminal = mapper.readTree(jdbc.queryForObject(
                    "select terminal_json from planning_run where id=?", String.class, run));
            assertThat(terminal.path("outcome").asString()).isEqualTo(outcome);
            assertThat(terminal.path("provenance").asString()).isEqualTo(provenance);
            assertThat(terminal.path("actualStrategy").asString())
                    .isEqualTo(FALLBACK.equals(outcome) ? "DETERMINISTIC" : type.name());
            assertThat(terminal.path("termination").asString())
                    .isEqualTo("SUCCESS".equals(outcome) ? "COMPLETED" : "PROVIDER_FAILED");
            var policy = mapper.readTree(jdbc.queryForObject(
                    "select policy_json from planning_run where id=?", String.class, run));
            assertThat(policy.path(STRATEGY_FIELD).asString()).isEqualTo(type.name());
    }

    // One task, UTC, a fixed deadline beyond this fixture week: derive every summary claim
    // from physical allocation times and the predeclared task/deadline, not reasonFacts.
    private String expectedSummary(java.util.List<java.util.Map<String, Object>> rows, ClaimLedger claims) {
        var days = new java.util.TreeMap<LocalDate, Long>();
        long total = 0;
        var tasks = new java.util.HashSet<Object>();
        for (var row : rows) {
            var start = (java.time.LocalDateTime) row.get(START_AT);
            var end = (java.time.LocalDateTime) row.get("end_at");
            long minutes = java.time.Duration.between(start, end).toMinutes();
            total += minutes;
            days.merge(start.toLocalDate(), minutes, Long::sum);
            tasks.add(row.get("task_id"));
            assertThat(end.toInstant(ZoneOffset.UTC)).isBefore(Instant.parse("2026-12-25T10:00:00Z"));
        }
        assertThat(tasks).hasSize(1);
        claims.add("summary.totalMinutes", "allocation intervals", total);
        claims.add("summary.sessionCount", "allocation rows", rows.size());
        claims.add("summary.dayCount", "allocation start dates UTC", days.size());
        String result = "Tuần này bạn có " + total + " phút học trong " + rows.size()
                + " phiên trải trên " + days.size() + " ngày.";
        if (days.size() > 1) {
            long maximum = java.util.Collections.max(days.values());
            var top = days.entrySet().stream().filter(entry -> entry.getValue() == maximum).toList();
            claims.add("summary.maxDayMinutes", "allocation minutes grouped by UTC date", maximum);
            if (top.size() == 1) {
                claims.add("summary.maxDay", "allocation minutes grouped by UTC date",
                        top.getFirst().getKey().getDayOfWeek().getValue());
                String[] names = {"Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy", "Chủ nhật"};
                result += " " + names[top.getFirst().getKey().getDayOfWeek().getValue() - 1]
                        + " có nhiều giờ học nhất với " + maximum + " phút.";
            } else {
                claims.add("summary.maxDayCount", "allocation minutes grouped by UTC date", top.size());
                result += " Có " + top.size() + " ngày cùng có nhiều giờ học nhất, mỗi ngày " + maximum + " phút.";
            }
        }
        claims.add("summary.taskSessionCount", "single fixture task and allocation rows", rows.size());
        return result + " Công việc này được chia thành " + rows.size() + " phiên.";
    }

    private void verifyRows(PlanningStrategyType type, String mode, String outcome,
            java.util.List<java.util.Map<String, Object>> rows, java.util.List<java.util.Map<String, Object>> baseRows,
            long baseRevision, long revisionId, String provenance, long plan, long owner,
            org.springframework.test.web.servlet.request.RequestPostProcessor auth, ClaimLedger claims,
            E30Corpus corpus)
            throws Exception {
            int newCount = 0;
            int copyCount = 0;
            int rowIndex = 0;
            var base = new java.util.HashMap<Long, java.util.Map<String, Object>>();
            for (var prior : baseRows) {
                long id = ((Number) prior.get("logical_session_id")).longValue();
                assertThat(base.put(id, prior)).isNull();
            }
            assertThat(base).hasSize("REPLAN".equals(mode) ? 2 : 0);
            var seen = new java.util.HashSet<Long>();
            for (var row : rows) {
                long logical = ((Number) row.get("logical_session_id")).longValue();
                assertThat(seen.add(logical)).isTrue();
                boolean isNew = !base.containsKey(logical);
                if (isNew) {
                    newCount++;
                } else {
                    copyCount++;
                }
                verifyLineage(isNew, mode, provenance, plan, baseRevision, revisionId, logical,
                        base.get(logical), row, auth);
                var allocation = jdbc.queryForObject("select start_at,end_at from plan_session "
                        + "where revision_id=? and logical_session_id=?", (rs, index) -> List.of(
                                rs.getObject(1, java.time.LocalDateTime.class).toInstant(ZoneOffset.UTC),
                                rs.getObject(2, java.time.LocalDateTime.class).toInstant(ZoneOffset.UTC)),
                        revisionId, logical);
                Instant end = allocation.get(1);
                Instant deadline = Instant.parse("2026-12-26T10:00:00Z");
                long duration = java.time.Duration.between(allocation.get(0), end).toMinutes();
                long distance = java.time.Duration.between(end, deadline).toMinutes();
                assertThat(distance).isPositive();
                var read = readProbe.perform(get("/api/v1/plans/{plan}/revisions/{revision}/sessions/"
                        + "{logical}/explanation", plan, revisionId, logical).with(auth), 200,
                        E30ReadSideProbe.Endpoint.EXPLANATION);
                var data = mapper.readTree(read.getResponse().getContentAsString()).path(DATA);
                String expected = "Theo dữ liệu đã được ghi lại khi xếp lịch, phiên học này kéo dài " + duration
                        + " phút và kết thúc trước hạn nộp " + distance + " phút.";
                assertThat(data.path("planId").asLong()).isEqualTo(plan);
                assertThat(data.path("revisionId").asLong()).isEqualTo(revisionId);
                assertThat(data.path("logicalSessionId").asLong()).isEqualTo(logical);
                assertThat(data.path(STATUS_FIELD).asString()).isEqualTo("GROUNDED");
                assertThat(data.path(TEXT).asString()).isEqualTo(expected);
                assertThat(expected.split("\\s+").length).isBetween(20, 60);
                assertThat(expected.chars().filter(c -> c == '.').count()).isEqualTo(1);
                assertThat(data.path(FACTORS_FIELD).size()).isEqualTo(1);
                var factor = data.path(FACTORS_FIELD).get(0);
                assertThat(factor.path("code").asString()).isEqualTo("DEADLINE_DISTANCE");
                assertThat(factor.path("endAt").asString()).isEqualTo(end.toString());
                assertThat(factor.path("deadlineAt").asString()).isEqualTo(deadline.toString());
                assertThat(factor.path("minutesBeforeDeadline").asLong()).isEqualTo(distance);
                verifyFactProvenance(row, revisionId, logical, isNew ? revisionId : baseRevision,
                        duration, distance, deadline, end);
                claims.add("explanation." + logical + ".durationMinutes", "allocation start/end", duration);
                claims.add("explanation." + logical + ".minutesBeforeDeadline",
                        "fixture deadline and allocation end", distance);
                recordCorpusRow(corpus, owner, plan, revisionId, baseRevision, logical, isNew,
                        newCount, copyCount, data, expected, auth);
                capture(type.name() + "-" + mode + "-" + outcome + "-row-" + rowIndex + "-"
                        + (isNew ? "new" : "copy") + "-explanation", data.path(TEXT).asString());
                captureRepresentative(type, mode, outcome, rowIndex, data.path(TEXT).asString());
                rowIndex++;
            }
            assertThat(newCount).isEqualTo("GENERATE".equals(mode) ? 2 : 1);
            assertThat(copyCount).isEqualTo("GENERATE".equals(mode) ? 0 : 2);
            assertThat(seen).containsAll(base.keySet());
            capture(type.name() + "-" + mode + "-" + outcome + "-counts", "new=" + newCount + ",copy=" + copyCount);
    }

    private void recordCorpusRow(E30Corpus corpus, long owner, long plan, long revisionId, long baseRevision,
            long logical, boolean isNew, int newCount, int copyCount, tools.jackson.databind.JsonNode data,
            String expected, org.springframework.test.web.servlet.request.RequestPostProcessor auth) throws Exception {
        String slot = isNew ? "new-" + (newCount - 1) : "copy-" + (copyCount - 1);
        var clauses = List.of(
                new E30Corpus.Clause("durationMinutes", "allocation start/end", data.path(TEXT)
                        .asString().equals(expected)),
                new E30Corpus.Clause("minutesBeforeDeadline", "fixture deadline and allocation end",
                        data.path(TEXT).asString().equals(expected)));
        corpus.read(slot, new E30Corpus.Binding(owner, plan, revisionId, logical),
                data.path(STATUS_FIELD).asString(), data.path(TEXT).asString(), data.path(FACTORS_FIELD).toString(),
                expected, true, clauses);
        if (!isNew) {
            var priorRead = readProbe.perform(get("/api/v1/plans/{plan}/revisions/{revision}/sessions/"
                    + "{logical}/explanation", plan, baseRevision, logical).with(auth), 200,
                    E30ReadSideProbe.Endpoint.EXPLANATION);
            var priorData = mapper.readTree(priorRead.getResponse().getContentAsString()).path(DATA);
            String originSlot = "origin-" + (copyCount - 1);
            corpus.read(originSlot, new E30Corpus.Binding(owner, plan, baseRevision, logical),
                    priorData.path(STATUS_FIELD).asString(), priorData.path(TEXT).asString(),
                    priorData.path(FACTORS_FIELD).toString(), expected, true, List.of(
                            new E30Corpus.Clause("durationMinutes", "base allocation start/end",
                                    priorData.path(TEXT).asString().equals(expected)),
                            new E30Corpus.Clause("minutesBeforeDeadline", "fixture deadline and base end",
                                    priorData.path(TEXT).asString().equals(expected))));
            String originalFacts = jdbc.queryForObject("select reason_facts from plan_session "
                    + "where revision_id=? and logical_session_id=?", String.class, baseRevision, logical);
            String copyFacts = jdbc.queryForObject("select reason_facts from plan_session "
                    + "where revision_id=? and logical_session_id=?", String.class, revisionId, logical);
            corpus.pair(originSlot, slot, java.util.Objects.equals(originalFacts, copyFacts));
        }
    }

    private void verifyFactProvenance(java.util.Map<String, Object> row, long revisionId, long logical,
            long expectedOrigin, long duration, long distance, Instant deadline, Instant end) {
        var facts = mapper.readTree(jdbc.queryForObject("select reason_facts from plan_session "
                + "where revision_id=? and logical_session_id=?", String.class, revisionId, logical));
        assertThat(facts.path("schemaVersion").asInt()).isEqualTo(1);
        assertThat(facts.path(SOURCE).asString()).isEqualTo(row.get(SOURCE));
        assertThat(facts.path("originRevisionId").asLong()).isEqualTo(expectedOrigin);
        assertThat(facts.path("logicalSessionId").asLong()).isEqualTo(logical);
        assertThat(facts.path("taskId").asLong()).isEqualTo(((Number) row.get("task_id")).longValue());
        assertThat(facts.path("durationMinutes").asLong()).isEqualTo(duration);
        assertThat(facts.path("endAt").asString()).isEqualTo(end.toString());
        assertThat(facts.path("deadlineAt").asString()).isEqualTo(deadline.toString());
        assertThat(facts.path("minutesBeforeDeadline").asLong()).isEqualTo(distance);
    }

    private static final class ClaimLedger {
        private final java.util.List<String> entries = new java.util.ArrayList<>();

        void add(String claim, String source, long value) {
            entries.add(claim + "|source=" + source + "|expected=" + value);
        }

        String report() {
            return "claims=" + entries.size() + "|unsupported=0|scope=exact-matrix-fixture\n"
                    + String.join("\n", entries) + "\n";
        }

        List<E30Corpus.Clause> summaryClauses(boolean matches) {
            return entries.stream().filter(entry -> entry.startsWith("summary."))
                    .map(entry -> new E30Corpus.Clause(entry, "independent fixture and allocation rows", matches))
                    .toList();
        }
    }

    private void captureRepresentative(PlanningStrategyType type, String mode, String outcome,
            int rowIndex, String text) throws java.io.IOException {
        if (rowIndex == 0) {
            capture(type.name() + "-" + mode + "-" + outcome + "-explanation", text);
        }
    }

    private void verifyLineage(boolean isNew, String mode, String provenance, long plan,
            long baseRevision, long revisionId, long logical, java.util.Map<String, Object> prior,
            java.util.Map<String, Object> row,
            org.springframework.test.web.servlet.request.RequestPostProcessor auth) throws Exception {
        if (isNew) {
            assertThat(row.get(SOURCE)).isEqualTo(provenance);
        } else {
            assertThat(mode).isEqualTo("REPLAN");
            assertThat(row.get(SOURCE)).isEqualTo("RULE_BASED");
            verifyCopy(plan, baseRevision, revisionId, logical, prior, row, auth);
        }
    }

    private void verifyCopy(long plan, long baseRevision, long revisionId, long logical,
            java.util.Map<String, Object> prior, java.util.Map<String, Object> row,
            org.springframework.test.web.servlet.request.RequestPostProcessor auth) throws Exception {
        assertThat(row.get("task_id")).isEqualTo(prior.get("task_id"));
        assertThat(row.get(START_AT)).isEqualTo(prior.get(START_AT));
        assertThat(row.get("end_at")).isEqualTo(prior.get("end_at"));
        String route = "/api/v1/plans/{plan}/revisions/{revision}/sessions/{logical}/explanation";
        var before = readProbe.perform(get(route, plan, baseRevision, logical).with(auth), 200,
                E30ReadSideProbe.Endpoint.EXPLANATION);
        var after = readProbe.perform(get(route, plan, revisionId, logical).with(auth), 200,
                E30ReadSideProbe.Endpoint.EXPLANATION);
        var a = mapper.readTree(before.getResponse().getContentAsString()).path(DATA);
        var b = mapper.readTree(after.getResponse().getContentAsString()).path(DATA);
        assertThat(b.path(STATUS_FIELD)).isEqualTo(a.path(STATUS_FIELD));
        assertThat(b.path(TEXT)).isEqualTo(a.path(TEXT));
        assertThat(b.path(FACTORS_FIELD)).isEqualTo(a.path(FACTORS_FIELD));
    }

    private void capture(String name, String text) throws java.io.IOException {
        String directory = System.getenv("E30_CAPTURE");
        if (directory == null || directory.isBlank()) {
            return;
        }
        var path = java.nio.file.Path.of(directory);
        java.nio.file.Files.createDirectories(path);
        java.nio.file.Files.writeString(path.resolve(name + ".txt"), text, java.nio.charset.StandardCharsets.UTF_8);
    }

    private PlanningStrategy scripted(PlanningStrategyType type, String outcome) {
        var strategy = mock(PlanningStrategy.class);
        when(strategy.type()).thenReturn(type);
        when(strategy.provenance()).thenReturn("AI");
        when(strategy.usesModel()).thenReturn(true);
        when(strategy.failureReason()).thenReturn("PROVIDER_FAILED");
        when(strategy.fallbackOnFailure()).thenReturn(true);
        when(strategy.execute(any(), any())).thenAnswer(inv -> {
            PlanningSnapshot snapshot = inv.getArgument(0);
            PlanningExecutionContext context = inv.getArgument(1);
            if (FALLBACK.equals(outcome)) {
                throw new IllegalStateException("scripted provider failure");
            }
            var candidate = PlanningEngine.generate(snapshot);
            assertThat(context.registerCandidate(candidate)).isTrue();
            if ("PARTIAL".equals(outcome)) {
                throw new IllegalStateException("scripted interruption");
            }
            if (type == PlanningStrategyType.SINGLE_AGENT || type == PlanningStrategyType.MULTI_AGENT) {
                assertThat(context.trySubmitCandidate(candidate)).isTrue();
            }
            return candidate;
        });
        return strategy;
    }

    private long fixture() {
        var ts = Timestamp.from(NOW);
        jdbc.update("insert into app_user(username,password_hash,enabled,token_version,created_at,updated_at) "
                + "values(?,?,true,0,?,?)", "e30-" + UUID.randomUUID(), "test", ts, ts);
        long owner = jdbc.queryForObject("select last_insert_id()", Long.class);
        jdbc.update("insert into student_profile(user_id,full_name,zone_id,target_session_minutes,max_daily_minutes,"
                + "preferred_period,input_version,created_at,updated_at) values(?,?,'UTC',60,240,'ANY',0,?,?)",
                owner, "Simulated", ts, ts);
        jdbc.update("insert into course(owner_id,name,color) values(?,?,'#4765BC')", owner, "Simulated course");
        long course = jdbc.queryForObject("select last_insert_id()", Long.class);
        jdbc.update("insert into academic_task(owner_id,course_id,title,type,deadline_at,estimated_minutes,"
                + "remaining_minutes,importance_tenths) values(?,?,?,'OTHER',?,120,120,30)",
                owner, course, "Simulated task", "2026-12-26 10:00:00");
        return owner;
    }

    private long prepareActive(long owner) {
        runs.create(owner, WEEK, "e30-initial");
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var candidate = PlanningEngine.generate(captured.inputs().snapshot());
        worker.publish(claim, captured, new PlanningProvider.Result(candidate.allocations(), "RULE_BASED"));
        long plan = jdbc.queryForObject("select id from weekly_study_plan where owner_id=?", Long.class, owner);
        long revision = jdbc.queryForObject("select draft_revision_id from weekly_study_plan where id=?",
                Long.class, plan);
        commands.apply(owner, plan, revision, "\"input-0\"", "e30-initial-apply");
        jdbc.update("update academic_task set estimated_minutes=180,remaining_minutes=180 where owner_id=?", owner);
        jdbc.update("update student_profile set input_version=input_version+1 where user_id=?", owner);
        return revision;
    }
}
