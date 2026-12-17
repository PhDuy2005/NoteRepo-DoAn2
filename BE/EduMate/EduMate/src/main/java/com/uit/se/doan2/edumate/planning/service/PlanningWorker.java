package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import jakarta.annotation.PreDestroy;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;

@Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
        name = "edumate.planning.worker-enabled",
        havingValue = "true",
        matchIfMissing = true)
@EnableScheduling
public class PlanningWorker {
    private final PlanningWorkerTransactions transactions;
    private final PlanningProvider provider;
    private final Clock clock;
    // A stuck transport must not block the scheduler or accumulate unbounded threads.
    private final ExecutorService compute =
            new ThreadPoolExecutor(
                    1,
                    1,
                    0,
                    TimeUnit.MILLISECONDS,
                    new SynchronousQueue<>(),
                    runnable -> {
                        Thread thread = new Thread(runnable, "planning-provider");
                        thread.setDaemon(true);
                        return thread;
                    },
                    new ThreadPoolExecutor.AbortPolicy());

    @PreDestroy
    public void shutdown() {
        compute.shutdownNow();
    }

    public PlanningWorker(
            PlanningWorkerTransactions transactions, PlanningProvider provider, Clock clock) {
        this.transactions = transactions;
        this.provider = provider;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${edumate.planning.poll-delay-ms:500}")
    public void poll() {
        var claim = transactions.claim();
        if (claim == null) {
            return;
        }
        try {
            var capture = transactions.capture(claim);
            var computeDeadline = clock.instant().plusSeconds(12);
            if (claim.deadline().isBefore(computeDeadline)) {
                computeDeadline = claim.deadline();
            }
            var snapshot = capture.inputs().snapshot();
            var deadline = computeDeadline;
            PlanningProvider.Result result;
            Future<PlanningProvider.Result> future = null;
            try {
                future = compute.submit(() -> provider.generate(snapshot, deadline));
                long remaining =
                        Math.max(0, Duration.between(clock.instant(), deadline).toMillis());
                result = future.get(remaining, TimeUnit.MILLISECONDS);
            } catch (TimeoutException | ExecutionException | RejectedExecutionException failure) {
                if (future != null) {
                    future.cancel(true);
                }
                result =
                        new PlanningProvider.Result(
                                PlanningEngine.generate(snapshot).allocations(),
                                "RULE_BASED",
                                provider.modelName(),
                                "DEADLINE_OR_PROVIDER_UNAVAILABLE");
            } catch (InterruptedException interrupted) {
                if (future != null) {
                    future.cancel(true);
                }
                Thread.currentThread().interrupt();
                transactions.fail(claim);
                return;
            }
            transactions.publish(claim, capture, result);
        } catch (RuntimeException ex) {
            transactions.fail(claim);
        }
    }
}
