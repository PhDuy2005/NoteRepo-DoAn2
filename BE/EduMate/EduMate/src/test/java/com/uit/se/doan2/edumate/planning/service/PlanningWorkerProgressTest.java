package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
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
import org.springframework.dao.DataAccessResourceFailureException;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress.Phase;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunTerminal;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.provider.PlanningStrategy;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions.Captured;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions.Claim;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

class PlanningWorkerProgressTest {
    @Test
    void failedProgressWriteDoesNotPreventDraftPublication() {
        var now = Instant.parse("2026-12-21T00:00:00Z");
        var week = LocalDate.of(2026, 12, 21);
        var clock = Clock.fixed(now, ZoneOffset.UTC);
        var provider = new PlanningProvider("openai", "https://example.invalid/v1", "fixture", "fixture-key");
        var type = PlanningStrategyType.DETERMINISTIC;
        var policy = provider.currentPolicy(type, now, now.plusSeconds(55), now.plusSeconds(60));
        var claim = new Claim(1, 1, week, "fixture-claim", policy.executionDeadline(), policy, now);
        var snapshot = new PlanningSnapshot(1, week, week.atStartOfDay(), ZoneOffset.UTC, policy.rulesVersion(),
                180, 60, "MORNING", List.of(), List.of(), List.of());
        var captured = new Captured(new PlanningSnapshotService.Result(0, null, List.of(), snapshot), null);
        var writesAttempted = new CountDownLatch(1);
        var transactions = mock(PlanningWorkerTransactions.class);
        when(transactions.claim()).thenReturn(claim);
        when(transactions.capture(claim)).thenReturn(captured);
        doAnswer(invocation -> {
            writesAttempted.countDown();
            throw new DataAccessResourceFailureException("fixture progress failure");
        }).when(transactions).recordProgress(eq(claim), any());

        var strategy = mock(PlanningStrategy.class);
        when(strategy.type()).thenReturn(type);
        when(strategy.provenance()).thenReturn("RULE_BASED");
        when(strategy.execute(eq(snapshot), any())).thenAnswer(invocation -> {
            assertThat(writesAttempted.await(5, TimeUnit.SECONDS)).isTrue();
            return PlanningEngine.generate(snapshot);
        });
        var worker = new PlanningWorker(transactions, provider, clock, List.of(strategy), mock(TraceRecorder.class));
        try {
            worker.poll();
        } finally {
            worker.shutdown();
        }

        var receipt = ArgumentCaptor.forClass(PlanningRunTerminal.class);
        verify(transactions).publish(eq(claim), eq(captured), any(), isNull(), receipt.capture());
        assertThat(receipt.getValue().outcome()).isEqualTo("SUCCESS");
        assertThat(receipt.getValue().progress().phase()).isEqualTo(Phase.SAVE);
    }
}
