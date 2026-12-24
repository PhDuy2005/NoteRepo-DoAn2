package com.uit.se.doan2.edumate.planning.service;

import java.util.HashMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunTerminal;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.trace.TraceContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

final class PlanningWorkerTrace {
    private static final Logger LOG = LoggerFactory.getLogger(PlanningWorkerTrace.class);
    private final ThreadPoolExecutor expiryTrace = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(100), runnable -> {
                Thread thread = new Thread(runnable, "planning-expiry-trace");
                thread.setDaemon(true);
                return thread;
            }, new ThreadPoolExecutor.AbortPolicy());

    void shutdown() {
        expiryTrace.shutdownNow();
    }

    void traceTerminalAfterCommit(TraceRecorder trace, TraceContext context, String correlationId,
            PlanningStrategyType requested, PlanningRunTerminal terminal, boolean expiry) {
        if (trace == null || !trace.isEnabled()) {
            return;
        }
        TraceRecorder recorder = trace;
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override public void afterCommit() {
                        if (expiry) {
                            try {
                                expiryTrace.execute(() -> recordTerminal(recorder, context, correlationId,
                                        requested, terminal));
                            } catch (RejectedExecutionException rejected) {
                                LOG.warn("Operational expiry trace dropped: dispatcher unavailable or full");
                            }
                        } else {
                            recordTerminal(recorder, context, correlationId, requested, terminal);
                        }
                    }
                });
    }

    private void recordTerminal(TraceRecorder recorder, TraceContext context, String correlationId,
            PlanningStrategyType requested, PlanningRunTerminal terminal) {
        try {
            var target = context == null ? recorder.startForPlanning(null, correlationId) : context;
            var values = new HashMap<String, Object>();
            values.put("outcome", terminal.outcome());
            values.put("termination", terminal.termination());
            if (requested != null) {
                values.put("requested_strategy", requested.name());
            }
            if (terminal.actualStrategy() != null) {
                values.put("strategy", terminal.actualStrategy().name());
                values.put("actual_strategy", terminal.actualStrategy().name());
            }
            if (terminal.provenance() != null) {
                values.put("provenance", terminal.provenance());
            }
            values.put("queue_ms", terminal.queueMillis());
            values.put("compute_ms", terminal.computeMillis());
            values.put("elapsed_ms", terminal.elapsedMillis());
            values.put("model_calls", terminal.modelCalls());
            values.put("generation_attempts", terminal.generationAttempts());
            values.put("repairs", terminal.repairs());
            values.put("candidates", terminal.verifiedCandidates());
            values.put("tokens_in", terminal.inputTokens());
            values.put("tokens_out", terminal.outputTokens());
            values.put("tool_calls", terminal.toolCalls());
            values.put("delegations", terminal.delegations());
            values.put("usage_available", terminal.usageAvailable());
            recorder.record(target, "lifecycle", "completed", values);
        } catch (RuntimeException ignored) {
            // Observability must not affect a committed receipt.
        }
    }
}
