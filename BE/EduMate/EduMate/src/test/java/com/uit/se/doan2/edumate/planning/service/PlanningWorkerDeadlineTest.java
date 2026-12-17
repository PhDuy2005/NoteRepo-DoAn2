package com.uit.se.doan2.edumate.planning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;

class PlanningWorkerDeadlineTest {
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
        var worker = new PlanningWorker(tx, provider, Clock.systemUTC());
        try {
            long start = System.nanoTime();
            worker.poll();
            assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 3000);
            assertTrue(interrupted.await(2, TimeUnit.SECONDS));
            var result = ArgumentCaptor.forClass(PlanningProvider.Result.class);
            verify(tx).publish(eq(claim), eq(capture), result.capture());
            assertEquals("RULE_BASED", result.getValue().provenance());
        } finally {
            worker.shutdown();
        }
    }
}
