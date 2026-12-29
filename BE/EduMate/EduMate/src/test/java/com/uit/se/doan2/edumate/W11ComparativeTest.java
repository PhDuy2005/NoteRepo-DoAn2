package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.uit.se.doan2.edumate.W11ComparativeFixtures.Fixture;
import com.uit.se.doan2.edumate.W11Oracle.Demand;
import com.uit.se.doan2.edumate.W11Oracle.Input;
import com.uit.se.doan2.edumate.W11Oracle.Row;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunTerminal;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.provider.SingleAgentPlanningStrategy;
import com.uit.se.doan2.edumate.planning.provider.W11ComparativeTransport;
import com.uit.se.doan2.edumate.planning.provider.WorkflowPlanningStrategy;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService;
import com.uit.se.doan2.edumate.planning.service.PlanningQueryService;
import com.uit.se.doan2.edumate.planning.service.PlanningWorker;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions.Captured;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions.Claim;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.profile.domain.dto.request.UpdateProfileRequest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT, properties = {
        "server.port=${W11_API_PORT:0}", "server.address=127.0.0.1",
        "edumate.planning.worker-enabled=false", "edumate.planning.strategy=DETERMINISTIC",
        "app.cors.allowed-origins=${W11_UI:http://127.0.0.1:1}"
})
@EnabledIfEnvironmentVariable(named = "W11_DIR", matches = ".+")
class W11ComparativeTest extends W11Phase2Harness {
    private static final int SEED = 19377;
    private static final String PRODUCT = "product";
    private static final String C12 = "C12";
    private static final String SUCCESS = "SUCCESS";
    private static final List<PlanningStrategyType> TYPES = List.of(PlanningStrategyType.DETERMINISTIC,
            PlanningStrategyType.WORKFLOW, PlanningStrategyType.SINGLE_AGENT,
            PlanningStrategyType.MULTI_AGENT, PlanningStrategyType.MULTI_AGENT);
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired TraceRecorder defaultTrace;
    private Instant workerReturnedAt;
    private int preparationRetries;
    private final List<Long> taskIds = new ArrayList<>();
    private final List<Long> courseIds = new ArrayList<>();
    private final List<Long> setupRunIds = new ArrayList<>();

    record Cell(String id, String fixture, String mode, int repetition, String configuration,
            PlanningStrategyType requestedStrategy, String requestedBudget, String cohort, String status) {}

    record Probe(Fixture fixture, int index, int repetition) {
        Probe(Fixture fixture, int index) {
            this(fixture, index, 0);
        }

        boolean browser() {
            return repetition > 0 && fixture.id().equals(C12);
        }

        @Override
        public String toString() {
            String block = repetition > 0 ? "-product-" + repetition : "";
            return fixture.id() + block + "-E" + index;
        }
    }

    record Span(String role, String invocation, String parent, long startNs, long endNs) {
        long overlap(Span other) {
            return Math.max(0, Math.min(endNs, other.endNs) - Math.max(startNs, other.startNs));
        }
    }

    private static String username(Probe probe) {
        return ("simulated-w11-" + probe).toLowerCase(Locale.ROOT);
    }

    @BeforeAll
    static void lockMatrix() throws Exception {
        var fixtures = W11ComparativeFixtures.all();
        var cells = new ArrayList<Cell>();
        for (var fixture : fixtures) {
            for (String budget : List.of(PRODUCT, "matched")) {
                for (int rep = 1; rep <= 3; rep++) {
                    for (int i = 0; i < TYPES.size(); i++) {
                        int n = (SEED + rep + i) % TYPES.size();
                        String cohort = !fixture.id().equals(C12) ? "comparison"
                                : budget.equals(PRODUCT) && n != 3 ? "PERF-01" : "experimental";
                        String id = fixture.id() + "-" + budget + "-" + rep + "-E" + n;
                        cells.add(new Cell(id, fixture.id(), fixture.mode(), rep, "E" + n, TYPES.get(n),
                                budget, cohort, "NOT RUN"));
                    }
                }
            }
        }
        assertThat(cells.stream().map(Cell::id).toList()).hasSize(240).doesNotHaveDuplicates();
        assertThat(cells.stream().filter(c -> c.cohort().equals("PERF-01"))).hasSize(12);
        assertThat(cells.stream().filter(c -> c.cohort().equals("experimental"))).hasSize(18);
        String fixtureHash = lock("comparative-fixtures", fixtures);
        lock("comparative-manifest", new TreeMap<>(Map.of(
                "schema", 1, "seed", SEED, "fixtureHash", fixtureHash, "zone", ZONE.toString(),
                "oracle", "W11Oracle + explicit workload floors", "cells", cells, "providerModel", "pending",
                "warmUp", "separate / NOT RUN", "matchedStatus", "NOT VERIFIED",
                "offlineProbeIds", smokeProbes().map(Probe::toString).toList())));
    }

    static Stream<Probe> probes() {
        var fixtures = W11ComparativeFixtures.all();
        String selected = System.getenv("W11_COMPARATIVE_PROBE");
        if (productMatrix()) {
            return productProbes(fixtures, selected);
        }
        if (selected != null && !selected.isBlank()) {
            var matches = fixtures.stream().flatMap(f -> IntStream.range(0, TYPES.size())
                    .mapToObj(n -> new Probe(f, n))).filter(probe -> probe.toString().equals(selected)).toList();
            assertThat(matches).as("selected diagnostic").hasSize(1);
            return matches.stream();
        }
        return smokeProbes();
    }

    private static Stream<Probe> productProbes(List<Fixture> fixtures, String selected) {
        var matrix = fixtures.stream().flatMap(fixture -> IntStream.rangeClosed(1, 3).boxed()
                .flatMap(rep -> IntStream.range(0, TYPES.size())
                        .map(i -> (SEED + rep + i) % TYPES.size())
                        .mapToObj(i -> new Probe(fixture, i, rep))));
        if (selected == null || selected.isBlank()) {
            return matrix;
        }
        var matches = matrix.filter(probe -> probe.repetition() == 1
                && new Probe(probe.fixture(), probe.index()).toString().equals(selected)).toList();
        assertThat(matches).as("selected product diagnostic").hasSize(1);
        return matches.stream();
    }

    private static boolean productMatrix() {
        return "1".equals(System.getenv("W11_PRODUCT_MATRIX"));
    }

    private static Stream<Probe> smokeProbes() {
        var fixtures = W11ComparativeFixtures.all();
        return Stream.concat(fixtures.stream().map(f -> new Probe(f, 0)),
                IntStream.range(1, 5).mapToObj(n -> new Probe(fixtures.getFirst(), n)));
    }

    @AfterAll
    @SuppressWarnings("removal")
    static void releaseRehearsalGuard() throws Exception {
        if ("1".equals(System.getenv("W11_INSTALL_REHEARSAL_GUARD")) && System.getSecurityManager() != null) {
            Class.forName("W11NetworkGuard").getMethod("releaseAfterRehearsal").invoke(null);
        }
    }

    @AfterAll
    static void requirePairedSmokeParity() throws Exception {
        String selected = System.getenv("W11_COMPARATIVE_PROBE");
        if (productMatrix() || selected != null && !selected.isBlank()) {
            return;
        }
        Path directory = Path.of(System.getenv("W11_DIR"));
        for (int i = 1; i < TYPES.size(); i++) {
            assertSameArtifact(directory, "C01-E0", "C01-E" + i, "-snapshot.json");
            assertSameArtifact(directory, "C01-E0", "C01-E" + i, "-allocation-shape.json");
        }
        assertSameArtifact(directory, "C01-E3", "C01-E4", "-policy.json");
        save("comparative-parity.json", List.of("C01", "E0-E4 same snapshots and allocation shapes",
                "E3/E4 same normalized frozen policy", "PASS"));
    }

    private static void assertSameArtifact(Path directory, String left, String right, String suffix) throws Exception {
        assertThat(Files.mismatch(directory.resolve(left + suffix), directory.resolve(right + suffix)))
                .as("%s and %s %s", left, right, suffix).isEqualTo(-1L);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("probes")
    void productProbe(Probe probe) throws Exception {
        Fixture fixture = probe.fixture();
        seedWorkload(probe);
        Long activeBefore = activeForWeek();
        List<Row> base = activeBefore == null ? List.of() : draftRows(activeBefore);
        verifyProtectedFixture(fixture, base);
        var oracle = new Input(fixture.cap(), fixture.cutoff(), fixture.busy(), fixture.tasks(), base);
        assertThat(courseIds).hasSize(fixture.courses()).doesNotHaveDuplicates();
        assertThat(taskIds).isSorted().doesNotHaveDuplicates().hasSize(fixture.tasks().size());
        PlanningStrategyType requested = TYPES.get(probe.index());
        String prefix = probe.toString();
        var traceDir = Files.createDirectory(Path.of(System.getenv("W11_DIR"), prefix + "-trace"));
        var trace = new TraceRecorder(true, traceDir.toString(), Duration.ofDays(1));
        installRehearsalGuard();
        try (var transport = new W11ComparativeTransport(requested)) {
            var provider = transport.provider(trace, prefix, probe.index());
            long run;
            worker.setTraceRecorder(trace);
            try {
                run = executeProbe(probe, oracle, requested, provider, trace, transport);
            } finally {
                worker.setTraceRecorder(defaultTrace);
            }
            int expectedCalls = List.of(0, 1, 3, 6, 6).get(probe.index());
            var preparation = transport.preparation();
            preparationRetries = preparation.retries();
            if (preparationRetries > 0 || preparation.failure() != null) {
                save(prefix + "-preparation.json", preparation);
            }
            preparation.verify();
            expectedCalls += 2 * preparationRetries;
            transport.verify(expectedCalls);
            if (externalGuard()) {
                expectedCalls = transport.issuedCount();
                verifyNativeTools(traceDir);
            }
            var wireContracts = transport.wireContracts();
            if (!wireContracts.isEmpty()) {
                save(prefix + "-wire-contract.json", wireContracts);
            }
            verifyResult(probe, oracle, run, activeBefore, expectedCalls, traceDir);
        }
    }

    private long executeProbe(Probe probe, Input oracle, PlanningStrategyType requested,
            PlanningProvider provider, TraceRecorder trace, W11ComparativeTransport transport) throws Exception {
        if (probe.repetition() > 0 || externalGuard()) {
            long started = System.nanoTime();
            var anchor = at(probe.fixture().cutoff());
            when(clock.instant()).thenAnswer(invocation -> anchor.plusNanos(System.nanoTime() - started));
        }
        if (!probe.browser()) {
            Instant wallBeforeEnqueue = Instant.now();
            long run = enqueueWithPolicy(probe.fixture().mode(), probe.toString(), requested, provider);
            if (externalGuard()) {
                synchronizeAdmission(run, wallBeforeEnqueue);
            }
            bindCapture(probe, oracle, run, transport);
            process(provider, trace, probe.index() == 3);
            return run;
        }
        save(probe + "-browser-tasks.json", taskIds);
        String username = username(probe);
        String password = UUID.randomUUID().toString();
        jdbc.update("update app_user set password_hash=? where id=?", passwordEncoder.encode(password), user);
        jdbc.update("insert into user_role(user_id,role_id) select ?,id from app_role where code='USER'", user);
        var originalType = ReflectionTestUtils.getField(runs, STRATEGY);
        var originalProvider = ReflectionTestUtils.getField(runs, PROVIDER);
        ReflectionTestUtils.setField(runs, STRATEGY, requested);
        ReflectionTestUtils.setField(runs, PROVIDER, provider);
        try (var browser = W11ProductBrowser.start(probe.toString(), username, password, WEEK, at(420))) {
            long run = browser.awaitAdmission(jdbc, user);
            bindCapture(probe, oracle, run, transport);
            process(provider, trace, probe.index() == 3);
            browser.awaitRender();
            return run;
        } finally {
            ReflectionTestUtils.setField(runs, STRATEGY, originalType);
            ReflectionTestUtils.setField(runs, PROVIDER, originalProvider);
        }
    }

    private static void verifyProtectedFixture(Fixture fixture, List<Row> base) {
        var shape = base.stream().map(r -> List.of(r.task(), r.start(), r.end(), r.pin(), r.checked())).toList();
        switch (fixture.base()) {
            case "pin" -> assertThat(shape).containsExactly(List.of(1L, 480, 540, true, false));
            case "history-pin-reservation" -> assertThat(shape).containsExactly(
                    List.of(1L, 480, 540, false, true), List.of(1L, 555, 615, true, false));
            default -> assertThat(shape).isEmpty();
        }
    }

    private void seedWorkload(Probe probe) throws Exception {
        var fixture = probe.fixture();
        advance(420);
        tx.executeWithoutResult(status -> {
            user = owner(username(probe), fixture.cap(), at(420));
            profiles.patch(user, version(), new UpdateProfileRequest(Map.of("preferredPeriod", fixture.preference(),
                    "targetSessionMinutes", 60)));
            for (var busy : fixture.busy()) {
                var fields = new TreeMap<String, Object>(Map.of(TITLE, "Simulated seminar", "startMinute",
                        busy.start(), "endMinute", busy.end(), "kind", busy.weekly() ? "WEEKLY" : "ONE_OFF"));
                if (busy.weekly()) {
                    fields.put("weekday", busy.day());
                } else {
                    fields.put("localDate", WEEK.plusDays(busy.day() - 1).toString());
                }
                availability.mutate(user, "POST", null, null, "busy-" + busy.day() + "-" + busy.start(), fields);
            }
            for (int i = 1; i <= fixture.courses(); i++) {
                var course = courses.create(user, "course-" + i, Map.of("name", "Simulated seminar " + i,
                        "color", "#4765BC"));
                courseIds.add(((com.uit.se.doan2.edumate.course.service.CourseService.CourseDto) course.body()).id());
            }
        });
        if (!fixture.base().equals(W11ComparativeFixtures.NO_BASE)) {
            seedBase(fixture);
        }
        for (var demand : fixture.tasks().subList(taskIds.size(), fixture.tasks().size())) {
            createTask(demand, demand.effort());
        }
        advance(fixture.cutoff());
    }

    private void createTask(Demand demand, int effort) {
        int course = ((int) demand.id() - 1) % courseIds.size();
        var result = tasks.create(user, version(), "task-" + demand.id(),
                Map.of(TITLE, "Simulated assignment " + demand.id(), "courseId", courseIds.get(course),
                        "type", "PROJECT", "deadlineAt", at(demand.deadline()).toString(), "estimatedMinutes", effort,
                        "importance", demand.importance() / 10.0));
        taskIds.add(((com.uit.se.doan2.edumate.task.service.TaskService.Dto) result.body()).id());
    }

    private void seedBase(Fixture fixture) throws Exception {
        var first = fixture.tasks().getFirst();
        createTask(first, 60);
        task = taskIds.getFirst();
        boolean history = first.reserved() > 0;
        if (history) {
            selectedWeek = WEEK.plusWeeks(1);
            applyBaseline("other-week");
            selectedWeek = WEEK;
            changeEffort(180, "current-base-effort");
        }
        applyBaseline("current-base");
        var rows = draftRows(revision);
        assertThat(rows).hasSize(history ? 2 : 1);
        var pinned = rows.getLast();
        var session = new ManualSessionService.Input(task, at(pinned.start()), at(pinned.end()), true, false, null);
        revision = manual.edit(user, plan, revision, pinned.id(), quote(revision), "pin",
                ManualSessionService.Action.EDIT, session).revisionId();
        changeEffort(first.effort(), "target-effort");
        if (history) {
            advance(fixture.cutoff());
            http(user, command(path(revision) + SESSIONS + rows.getFirst().id() + CHECK,
                    "actual", quote(revision), DONE), 201);
        }
    }

    private void changeEffort(int effort, String key) {
        tasks.patch(user, task, version(), key, Map.of("estimatedMinutes", effort));
    }

    private void applyBaseline(String key) throws Exception {
        long run = generate(GENERATE, key);
        setupRunIds.add(run);
        revision = read(run, "SUCCEEDED").path(REVISION_ID).asLong();
        plan = week().path("planId").asLong();
        apply();
    }

    private static String quote(long id) {
        return "\"" + id + "\"";
    }

    private tools.jackson.databind.JsonNode week() throws Exception {
        return http(user, get("/api/v1/weeks/" + selectedWeek + "/plan"), 200);
    }

    private Long activeForWeek() {
        return jdbc.query("select active_revision_id from weekly_study_plan where owner_id=? and week_start=?",
                (rs, i) -> rs.getObject(1, Long.class), user, selectedWeek).stream().findFirst().orElse(null);
    }

    private List<Row> draftRows(long id) throws Exception {
        var api = JSON.convertValue(http(user, get(path(id)), 200), PlanningQueryService.Revision.class);
        assertThat(api.revisionId()).isEqualTo(id);
        var rows = api.sessions().stream().map(a -> new Row(a.logicalSessionId(), taskAlias(a.taskId()),
                minute(a.startAt()), minute(a.endAt()), a.pinned(), a.checkIn() != null)).toList();
        var stored = jdbc.query("select p.logical_session_id,p.task_id,p.start_at,p.end_at,p.pinned,"
                + "exists(select 1 from session_check_in c where c.owner_id=p.owner_id and c.plan_id=p.plan_id "
                + "and c.logical_session_id=p.logical_session_id) checked "
                + "from plan_session p where owner_id=? and plan_id=? and revision_id=? order by start_at",
                (rs, i) -> new Row(rs.getLong(1), taskAlias(rs.getLong(2)),
                        minute(rs.getTimestamp(3).toInstant()), minute(rs.getTimestamp(4).toInstant()),
                        rs.getBoolean(5), rs.getBoolean(6)), user, plan, id);
        assertThat(rows).containsExactlyElementsOf(stored);
        return rows;
    }

    private int taskAlias(long id) {
        int index = taskIds.indexOf(id);
        assertThat(index).isNotNegative();
        return index + 1;
    }

    private long enqueueWithPolicy(String mode, String key, PlanningStrategyType type, PlanningProvider provider)
            throws Exception {
        var originalType = ReflectionTestUtils.getField(runs, STRATEGY);
        var originalProvider = ReflectionTestUtils.getField(runs, PROVIDER);
        try {
            ReflectionTestUtils.setField(runs, STRATEGY, type);
            ReflectionTestUtils.setField(runs, PROVIDER, provider);
            return enqueue(mode, key, 202).path(RUN_ID).asLong();
        } finally {
            ReflectionTestUtils.setField(runs, STRATEGY, originalType);
            ReflectionTestUtils.setField(runs, PROVIDER, originalProvider);
        }
    }

    private void bindCapture(Probe probe, Input oracle, long run, W11ComparativeTransport transport) {
        doAnswer(invocation -> {
            Claim claim = invocation.getArgument(0);
            Captured captured = (Captured) invocation.callRealMethod();
            assertThat(claim.id()).isEqualTo(run);
            assertThat(claim.owner()).isEqualTo(user);
            assertThat(claim.policy().strategy()).isEqualTo(TYPES.get(probe.index()));
            assertThat(captured.mode()).isEqualTo(probe.fixture().mode());
            var snapshot = captured.inputs().snapshot();
            assertThat(snapshot.weekStart()).isEqualTo(WEEK);
            assertThat(snapshot.ownerId()).isEqualTo(user);
            witnessSnapshot(probe, oracle, snapshot, claim);
            transport.prepare(snapshot);
            return captured;
        }).when(worker).capture(any());
    }

    private void witnessSnapshot(Probe probe, Input oracle, PlanningSnapshot snapshot, Claim claim)
            throws Exception {
        PlanningRunPolicy policy = claim.policy();
        assertThat(snapshot.dailyCapMinutes()).isEqualTo(oracle.cap());
        assertThat(snapshot.cutoff().truncatedTo(ChronoUnit.MINUTES))
                .isEqualTo(WEEK.atStartOfDay().plusMinutes(oracle.cutoff()));
        assertThat(snapshot.zone()).isEqualTo(ZONE);
        assertThat(snapshot.preferredPeriod()).isEqualTo(probe.fixture().preference());
        assertThat(snapshot.preferredDurationMinutes()).isEqualTo(60);
        var busy = new BitSet(W11Oracle.WEEK);
        snapshot.unavailable().forEach(b -> busy.set(localMinute(b.start()), localMinute(b.end())));
        assertThat(busy).isEqualTo(oracle.unavailable());
        var demands = snapshot.tasks().stream().map(t -> List.of(taskAlias(t.id()), localMinute(t.deadline()),
                t.importance(), t.remainingMinutes(), t.reservedOtherWeeksMinutes())).toList();
        assertThat(demands).containsExactlyInAnyOrderElementsOf(oracle.tasks().stream()
                .map(t -> List.of((int) t.id(), t.deadline(), t.importance(), t.effort() - t.actual(), t.reserved()))
                .toList());
        var protectedRows = snapshot.protectedAllocations().stream().map(a -> new Row(a.id(), taskAlias(a.taskId()),
                localMinute(a.start()), localMinute(a.end()), a.pinned(), a.checkedIn())).toList();
        assertThat(protectedRows).containsExactlyInAnyOrderElementsOf(oracle.active());
        assertThat(Duration.between(policy.acceptedAt(), policy.computeDeadline())).isEqualTo(Duration.ofSeconds(55));
        assertThat(Duration.between(policy.acceptedAt(), policy.executionDeadline())).isEqualTo(Duration.ofSeconds(60));
        String snapshotHash = lock(probe + "-snapshot", List.of(snapshot.rulesVersion(), ZONE.toString(),
                oracle.cap(), oracle.cutoff(), snapshot.preferredPeriod(), snapshot.preferredDurationMinutes(),
                busy.toLongArray(), demands, protectedRows, snapshot.preservedOverrideOrigins()));
        var policyLock = new TreeMap<String, Object>(JSON.convertValue(policy,
                new tools.jackson.core.type.TypeReference<Map<String, Object>>() {}));
        for (String dynamic : List.of("acceptedAt", "computeDeadline", "executionDeadline", "routeIdentity")) {
            policyLock.remove(dynamic);
        }
        String policyHash = lock(probe + "-policy", policyLock);
        save(probe + "-captured.json", Map.of("runId", claim.id(),
                "snapshotHash", snapshotHash, "policyHash", policyHash, "policy", policy));
    }

    private static int localMinute(java.time.LocalDateTime time) {
        return Math.toIntExact(Duration.between(WEEK.atStartOfDay(), time).toMinutes());
    }

    private void process(PlanningProvider provider, TraceRecorder trace, boolean serial) {
        var multi = W11ComparativeTransport.multi(provider, trace, serial);
        var strategies = List.of(strategy, new WorkflowPlanningStrategy(provider),
                new SingleAgentPlanningStrategy(provider, trace), multi);
        var runner = new PlanningWorker(worker, provider, clock, List.copyOf(strategies), trace);
        try {
            runner.poll();
            workerReturnedAt = clock.instant();
        } finally {
            runner.shutdown();
            multi.shutdown();
        }
    }

    private void verifyResult(Probe probe, Input oracle, long run, Long previous, int calls, Path directory)
            throws Exception {
        var receipt = read(run, "SUCCEEDED");
        long draft = receipt.path(REVISION_ID).asLong();
        var week = week();
        plan = week.path("planId").asLong();
        assertThat(week.path("draftRevisionId").asLong()).isEqualTo(draft);
        assertThat(active()).isEqualTo(previous);
        var rows = draftRows(draft);
        var verdict = W11Oracle.check(oracle, rows, probe.fixture().floor());
        lock(probe + "-oracle", List.of(run, draft, oracle, probe.fixture().floor(), rows, verdict));
        assertThat(verdict.broken()).as("oracle verdict %s, rows %s", verdict, rows).isEmpty();
        assertThat(verdict.vector()).isEqualTo(probe.fixture().floor());
        var terminal = JSON.readValue(jdbc.queryForObject(TERMINAL, String.class, run), PlanningRunTerminal.class);
        var type = TYPES.get(probe.index());
        assertThat(terminal.outcome()).isEqualTo(SUCCESS);
        assertThat(terminal.actualStrategy()).isEqualTo(type);
        if (probe.index() >= 3) {
            assertThat(terminal.delegations()).isEqualTo(3 + preparationRetries);
            assertThat(terminal.modelCalls()).isEqualTo(calls);
        }
        verifyTrace(probe, run, directory);
        if (probe.repetition() > 0) {
            verifyProductIsolation(probe, run, draft);
            var evidence = new W11ProductWitness.Run(run, draft, calls, terminal, directory, workerReturnedAt);
            W11ProductWitness.record(probe, oracle, rows, verdict, evidence, jdbc);
        }
        lock(probe + "-allocation-shape", rows.stream()
                .map(r -> List.of(r.task(), r.start(), r.end(), r.pin(), r.checked())).toList());
        String scope = externalGuard() ? "external guard T06-SOL-01"
                : probe.repetition() > 0 ? "offline product" : "offline diagnostic";
        save(probe + "-result.json", Map.ofEntries(Map.entry("scope", scope),
                Map.entry("probeId", probe.toString()), Map.entry("runId", run), Map.entry("draftRevisionId", draft),
                Map.entry("setupRunIds", setupRunIds), Map.entry("requestedStrategy", type),
                Map.entry("actualStrategy", terminal.actualStrategy()), Map.entry("requestedBudget", PRODUCT),
                Map.entry("actualBudget", PRODUCT), Map.entry("executionOutcome", terminal.outcome()),
                Map.entry("scriptCalls", calls), Map.entry("terminal", terminal)));
    }

    private void verifyProductIsolation(Probe probe, long run, long draft) throws Exception {
        long outsider = tx.execute(status -> owner("outsider-" + username(probe), 180, at(420)));
        http(outsider, get(RUNS + "/" + run), 404);
        http(outsider, get(path(draft)), 404);
    }

    private void synchronizeAdmission(long run, Instant wallBeforeEnqueue) throws Exception {
        var policy = JSON.readValue(jdbc.queryForObject("select policy_json from planning_run where id=?",
                String.class, run), PlanningRunPolicy.class);
        Path directory = Path.of(System.getenv("W11_DIR"));
        save("native-accepted.json", Map.of("runId", run, "fixtureAcceptedAt", policy.acceptedAt(),
                "wallBeforeEnqueue", wallBeforeEnqueue, "wallAfterEnqueue", Instant.now()));
        long until = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (!Files.exists(directory.resolve("native-accepted.ack")) && System.nanoTime() < until) {
            Thread.sleep(20);
        }
        assertThat(Files.exists(directory.resolve("native-accepted.ack"))).as("guard admission ACK").isTrue();
    }

    @SuppressWarnings("removal")
    private static void installRehearsalGuard() throws Exception {
        if ("1".equals(System.getenv("W11_INSTALL_REHEARSAL_GUARD"))) {
            assertThat(System.getenv("W11_EXTERNAL_REHEARSAL")).isEqualTo("1");
            var guard = (SecurityManager) Class.forName("W11NetworkGuard").getConstructor().newInstance();
            System.setSecurityManager(guard);
        }
    }

    private static boolean externalGuard() {
        return System.getenv("W11_EXTERNAL_GUARD_URL") != null;
    }

    private static void verifyNativeTools(Path directory) throws Exception {
        List<Path> traces;
        try (var files = Files.list(directory)) {
            traces = files.filter(p -> p.toString().endsWith(".jsonl")).toList();
        }
        assertThat(traces).hasSize(1);
        var events = Files.readAllLines(traces.getFirst()).stream().map(JSON::readTree)
                .filter(event -> "tool_call".equals(event.path("type").asString())
                        && "success".equals(event.path("status").asString()))
                .map(event -> event.path("tool").asString()).toList();
        assertThat(events).contains("validate_plan", "submit_plan");
        assertThat(events.indexOf("validate_plan")).isLessThan(events.indexOf("submit_plan"));
    }

    private void verifyTrace(Probe probe, long run, Path directory) throws Exception {
        if (probe.index() < 3) {
            return;
        }
        List<Path> traces;
        try (var files = Files.list(directory)) {
            traces = files.filter(p -> p.toString().endsWith(".jsonl")).toList();
        }
        assertThat(traces).hasSize(1);
        var spans = Files.readAllLines(traces.getFirst()).stream().map(JSON::readTree)
                .filter(event -> "transport_span".equals(event.path("type").asString()))
                .peek(event -> assertThat(event.path("status").asString()).isEqualTo("completed"))
                .map(event -> new Span(event.path("role").asString(), event.path("invocation_id").asString(),
                        event.path("parent_id").asString(), event.path("start_ns").asLong(),
                        event.path("end_ns").asLong())).toList();
        long overlap = SpanValidator.validateSpans(spans, externalGuard(), probe.index() == 4, preparationRetries);
        save(probe + "-overlap.json", Map.of("runId", run, "spans", spans,
                "pairedBatches", 1, "overlapNs", overlap));
    }

    static long validateSpans(List<Span> spans, boolean online, boolean parallel) {
        return SpanValidator.validateSpans(spans, online, parallel, 0);
    }

    static final class SpanValidator {
        static long validateSpans(List<Span> spans, boolean online, boolean parallel, int retries) {
            assertThat(retries).isBetween(0, 1);
            for (Span span : spans) {
                assertThat(span.role()).isIn("planner", "critic", "supervisor");
                assertThat(span.invocation()).isNotBlank();
                assertThat(span.endNs()).isGreaterThan(span.startNs());
            }
            var groups = spans.stream().filter(span -> span.role().equals("planner"))
                    .collect(java.util.stream.Collectors.groupingBy(Span::invocation));
            assertThat(groups).hasSize(2 + retries);
            var planners = groups.values().stream()
                    .map(group -> group.stream().sorted(java.util.Comparator.comparingLong(Span::startNs)).toList())
                    .sorted(java.util.Comparator.comparingLong(group -> group.getFirst().startNs())).toList();
            for (var group : planners) {
                if (!online) {
                    assertThat(group).hasSize(1);
                }
                assertThat(group.stream().map(Span::parent).distinct()).hasSize(1);
                for (int i = 1; i < group.size(); i++) {
                    assertThat(group.get(i - 1).endNs()).isLessThanOrEqualTo(group.get(i).startNs());
                }
            }
            var critics = spans.stream().filter(span -> span.role().equals("critic")).toList();
            var supervisor = spans.stream().filter(span -> span.role().equals("supervisor"))
                    .sorted(java.util.Comparator.comparingLong(Span::startNs)).toList();
            assertThat(critics).hasSize(1);
            assertThat(supervisor).hasSize(3 + retries);
            var supervisorIds = supervisor.stream().map(Span::invocation).toList();
            assertThat(planners.stream().map(group -> group.getFirst().invocation()).toList())
                    .doesNotContainAnyElementsOf(supervisorIds);
            assertThat(critics.getFirst().invocation()).isNotIn(supervisorIds);
            Span critic = critics.getFirst();
            var batch = supervisor.get(1 + retries);
            for (int i = 0; i <= retries; i++) {
                var preparation = planners.get(i);
                assertThat(preparation.getFirst().parent()).isEqualTo(supervisor.get(i).invocation());
                assertThat(preparation.getFirst().invocation()).isNotEqualTo(critic.invocation());
                assertThat(preparation.getFirst().startNs()).isGreaterThanOrEqualTo(supervisor.get(i).endNs());
                assertThat(preparation.getLast().endNs()).isLessThanOrEqualTo(supervisor.get(i + 1).startNs());
            }
            var repair = planners.getLast();
            assertThat(repair.getFirst().parent()).isNotBlank().isEqualTo(critic.parent())
                    .isEqualTo(batch.invocation());
            assertThat(repair.getFirst().invocation()).isNotEqualTo(critic.invocation());
            for (Span child : Stream.concat(repair.stream(), critics.stream()).toList()) {
                assertThat(child.startNs()).isGreaterThanOrEqualTo(batch.endNs());
                assertThat(child.endNs()).isLessThanOrEqualTo(supervisor.getLast().startNs());
            }
            long overlap = repair.stream().mapToLong(span -> span.overlap(critic)).sum();
            if (parallel) {
                assertThat(overlap).isPositive();
            } else {
                assertThat(repair.getLast().endNs()).isLessThanOrEqualTo(critic.startNs());
                assertThat(overlap).isZero();
            }
            return overlap;
        }
    }

    private static String lock(String name, Object value) throws Exception {
        var file = save(name + ".json", value);
        byte[] digestBytes = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file));
        String digest = HexFormat.of().formatHex(digestBytes);
        Files.writeString(file.resolveSibling(name + ".sha256"), digest, StandardOpenOption.CREATE_NEW);
        return digest;
    }
}
