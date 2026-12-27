package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.uit.se.doan2.edumate.availability.domain.AvailabilityEngine;
import com.uit.se.doan2.edumate.availability.repository.BusyBlockRepository;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Interval;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.TaskDemand;
import com.uit.se.doan2.edumate.planning.repository.PlanningSessionImpactRepository;
import com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;
import com.uit.se.doan2.edumate.task.repository.AcademicTaskRepository;

@Service
public class PlanningSnapshotService {
    private final StudentProfileRepository profiles;
    private final BusyBlockRepository blocks;
    private final AcademicTaskRepository tasks;
    private final PlanningSessionImpactRepository sessions;
    private final WeeklyStudyPlanRepository plans;
    private final CheckedInSessions checkIns;
    private final ManualSessionValidation manualValidation;
    private final Clock clock;

    public PlanningSnapshotService(
            StudentProfileRepository profiles,
            BusyBlockRepository blocks,
            AcademicTaskRepository tasks,
            PlanningSessionImpactRepository sessions,
            WeeklyStudyPlanRepository plans,
            CheckedInSessions checkIns,
            ManualSessionValidation manualValidation,
            Clock clock) {
        this.profiles = profiles;
        this.blocks = blocks;
        this.tasks = tasks;
        this.sessions = sessions;
        this.plans = plans;
        this.checkIns = checkIns;
        this.manualValidation = manualValidation;
        this.clock = clock;
    }

    /** The version and active allocations are read under the same owner lock as mutators. */
    @Transactional
    public Result assemble(long owner, LocalDate week) {
        return assembleInternal(owner, week, java.util.Set.of(), java.util.Set.of(), true);
    }

    @Transactional
    public boolean hasEligibleTasks(long owner, LocalDate week) {
        return !PlanningEngine.eligible(assemble(owner, week).snapshot()).isEmpty();
    }

    /** Capture an arbitrary impacted week with explicitly removed future course allocations. */
    @Transactional
    public Result assembleForArchive(
            long owner,
            LocalDate week,
            java.util.Set<Long> removedAllocationIds,
            java.util.Set<Long> archivedTaskIds) {
        return assembleInternal(owner, week, removedAllocationIds, archivedTaskIds, false);
    }

    private Result assembleInternal(
            long owner,
            LocalDate week,
            java.util.Set<Long> removedAllocationIds,
            java.util.Set<Long> archivedTaskIds,
            boolean restrictWeeks) {
        var p = profiles.findByOwnerForUpdate(owner).orElseThrow();
        ZoneId zone = ZoneId.of(p.getTimezone());
        Instant now = clock.instant();
        LocalDate current = LocalDate.ofInstant(now, zone).with(java.time.DayOfWeek.MONDAY);
        if (restrictWeeks && !week.equals(current) && !week.equals(current.plusWeeks(1))) {
            throw new IllegalArgumentException("Invalid week");
        }
        var busyRows = blocks.findByOwnerIdAndArchivedAtIsNull(owner);
        var busy =
                busyRows.stream()
                        .map(
                                b ->
                                        new AvailabilityEngine.BusyInterval(
                                                b.getWeekday() == null
                                                        ? null
                                                        : DayOfWeek.of(b.getWeekday()),
                                                b.getLocalDate(),
                                                b.getStartMinute(),
                                                b.getEndMinute()))
                        .toList();
        var availability =
                AvailabilityEngine.calculate(
                        week,
                        zone,
                        p.getSleepStartMinute(),
                        p.getWakeMinute(),
                        p.getMaxDailyMinutes(),
                        busy);
        List<Interval> unavailable = unavailable(availability);
        var active =
                sessions.activeForOwner(owner).stream()
                        .filter(s -> !removedAllocationIds.contains(s.getId()))
                        .toList();
        Map<Long, Integer> reservations = new HashMap<>();
        List<Allocation> protectedSessions = new ArrayList<>();
        Set<Long> checkedIn = checkIns.findLogicalIds(owner, active.stream().map(PlanSession::getLogicalSessionId)
                .toList());
        classifySessions(active, week, zone, now, checkedIn, reservations, protectedSessions);
        var demandTasks = tasks.findByOwnerIdAndArchivedAtIsNullAndCompletedAtIsNull(owner).stream()
                .filter(t -> !archivedTaskIds.contains(t.getId())).toList();
        var originalDeadlines = demandTasks.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                t -> t.getId(), t -> t.getDeadlineAt()));
        var demand =
                demandTasks.stream()
                        .map(
                                t ->
                                        new TaskDemand(
                                                t.getId(),
                                                owner,
                                                LocalDateTime.ofInstant(t.getDeadlineAt(), zone),
                                                t.getImportanceTenths(),
                                                t.getRemainingMinutes(),
                                                reservations.getOrDefault(t.getId(), 0)))
                        .toList();
        var snapshot =
                new PlanningSnapshot(
                        owner,
                        week,
                        LocalDateTime.ofInstant(now, zone),
                        zone,
                        PlanningEngine.RULES_VERSION,
                        p.getMaxDailyMinutes(),
                        p.getTargetSessionMinutes(),
                        p.getPreferredPeriod(),
                        unavailable,
                        demand,
                        protectedSessions,
                        manualValidation.preservedOrigins(owner, p, active, protectedSessions, busyRows, now, zone),
                        active.stream().filter(row -> row.getStartAt().isAfter(now) && !row.isPinned())
                                .filter(row -> manualValidation.preservedOrigin(
                                        owner, p, row, busyRows, now, zone) != null)
                                .map(row -> new Allocation(row.getLogicalSessionId(), row.getTaskId(),
                                        LocalDateTime.ofInstant(row.getStartAt(), zone),
                                        LocalDateTime.ofInstant(row.getEndAt(), zone),
                                        row.isPinned(), false)).toList());
        Long baseRevision =
                plans.findByOwnerIdAndWeekStart(owner, week)
                        .map(plan -> plan.getActiveRevisionId())
                        .orElse(null);
        var activeInputs =
                active.stream()
                        .map(
                                s ->
                                        new ActiveInput(
                                                s.getId(),
                                                s.getRevisionId(),
                                                s.getLogicalSessionId(),
                                                s.getTaskId(),
                                                s.getStartAt(),
                                                s.getEndAt(),
                                                s.isPinned()))
                        .toList();
        return new Result(p.getInputVersion(), baseRevision, activeInputs, snapshot, now, originalDeadlines);
    }

    private static void classifySessions(
            List<PlanSession> active,
            LocalDate week,
            ZoneId zone,
            Instant now,
            Set<Long> checkedIn,
            Map<Long, Integer> reservations,
            List<Allocation> protectedSessions) {
        for (var s : active) {
            LocalDateTime start = LocalDateTime.ofInstant(s.getStartAt(), zone);
            LocalDateTime end = LocalDateTime.ofInstant(s.getEndAt(), zone);
            boolean inWeek =
                    !start.toLocalDate().isBefore(week)
                            && start.toLocalDate().isBefore(week.plusWeeks(1));
            boolean hasCheckIn = checkedIn.contains(s.getLogicalSessionId());
            if (inWeek && (!s.getStartAt().isAfter(now) || s.isPinned() || hasCheckIn)) {
                protectedSessions.add(
                        new Allocation(
                                s.getLogicalSessionId(),
                                s.getTaskId(),
                                start,
                                end,
                                s.isPinned(),
                                hasCheckIn));
            } else if (!inWeek && !hasCheckIn && s.getEndAt().isAfter(now)) {
                int minutes =
                        Math.toIntExact(ChronoUnit.MINUTES.between(s.getStartAt(), s.getEndAt()));
                reservations.merge(s.getTaskId(), minutes, Math::addExact);
            }
        }
    }

    private static List<Interval> unavailable(AvailabilityEngine.WeekAvailability availability) {
        List<Interval> result = new ArrayList<>();
        for (var day : availability.days()) {
            int cursor = 0;
            for (var slot : day.intervals()) {
                if (cursor < slot.startMinute()) {
                    result.add(interval(day.date(), cursor, slot.startMinute()));
                }
                cursor = slot.endMinute();
            }
            if (cursor < 1440) {
                result.add(interval(day.date(), cursor, 1440));
            }
        }
        return result;
    }

    private static Interval interval(LocalDate date, int start, int end) {
        return new Interval(
                date.atStartOfDay().plusMinutes(start), date.atStartOfDay().plusMinutes(end));
    }

    public record ActiveInput(
            long allocationId,
            long revisionId,
            long logicalSessionId,
            long taskId,
            Instant startAt,
            Instant endAt,
            boolean pinned) {}

    public record Result(
            long inputVersion,
            Long baseActiveRevisionId,
            List<ActiveInput> activeInputs,
            PlanningSnapshot snapshot,
            Instant capturedAt,
            Map<Long, Instant> originalDeadlines) {
        public Result(long inputVersion, Long baseActiveRevisionId, List<ActiveInput> activeInputs,
                PlanningSnapshot snapshot, Instant capturedAt) {
            this(inputVersion, baseActiveRevisionId, activeInputs, snapshot, capturedAt, Map.of());
        }
        public Result(long inputVersion, Long baseActiveRevisionId, List<ActiveInput> activeInputs,
                PlanningSnapshot snapshot) {
            this(inputVersion, baseActiveRevisionId, activeInputs, snapshot,
                    snapshot.cutoff().atZone(snapshot.zone()).toInstant());
        }

        public Result {
            activeInputs = List.copyOf(activeInputs);
            originalDeadlines = Map.copyOf(originalDeadlines);
        }
    }
}
