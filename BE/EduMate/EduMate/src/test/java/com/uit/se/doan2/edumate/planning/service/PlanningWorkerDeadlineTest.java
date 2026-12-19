package com.uit.se.doan2.edumate.planning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;

class PlanningWorkerDeadlineTest {
    @ParameterizedTest
    @CsvSource({"60, 25", "10, 10"})
    void configuredBudgetIsPassedToProviderAndCappedByRunDeadline(long runSeconds, long expectedSeconds) {
        var now = Instant.parse("2026-12-14T00:00:00Z");
        var week = LocalDate.of(2026, 12, 14);
        var tx = mock(PlanningWorkerTransactions.class);
        var provider = mock(PlanningProvider.class);
        var snapshot = new PlanningSnapshot(1, week, week.atStartOfDay(), ZoneOffset.UTC,
                "v1", 180, 60, "MORNING", List.of(), List.of(), List.of());
        var capture = new PlanningWorkerTransactions.Captured(
                new PlanningSnapshotService.Result(1, null, List.of(), snapshot), null);
        var claim = new PlanningWorkerTransactions.Claim(1, 1, week, "a", now.plusSeconds(runSeconds));
        when(tx.claim()).thenReturn(claim);
        when(tx.capture(any())).thenReturn(capture);
        when(provider.generate(any(), any(), isNull())).thenReturn(
                new PlanningProvider.Result(List.of(), "RULE_BASED", null, null));
        var worker = new PlanningWorker(tx, provider, Clock.fixed(now, ZoneOffset.UTC), Duration.ofSeconds(25));
        try {
            worker.poll();
            verify(provider).generate(eq(snapshot), eq(now.plusSeconds(expectedSeconds)), isNull());
        } finally {
            worker.shutdown();
        }
    }

    @Test
    void leaseRespectsConfiguredBudgetAndRunDeadline() {
        var now = Instant.parse("2026-12-14T00:00:00Z");
        var deadline = now.plusSeconds(60);
        assertEquals(now.plusSeconds(20), PlanningWorkerTransactions.leaseUntil(now, deadline, Duration.ofSeconds(2)));
        assertEquals(now.plusSeconds(33), PlanningWorkerTransactions.leaseUntil(now, deadline, Duration.ofSeconds(25)));
        assertEquals(deadline, PlanningWorkerTransactions.leaseUntil(now, deadline, Duration.ofSeconds(100)));
    }

    @Test
    void stuckProviderIsInterruptedAndFallbackPublished() throws Exception {
        var tx = mock(PlanningWorkerTransactions.class);
        var now = Instant.now();
        var week = LocalDate.of(2026, 12, 14);
        var claim = new PlanningWorkerTransactions.Claim(1, 1, week, "token", now.plusMillis(600));
        var snapshot =
                new PlanningSnapshot(
                        1,
                        week,
                        week.atStartOfDay(),
                        ZoneOffset.UTC,
                        "v1",
                        180,
                        60,
                        "MORNING",
                        List.of(),
                        List.of(),
                        List.of());
        var capture =
                new PlanningWorkerTransactions.Captured(
                        new PlanningSnapshotService.Result(1, null, List.of(), snapshot), null);
        when(tx.claim()).thenReturn(claim);
        when(tx.capture(claim)).thenReturn(capture);
        var interrupted = new CountDownLatch(1);
        var provider =
                new PlanningProvider(
                        (role, input, deadline) -> {
                            try {
                                Thread.sleep(30000);
                            } catch (InterruptedException e) {
                                interrupted.countDown();
                                throw e;
                            }
                            return "{}";
                        });
        var worker = new PlanningWorker(tx, provider, Clock.systemUTC(), Duration.ofSeconds(12));
        try {
            long start = System.nanoTime();
            worker.poll();
            assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 3000);
            assertTrue(interrupted.await(2, TimeUnit.SECONDS));
            var result = ArgumentCaptor.forClass(PlanningProvider.Result.class);
            verify(tx).publish(eq(claim), eq(capture), result.capture(), isNull());
            assertEquals("RULE_BASED", result.getValue().provenance());
        } finally {
            worker.shutdown();
        }
    }
}
