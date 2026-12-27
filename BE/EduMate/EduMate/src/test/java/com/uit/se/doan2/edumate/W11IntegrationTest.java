package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Transactional;

import com.uit.se.doan2.edumate.W11Fixtures.Case;
import com.uit.se.doan2.edumate.W11Oracle.Row;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.service.PlanningQueryService;
import com.uit.se.doan2.edumate.security.CurrentUser;

@SpringBootTest(properties = {"edumate.planning.worker-enabled=false", "edumate.planning.strategy=DETERMINISTIC"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
@EnabledIfEnvironmentVariable(named = "W11_DIR", matches = ".+")
@Transactional
class W11IntegrationTest extends W11Harness {
    private static final LocalDate WEEK = LocalDate.of(2026, 12, 14);
    private static final Instant NOW = WEEK.atTime(7, 0).atZone(ZONE).toInstant();
    static List<Case> cases() {
        return W11Fixtures.cases();
    }

    private static void freeze(String file, Object data) throws Exception {
        var path = save(file, data);
        var digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path));
        var hash = HexFormat.of().formatHex(digest);
        Files.writeString(path.resolveSibling(file + ".sha256"), hash, StandardOpenOption.CREATE_NEW);
        if ("manifest.json".equals(file)) {
            assertThat(hash).as("frozen Phase 1 corpus and expected properties")
                    .isEqualTo("ed5c1e10aab76b9e274c093d70581f1eb85778674b975a10e439161f2ca381f5");
        }
        var first = path.getParent().resolveSibling("app_test").resolve(file);
        if (!path.equals(first)) {
            assertThat(hash).as("pair mismatch %s", file)
                    .isEqualTo(Files.readString(first.resolveSibling(file + ".sha256")));
            assertThat(Files.mismatch(first, path)).isEqualTo(-1);
        }
    }

    @BeforeAll
    static void manifest() throws Exception {
        var cells = new ArrayList<List<String>>();
        int seed = 19377;
        for (String workload : List.of("C01", "C02", "C03", "C04", "C05", "C06", "C12", "Replan25")) {
            for (String budget : List.of("product", "matched")) {
                addBlock(cells, workload, budget, seed);
            }
        }
        verifyManifest(cells, seed);
    }

    private static void addBlock(List<List<String>> cells, String workload, String budget, int seed) {
        for (int rep = 1; rep <= 3; rep++) {
            for (int i = 0; i < 5; i++) {
                int e = (seed + rep + i) % 5;
                boolean product = budget.equals("product") && e != 3;
                String cohort = workload.equals("C12") ? (product ? "PERF-01" : "experimental") : "comparison";
                cells.add(List.of(workload, budget, Integer.toString(rep), "E" + e, cohort, "NOT RUN"));
            }
        }
    }

    private static void verifyManifest(List<List<String>> cells, int seed) throws Exception {
        assertThat(cells).hasSize(240).doesNotHaveDuplicates();
        assertThat(cells.stream().filter(c -> c.contains("PERF-01")).count()).isEqualTo(12);
        assertThat(cells.stream().filter(c -> c.contains("experimental")).count()).isEqualTo(18);
        freeze("manifest.json", List.of(seed, NOW, ZONE.toString(), "simulated", "E11=422/no run",
                "E07=reject 10 minute gap", cases(), cells));
    }

    private static LocalDateTime at(int minute) {
        return WEEK.atStartOfDay().plusMinutes(minute);
    }

    private static int minute(LocalDateTime time) {
        int value = Math.toIntExact(ChronoUnit.MINUTES.between(at(0), time));
        assertThat(time).isEqualTo(at(value));
        return value;
    }

    private static void verifySnapshot(Case fixture, PlanningSnapshot snapshot, List<Long> ids) {
        var input = fixture.input();
        assertThat(snapshot.dailyCapMinutes()).isEqualTo(input.cap());
        assertThat(snapshot.cutoff()).isEqualTo(at(input.cutoff()));
        assertThat(snapshot.zone()).isEqualTo(ZONE);
        assertThat(snapshot.protectedAllocations()).isEmpty();
        var busy = new BitSet(W11Oracle.WEEK);
        snapshot.unavailable().forEach(b -> busy.set(minute(b.start()), minute(b.end())));
        assertThat(busy).isEqualTo(input.unavailable());
        assertThat(snapshot.tasks()).hasSize(ids.size());
        for (var demand : input.tasks()) {
            long id = ids.get((int) demand.id() - 1);
            assertThat(snapshot.tasks()).contains(new PlanningSnapshot.TaskDemand(id, snapshot.ownerId(),
                    at(demand.deadline()), demand.importance(), demand.effort(), 0));
        }
    }

    private static void gap(PlanningSnapshot snapshot, long task, Case fixture) {
        var rows = List.of(new Row(1, 1, 480, 510, false, false), new Row(2, 1, 520, 550, false, false));
        assertThat(W11Oracle.check(fixture.input(), rows, fixture.vector()).broken()).containsExactly(7);
        var candidate = rows.stream().map(r -> new Allocation(r.id(), task, at(r.start()), at(r.end()),
                false, false)).toList();
        assertThat(PlanningEngine.validate(snapshot, candidate).violations())
                .extracting(PlanningEngine.Finding::rule).contains("BR-PLAN-007");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void generate(Case fixture) throws Exception {
        when(clock.instant()).thenReturn(NOW);
        when(clock.withZone(org.mockito.ArgumentMatchers.any())).thenReturn(Clock.fixed(NOW, ZONE));
        long owner = owner("w11-linh", fixture.input().cap(), NOW);
        long other = owner("w11-minh", 120, NOW);
        assertThat(other).isNotEqualTo(owner);
        var ids = seed(owner, fixture, WEEK);
        assertThat(ids).isSorted().doesNotHaveDuplicates();
        em.flush();
        em.clear();
        String name = fixture.name();
        var profile = profiles.get(owner);
        freeze(name + "-seed.json", List.of(owner, other, ids, profile.inputVersion(), profile.timezone(),
                profile.maxDailyMinutes(), profile.sleepStartMinute(), profile.wakeMinute(),
                profile.preferredPeriod(), profile.targetSessionMinutes(),
                availability.list(owner, WEEK).body(), tasks.list(owner, 0, 50, false, null, null, null, null).body()));
        var auth = new UsernamePasswordAuthenticationToken(new CurrentUser(owner, "w11-linh", 0), null,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));
        var response = mvc.perform(post("/api/v1/planning-runs").with(authentication(auth))
                .header("Idempotency-Key", name).contentType(MediaType.APPLICATION_JSON)
                .content("{\"weekStart\":\"2026-12-14\"}")).andReturn().getResponse();
        int status = response.getStatus();
        int count = jdbc.queryForObject("select count(*) from planning_run where owner_id=?", Integer.class, owner);
        save(name + "-admission.json", Map.of("status", status, "runs", count));
        if (name.equals("E11")) {
            assertThat(List.of(status, count)).containsExactly(422, 0);
            assertThat(JSON.readTree(response.getContentAsByteArray()).at("/error/code").asText())
                    .isEqualTo("NO_ELIGIBLE_TASKS");
            return;
        }
        assertThat(List.of(status, count)).containsExactly(202, 1);
        var claim = worker.claim();
        assertThat(claim.owner()).isEqualTo(owner);
        var capture = worker.capture(claim);
        var snapshot = capture.inputs().snapshot();
        freeze(name + "-policy.json", claim.policy());
        freeze(name + "-snapshot.json", snapshot);
        verifySnapshot(fixture, snapshot, ids);
        if (name.equals("E07")) {
            gap(snapshot, ids.getFirst(), fixture);
        }
        var result = strategy.execute(snapshot, new PlanningExecutionContext(claim.policy(), null, clock));
        var candidate = result.allocations().stream().map(a -> new Row(a.id(), ids.indexOf(a.taskId()) + 1,
                minute(a.start()), minute(a.end()), a.pinned(), a.checkedIn())).toList();
        var expected = W11Oracle.check(fixture.input(), candidate, fixture.vector());
        save(name + "-candidate.json", List.of(claim.id(), candidate, expected));
        assertThat(expected.broken()).isEmpty();
        assertThat(expected.vector()).isEqualTo(fixture.vector());
        worker.publish(claim, capture, new PlanningProvider.Result(result.allocations(), strategy.provenance()));
        em.flush();
        em.clear();
        var week = (PlanningQueryService.Week) queries.week(owner, WEEK).body();
        assertThat(week.activeRevisionId()).isNull();
        var draft = (PlanningQueryService.Revision) queries.revision(owner, week.planId(),
                week.draftRevisionId()).body();
        var rows = draft.sessions().stream().map(a -> new Row(a.logicalSessionId(), ids.indexOf(a.taskId()) + 1,
                minute(a.startAt().atZone(ZONE).toLocalDateTime()), minute(a.endAt().atZone(ZONE).toLocalDateTime()),
                a.pinned(), a.checkIn() != null)).toList();
        var actual = W11Oracle.check(fixture.input(), rows, fixture.vector());
        var warnings = draft.warnings().stream().map(PlanningQueryService.Warning::code).toList();
        save(name + "-draft.json", List.of(draft.revisionId(), rows, actual, warnings));
        assertThat(actual).isEqualTo(expected);
        assertThat(rows).usingRecursiveFieldByFieldElementComparatorIgnoringFields("id")
                .containsExactlyInAnyOrderElementsOf(candidate);
        assertThat(warnings).containsExactlyInAnyOrderElementsOf(fixture.warnings());
    }
}
