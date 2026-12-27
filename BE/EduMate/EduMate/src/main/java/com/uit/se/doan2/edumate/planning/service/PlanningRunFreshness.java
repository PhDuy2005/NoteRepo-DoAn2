package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.uit.se.doan2.edumate.planning.domain.PlanningRun;
import com.uit.se.doan2.edumate.profile.domain.entity.StudentProfile;

final class PlanningRunFreshness {
    private PlanningRunFreshness() { }

    static String failure(PlanningRun run, StudentProfile profile, LocalDate week, Long base, Clock clock) {
        if ("GENERATE".equals(run.getMode())) {
            return base == null ? null : "REPLAN_REQUIRED";
        }
        var current = LocalDate.now(clock.withZone(ZoneId.of(profile.getTimezone()))).with(DayOfWeek.MONDAY);
        if (!current.equals(week)) {
            return "REPLAN_WINDOW_CLOSED";
        }
        if (base == null || !Objects.equals(base, run.getAcceptedBaseRevisionId())
                || !Objects.equals(profile.getInputVersion(), run.getAcceptedInputVersion())) {
            return "STALE_PLAN";
        }
        return null;
    }
    static void guardCommit(PlanningRun run, StudentProfile profile, LocalDate week, Instant deadline, Clock clock) {
        guardCommit(run, profile, week, deadline, clock, () -> { });
    }

    static void guardCommit(PlanningRun run, StudentProfile profile, LocalDate week, Instant deadline, Clock clock,
            Runnable checkSnapshot) {
        guardCommit(deadline, clock, () -> {
            if ("REPLAN".equals(run.getMode()) && !LocalDate.now(
                    clock.withZone(ZoneId.of(profile.getTimezone()))).with(DayOfWeek.MONDAY).equals(week)) {
                throw new PlanningWorkerTransactions.ReplanWindowClosed();
            }
            checkSnapshot.run();
        });
    }

    static void guardDeadline(Instant deadline, Clock clock) {
        guardCommit(deadline, clock, () -> { });
    }

    private static void guardCommit(Instant deadline, Clock clock, Runnable checkWindow) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void beforeCommit(boolean readOnly) {
                checkWindow.run();
                if (!clock.instant().isBefore(deadline)) {
                    throw new PlanningWorkerTransactions.PublicationDeadlineExceeded();
                }
            }
        });
    }
    static boolean stale(PlanningSnapshotService.Result live, PlanningWorkerTransactions.Captured captured,
            Long draft) {
        return !Objects.equals(live.originalDeadlines(), captured.inputs().originalDeadlines())
                || live.inputVersion() != captured.inputs().inputVersion()
                || !Objects.equals(live.baseActiveRevisionId(), captured.inputs().baseActiveRevisionId())
                || !Objects.equals(draft, captured.draft());
    }
}
