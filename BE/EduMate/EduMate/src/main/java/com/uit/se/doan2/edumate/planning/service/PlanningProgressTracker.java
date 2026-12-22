package com.uit.se.doan2.edumate.planning.service;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress.Activity;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress.Phase;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress.Role;

/** Orders changes from the worker and its parallel jobs before enqueueing persistence. */
public final class PlanningProgressTracker {
    static final PlanningProgressTracker INACTIVE = new PlanningProgressTracker(ignored -> { });

    private final Consumer<PlanningRunProgress> write;
    private final Map<String, Job> jobs = new HashMap<>();
    private final Set<String> cancelled = new HashSet<>();
    private PlanningRunProgress latest;
    private Phase phase;
    private List<Phase> completed;
    private boolean fallback;
    private boolean singleAgent;
    private boolean sealed;

    private record Job(Role role, boolean refine) { }

    PlanningProgressTracker(Consumer<PlanningRunProgress> write) {
        this.write = write;
    }

    synchronized void phase(Phase next, boolean usingFallback) {
        transition(next, usingFallback, Arrays.asList(Phase.values()).subList(0, next.ordinal()));
    }

    synchronized void checking(boolean built) {
        transition(Phase.CHECK, false, built ? List.of(Phase.PREPARE, Phase.BUILD) : List.of(Phase.PREPARE));
    }

    private void transition(Phase next, boolean usingFallback, List<Phase> finished) {
        if (next == Phase.BUILD && !usingFallback && phase != Phase.PREPARE) {
            return;
        }
        phase = next;
        fallback = usingFallback;
        completed = finished;
        singleAgent = false;
        jobs.clear();
        emit();
    }

    synchronized PlanningRunProgress seal() {
        sealed = true;
        return latest;
    }

    public synchronized void singleAgentStarted() {
        if (phase == Phase.BUILD && !fallback) {
            singleAgent = true;
            emit();
        }
    }

    public synchronized void jobStarted(String invocation, Role role, boolean refine) {
        if (phase == Phase.BUILD && !fallback && !cancelled.contains(invocation)) {
            jobs.put(invocation, new Job(role, refine));
            emit();
        }
    }

    public synchronized void jobFinished(String invocation) {
        if (jobs.remove(invocation) != null) {
            emit();
        }
    }

    public synchronized void jobCancelled(String invocation) {
        if (phase == Phase.BUILD && !fallback) {
            cancelled.add(invocation);
            jobFinished(invocation);
        }
    }

    private void emit() {
        if (sealed) {
            return;
        }
        List<Role> roles = jobs.values().stream().map(Job::role).distinct().sorted().toList();
        Activity activity = singleAgent ? Activity.SINGLE_AGENT
                : jobs.values().stream().anyMatch(Job::refine) ? Activity.REFINE : null;
        long previousSeq = latest == null ? 0 : latest.seq();
        var current = new PlanningRunProgress(previousSeq, phase, completed, roles, activity, fallback);
        if (current.equals(latest)) {
            return;
        }
        latest = new PlanningRunProgress(previousSeq + 1, phase, completed, roles, activity, fallback);
        write.accept(latest);
    }
}
