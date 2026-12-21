package com.uit.se.doan2.edumate.planning.controller;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.common.filter.RequestIdFilter;
import com.uit.se.doan2.edumate.planning.service.PlanningRunService;
import com.uit.se.doan2.edumate.planning.service.PlanningRunService.View;

@Component
class PlanningRunEvents {
    private static final Logger LOG = LoggerFactory.getLogger(PlanningRunEvents.class);
    private static final long STREAM_TIMEOUT_MS = 75_000L;
    private static final int MAX_STREAMS = 100;
    private final Semaphore slots = new Semaphore(MAX_STREAMS);
    private final Set<Subscription> subscriptions = ConcurrentHashMap.newKeySet();
    // The heartbeat recovers notifications skipped during an unusually large burst.
    private final ExecutorService delivery = new ThreadPoolExecutor(
            1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(MAX_STREAMS),
            Thread.ofPlatform().name("planning-sse-", 0).daemon().factory(),
            new ThreadPoolExecutor.DiscardPolicy());
    private final PlanningRunService runs;

    PlanningRunEvents(PlanningRunService runs) {
        this.runs = runs;
    }

    SseEmitter subscribe(long owner, long id) {
        var initial = runs.get(owner, id);
        if (!slots.tryAcquire()) {
            throw new AppException(HttpStatus.TOO_MANY_REQUESTS, "PLANNING_STREAM_LIMIT",
                    "Too many planning status streams");
        }
        var subscription = new Subscription(owner, id, MDC.get(RequestIdFilter.REQUEST_ID));
        var emitter = subscription.emitter;
        emitter.onCompletion(() -> remove(subscription));
        emitter.onTimeout(() -> close(subscription));
        emitter.onError(error -> remove(subscription));
        synchronized (subscription) {
            subscriptions.add(subscription);
            // Read again after registering so a concurrent completion cannot be missed.
            refresh(subscription, initial);
        }
        return emitter;
    }

    @TransactionalEventListener
    public void stateChanged(View view) {
        for (var subscription : subscriptions) {
            if (subscription.id == view.runId()) {
                delivery.execute(() -> deliver(subscription, view));
            }
        }
    }

    private void deliver(Subscription subscription, View view) {
        synchronized (subscription) {
            // Read durable state on the delivery thread so delayed notifications cannot
            // replace a newer snapshot or execute in the worker's completed transaction.
            refresh(subscription, view.terminal() ? view : null);
        }
    }

    // Comments keep the connection open and detect disconnects. The snapshot also covers
    // bulk expiry and completions committed by another application instance.
    @Scheduled(fixedDelay = 10_000)
    public void heartbeat() {
        for (var subscription : subscriptions) {
            delivery.execute(() -> {
                synchronized (subscription) {
                    refresh(subscription, null);
                }
            });
        }
    }

    @PreDestroy
    void stopDelivery() {
        delivery.shutdownNow();
        subscriptions.forEach(this::close);
    }

    private void refresh(Subscription subscription, View initial) {
        if (!subscriptions.contains(subscription)) {
            return;
        }
        try {
            send(subscription, initial != null && initial.terminal()
                    ? initial : runs.get(subscription.owner, subscription.id));
        } catch (RuntimeException failure) {
            LOG.warn("Planning stream refresh failed runId={} streamRequestId={} type={}",
                    subscription.id, subscription.requestId, failure.getClass().getSimpleName());
            close(subscription);
        }
    }

    private void send(Subscription subscription, View view) {
        if (!subscriptions.contains(subscription)) {
            return;
        }
        try {
            if (view.equals(subscription.lastSent)) {
                subscription.emitter.send(SseEmitter.event().comment("heartbeat"));
                return;
            }
            subscription.emitter.send(SseEmitter.event().name("status").data(view, MediaType.APPLICATION_JSON));
            subscription.lastSent = view;
            if (view.terminal()) {
                LOG.info("Planning stream completed runId={} streamRequestId={} status={} revisionId={} errorCode={}",
                        view.runId(), subscription.requestId, view.status(), view.revisionId(), view.errorCode());
                close(subscription);
            }
        } catch (IOException | IllegalStateException disconnected) {
            LOG.debug("Planning stream disconnected runId={} streamRequestId={}",
                    subscription.id, subscription.requestId);
            remove(subscription);
        }
    }

    private void close(Subscription subscription) {
        remove(subscription);
        subscription.emitter.complete();
    }

    private void remove(Subscription subscription) {
        if (subscriptions.remove(subscription)) {
            slots.release();
        }
    }

    private static final class Subscription {
        private final long owner;
        private final long id;
        private final String requestId;
        private final SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        private View lastSent;

        private Subscription(long owner, long id, String requestId) {
            this.owner = owner;
            this.id = id;
            this.requestId = requestId;
        }
    }
}
