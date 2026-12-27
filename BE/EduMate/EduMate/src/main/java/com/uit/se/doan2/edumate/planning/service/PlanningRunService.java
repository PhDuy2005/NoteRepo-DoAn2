package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.domain.PlanningRun;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.domain.WeeklyStudyPlan;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.repository.PlanningRunRepository;
import com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;

@Service
public class PlanningRunService {
    private static final String GENERATE = "GENERATE";
    private final PlanningRunRepository runs;
    private WeeklyStudyPlanRepository plans;
    @org.springframework.beans.factory.annotation.Autowired
    public void setPlans(WeeklyStudyPlanRepository plans) {
        this.plans = plans;
    }
    private final StudentProfileRepository profiles;
    private final PlanningSnapshotService snapshots;
    private final Clock clock;
    private final PlanningProvider provider;
    private final PlanningStrategyType strategy;

    @org.springframework.beans.factory.annotation.Autowired
    public PlanningRunService(
            PlanningRunRepository runs, StudentProfileRepository profiles,
            PlanningSnapshotService snapshots, Clock clock,
            PlanningProvider provider,
            @org.springframework.beans.factory.annotation.Value("${edumate.planning.strategy:WORKFLOW}")
                    PlanningStrategyType strategy) {
        this.runs = runs;
        this.profiles = profiles;
        this.snapshots = snapshots;
        this.clock = clock;
        this.provider = provider;
        this.strategy = strategy;
    }

    public record View(
            long runId, LocalDate weekStart, String status, Long revisionId, String errorCode,
            @JsonInclude(JsonInclude.Include.NON_NULL) PlanningRunProgress progress,
            String mode, String replanOutcome, java.util.List<PlanningRun.ReplanWarning> replanWarnings) {
        public View(long runId, LocalDate weekStart, String status, Long revisionId, String errorCode,
                PlanningRunProgress progress) {
            this(runId, weekStart, status, revisionId, errorCode, progress, GENERATE, null, java.util.List.of());
        }
        public View(long runId, LocalDate weekStart, String status, Long revisionId, String errorCode) {
            this(runId, weekStart, status, revisionId, errorCode, null);
        }

        public boolean terminal() {
            return switch (status) {
                case "SUCCEEDED", "FAILED", "STALE" -> true;
                default -> false;
            };
        }
    }

    private View view(PlanningRun run) {
        var progress = run.getProgress();
        if (run.getTerminal() != null && run.getTerminal().progress() != null) {
            progress = run.getTerminal().progress();
        }
        return new View(
                run.getId(),
                run.getWeekStart(),
                run.getStatus(),
                run.getRevisionId(),
                run.getErrorCode(),
                progress, run.getMode(), run.getReplanOutcome(),
                run.getReplanWarnings() == null ? java.util.List.of() : run.getReplanWarnings());
    }

    private static boolean invalidRequest(LocalDate week, String key) {
        return key == null || key.isBlank() || key.length() > 128 || week == null;
    }

    private static boolean invalidWeek(LocalDate week, LocalDate current) {
        return !week.equals(current) && !week.equals(current.plusWeeks(1));
    }

    @Transactional
    public View create(long owner, LocalDate week, String key) {
        return create(owner, week, key, GENERATE);
    }
    @Transactional
    public View create(long owner, LocalDate week, String key, String mode) {
        validateRequest(week, key, mode);
        var profile =
                profiles.findByOwnerForUpdate(owner)
                        .orElseThrow(
                                () ->
                                        new AppException(
                                                HttpStatus.NOT_FOUND,
                                                "PROFILE_NOT_FOUND",
                                                "Profile not found"));
        var prior = replay(owner, week, key, mode);
        if (prior != null) {
            return prior;
        }
        var base = validateEligibility(owner, week, mode, profile.getTimezone());
        if (GENERATE.equals(mode) && !snapshots.hasEligibleTasks(owner, week)) {
            throw new AppException(HttpStatus.UNPROCESSABLE_ENTITY, "NO_ELIGIBLE_TASKS", "No eligible tasks");
        }
        checkLane(owner, week);
        runs.lockQueue();
        if (runs.lockActiveRunIds(clock.instant()).size() >= 100) {
            throw new AppException(
                    HttpStatus.TOO_MANY_REQUESTS, "PLANNING_QUEUE_FULL", "Planning queue is full");
        }
        var now = clock.instant();
        var policy = provider.currentPolicy(strategy, now, now.plusSeconds(55), now.plusSeconds(60));
        validatePolicy(policy);
        return view(
                runs.saveAndFlush(PlanningRun.queued(owner, week, key, policy, mode, base,
                        "REPLAN".equals(mode) ? profile.getInputVersion() : null)));
    }

    private static void validateRequest(LocalDate week, String key, String mode) {
        if (invalidRequest(week, key) || week.getDayOfWeek() != DayOfWeek.MONDAY
                || !(GENERATE.equals(mode) || "REPLAN".equals(mode))) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Invalid week or idempotency key");
        }
    }

    private Long validateEligibility(long owner, LocalDate week, String mode, String timezone) {
        var current =
                LocalDate.now(clock.withZone(ZoneId.of(timezone)))
                        .with(DayOfWeek.MONDAY);
        var plan = plans == null ? java.util.Optional.<WeeklyStudyPlan>empty()
                : plans.findByOwnerIdAndWeekStart(owner, week);
        var base = plan.map(WeeklyStudyPlan::getActiveRevisionId).orElse(null);
        validateModeEligibility(mode, week, current, base);
        return base;
    }

    private static void validateModeEligibility(String mode, LocalDate week, LocalDate current, Long base) {
        if (GENERATE.equals(mode)) {
            validateGenerateEligibility(week, current, base);
        } else {
            validateReplanEligibility(week, current, base);
        }
    }

    private static void validateGenerateEligibility(LocalDate week, LocalDate current, Long base) {
        if (base != null) {
            throw new AppException(HttpStatus.CONFLICT, "REPLAN_REQUIRED", "Active plan requires replan");
        }
        if (invalidWeek(week, current)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_WEEK", "Only current or next week is supported");
        }
    }

    private static void validateReplanEligibility(LocalDate week, LocalDate current, Long base) {
        if (!week.equals(current)) {
            throw new AppException(HttpStatus.CONFLICT, "REPLAN_WINDOW_CLOSED",
                    "Replan is only available for current week");
        }
        if (base == null) {
            throw new AppException(HttpStatus.CONFLICT, "ACTIVE_PLAN_REQUIRED", "An active plan is required");
        }
    }

    private void checkLane(long owner, LocalDate week) {
        if (runs.existsByOwnerIdAndWeekStartAndStatusInAndDeadlineAtAfter(
                owner, week, java.util.List.of("QUEUED", "RUNNING"), clock.instant())) {
            throw new AppException(HttpStatus.CONFLICT, "RUN_IN_PROGRESS", "A planning run is already in progress");
        }
    }

    private void validatePolicy(com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy policy) {
        if (strategy == PlanningStrategyType.MULTI_AGENT && !provider.policyAvailable(policy)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "POLICY_UNAVAILABLE", "Planning policy is not available");
        }
    }

    private View replay(long owner, LocalDate week, String key, String mode) {
        var prior = runs.findByOwnerIdAndIdempotencyKey(owner, key);
        if (prior.isEmpty()) {
            return null;
        }
        if (!prior.get().getWeekStart().equals(week) || !mode.equals(prior.get().getMode())) {
            throw new AppException(
                    HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT", "Key already used");
        }
        return view(prior.get());
    }

    @Transactional(readOnly = true)
    public View get(long owner, long id) {
        return view(
                runs.findByOwnerIdAndId(owner, id)
                        .orElseThrow(
                                () ->
                                        new AppException(
                                                HttpStatus.NOT_FOUND,
                                                "RUN_NOT_FOUND",
                                                "Run not found")));
    }
}
