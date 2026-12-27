package com.uit.se.doan2.edumate.planning.provider;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.springframework.test.util.ReflectionTestUtils;

/** Only replace the child executor before dispatch. Leave batch admission and the submit latch intact. */
final class W11Executor {
    private W11Executor() {}

    static void configure(MultiAgentPlanningStrategy strategy, boolean serial) {
        if (serial) {
            try (var original = (ExecutorService) ReflectionTestUtils.getField(strategy, "children")) {
                assertThat(original).isNotNull();
                original.shutdown();
            }
            ReflectionTestUtils.setField(strategy, "children",
                    new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(2)));
        }
    }

    static void checkReleased(MultiAgentPlanningStrategy strategy, int limit) throws InterruptedException {
        var slots = (Semaphore) ReflectionTestUtils.getField(strategy, "slots");
        assertThat(slots.tryAcquire(limit, 5, TimeUnit.SECONDS)).isTrue();
        assertThat(slots.availablePermits()).isZero();
        slots.release(limit);
    }
}
