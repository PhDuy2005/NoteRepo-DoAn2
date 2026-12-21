package com.uit.se.doan2.edumate.planning.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;

import okhttp3.Call;
import org.junit.jupiter.api.Test;

class MultiAgentTransportCancellationTest {
    @Test
    void cancelTargetsOneCallAndCloseCancelsRemainingAndRejectsLateRegistration() {
        var context = new PlanningExecutionContext(Instant.now().plusSeconds(30), null, Clock.systemUTC());
        var planner = mock(Call.class);
        var critic = mock(Call.class);
        var late = mock(Call.class);
        assertTrue(context.registerTransport("planner", planner));
        assertTrue(context.registerTransport("critic", critic));

        context.cancelTransport("planner");
        verify(planner).cancel();
        verify(critic, never()).cancel();
        context.unregisterTransport("planner", planner);
        context.close();
        verify(critic).cancel();
        assertFalse(context.registerTransport("late", late));
        verify(late).cancel();
    }
}
