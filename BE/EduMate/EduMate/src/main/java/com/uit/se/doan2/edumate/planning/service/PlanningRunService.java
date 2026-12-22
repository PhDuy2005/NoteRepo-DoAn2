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
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.repository.PlanningRunRepository;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;

@Service
public class PlanningRunService {
    private final PlanningRunRepository runs;
    private final StudentProfileRepository profiles;
    private final Clock clock;
    private final PlanningProvider provider;
    private final PlanningStrategyType strategy;

    @org.springframework.beans.factory.annotation.Autowired
    public PlanningRunService(
            PlanningRunRepository runs, StudentProfileRepository profiles, Clock clock,
            PlanningProvider provider,
            @org.springframework.beans.factory.annotation.Value("${edumate.planning.strategy:WORKFLOW}")
                    PlanningStrategyType strategy) {
        this.runs = runs;
        this.profiles = profiles;
        this.clock = clock;
        this.provider = provider;
        this.strategy = strategy;
    }

    public record View(
            long runId, LocalDate weekStart, String status, Long revisionId, String errorCode,
            @JsonInclude(JsonInclude.Include.NON_NULL) PlanningRunProgress progress) {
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
                progress);
    }

    private static boolean invalidRequest(LocalDate week, String key) {
        return key == null || key.isBlank() || key.length() > 128 || week == null;
    }

    private static boolean invalidWeek(LocalDate week, LocalDate current) {
        return !week.equals(current) && !week.equals(current.plusWeeks(1));
    }

    @Transactional
    public View create(long owner, LocalDate week, String key) {
        if (invalidRequest(week, key)) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Invalid week or idempotency key");
        }
        var profile =
                profiles.findByOwnerForUpdate(owner)
                        .orElseThrow(
                                () ->
                                        new AppException(
                                                HttpStatus.NOT_FOUND,
                                                "PROFILE_NOT_FOUND",
                                                "Profile not found"));
        var prior = replay(owner, week, key);
        if (prior != null) {
            return prior;
        }
        var current =
                LocalDate.now(clock.withZone(ZoneId.of(profile.getTimezone())))
                        .with(DayOfWeek.MONDAY);
        if (invalidWeek(week, current)) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_WEEK",
                    "Only current or next week is supported");
        }
        runs.lockQueue();
        if (runs.lockActiveRunIds(clock.instant()).size() >= 100) {
            throw new AppException(
                    HttpStatus.TOO_MANY_REQUESTS, "PLANNING_QUEUE_FULL", "Planning queue is full");
        }
        var now = clock.instant();
        var policy = provider.currentPolicy(strategy, now, now.plusSeconds(55), now.plusSeconds(60));
        validatePolicy(policy);
        return view(
                runs.saveAndFlush(PlanningRun.queued(owner, week, key, policy)));
    }

    private void validatePolicy(com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy policy) {
        if (strategy == PlanningStrategyType.MULTI_AGENT && !provider.policyAvailable(policy)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "POLICY_UNAVAILABLE", "Planning policy is not available");
        }
    }

    private View replay(long owner, LocalDate week, String key) {
        var prior = runs.findByOwnerIdAndIdempotencyKey(owner, key);
        if (prior.isEmpty()) {
            return null;
        }
        if (!prior.get().getWeekStart().equals(week)) {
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
