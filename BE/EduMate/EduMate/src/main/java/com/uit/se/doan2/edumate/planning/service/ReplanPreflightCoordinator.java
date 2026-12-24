package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.repository.PlanningRunRepository;
import com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions.Captured;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions.Claim;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;

final class ReplanPreflightCoordinator {
    private final PlanningWorkerTransactions worker;
    private final StudentProfileRepository profiles;
    private final PlanningRunRepository runs;
    private final WeeklyStudyPlanRepository plans;
    private final Clock clock;
    private final PlatformTransactionManager transactionManager;

    ReplanPreflightCoordinator(PlanningWorkerTransactions worker, StudentProfileRepository profiles,
            PlanningRunRepository runs, WeeklyStudyPlanRepository plans, Clock clock,
            PlatformTransactionManager transactionManager) {
        this.worker = worker;
        this.profiles = profiles;
        this.runs = runs;
        this.plans = plans;
        this.clock = clock;
        this.transactionManager = transactionManager;
    }

    /** Compute preflight outside the capture and publication transactions. */
    boolean preflightReplan(Claim claim, Captured captured) {
        if (!"REPLAN".equals(captured.mode())) {
            return false;
        }
        var snapshot = captured.inputs().snapshot();
        var pinnedConflicts = ReplanPreflight.pinnedConflicts(snapshot);
        var decision = pinnedConflicts.isEmpty() ? ReplanPreflight.evaluate(snapshot,
                () -> clock.instant().isBefore(claim.deadline()) && !Thread.currentThread().isInterrupted())
                : ReplanPreflight.Result.UNKNOWN;
        if (pinnedConflicts.isEmpty()
                && (decision == ReplanPreflight.Result.DEMAND || decision == ReplanPreflight.Result.UNKNOWN)) {
            return false;
        }
        var protectedIds = snapshot.protectedAllocations().stream().map(PlanningSnapshot.Allocation::id)
                .collect(Collectors.toSet());
        boolean removesEditable = captured.baseRows().stream()
                .anyMatch(row -> !protectedIds.contains(row.getLogicalSessionId()));
        return Boolean.TRUE.equals(new TransactionTemplate(transactionManager).execute(status -> {
            var profile = profiles.findByOwnerForUpdate(claim.owner()).orElseThrow();
            var run = runs.findByOwnerIdAndId(claim.owner(), claim.id()).orElseThrow();
            var plan = plans.findByOwnerIdAndWeekStart(claim.owner(), claim.week()).orElseThrow();
            var currentWeek = LocalDate.now(clock.withZone(java.time.ZoneId.of(profile.getTimezone())))
                    .with(java.time.DayOfWeek.MONDAY);
            if (!currentWeek.equals(claim.week()) || !Objects.equals(plan.getActiveRevisionId(),
                    run.getAcceptedBaseRevisionId()) || profile.getInputVersion() != captured.inputs().inputVersion()
                    || !Objects.equals(plan.getDraftRevisionId(), captured.draft())) {
                worker.finish(claim, "STALE", "STALE_PLAN", null, null);
                return true;
            }
            if (!pinnedConflicts.isEmpty()) {
                run.recordReplanResult("PINNED_CONFLICT", pinnedConflicts);
                if (!worker.finish(claim, "FAILED", "PINNED_CONFLICT", null, null)) {
                    throw new IllegalStateException("Planning claim was lost");
                }
            } else if (removesEditable) {
                run.recordReplanResult("DESTRUCTIVE_ZERO_ALLOCATION", List.of());
                if (!worker.finish(claim, "FAILED", "DESTRUCTIVE_ZERO_ALLOCATION", null, null)) {
                    throw new IllegalStateException("Planning claim was lost");
                }
            } else {
                String outcome = decision == ReplanPreflight.Result.NO_DEMAND ? "NO_ELIGIBLE_DEMAND" : "NO_CAPACITY";
                var warnings = ReplanPreflight.warnings(snapshot, decision);
                run.recordReplanResult(outcome, warnings);
                worker.finishReplanWithoutDraft(claim, null, null, "SUCCEEDED", null);
            }
            return true;
        }));
    }

}
