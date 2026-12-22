package com.uit.se.doan2.edumate.progress.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;
import com.uit.se.doan2.edumate.progress.domain.SessionCheckIn;
import com.uit.se.doan2.edumate.progress.domain.SessionOutcome;
import com.uit.se.doan2.edumate.progress.repository.SessionCheckInRepository;

/** Read D-09 facts at an explicit cutoff, independent of when a week is finalized. */
@Service
public class WeeklyProgressReader {
    private final PlanSessionRepository allocations;
    private final SessionCheckInRepository ledger;

    public WeeklyProgressReader(PlanSessionRepository allocations, SessionCheckInRepository ledger) {
        this.allocations = allocations;
        this.ledger = ledger;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public WeeklyProgressFacts read(long ownerId, long planId, Instant weekStart, Instant weekEnd, Instant asOf) {
        var started = allocations.startedAtEffectiveRevision(ownerId, planId, weekStart, weekEnd, asOf);
        var checkIns = ledger.findByOwnerIdAndPlanIdAndRecordedAtLessThanEqual(ownerId, planId, asOf);
        return WeeklyProgressFacts.from(started, checkIns, asOf);
    }

    public record Snapshot(WeeklyProgressFacts facts, Map<Long, Long> plannedAllocations,
            int plannedMinutes, int actualMinutes, boolean replanSuggested, long ledgerVersion) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Snapshot snapshot(long ownerId, long planId, Long revisionId,
            Instant weekStart, Instant weekEnd, Instant asOf) {
        var started = allocations.startedAtEffectiveRevision(ownerId, planId, weekStart, weekEnd, asOf);
        var checkIns = ledger.findByOwnerIdAndPlanIdAndRecordedAtLessThanEqual(ownerId, planId, asOf);
        var facts = WeeklyProgressFacts.from(started, checkIns, asOf);
        Map<Long, PlanSession> planned = new LinkedHashMap<>();
        started.forEach(row -> planned.putIfAbsent(row.getLogicalSessionId(), row));
        if (revisionId != null) {
            appendFuture(planned, allocations.findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(
                    ownerId, planId, revisionId), asOf, weekEnd);
        }
        var byIdentity = new LinkedHashMap<Long, Long>();
        planned.forEach((logical, row) -> byIdentity.put(logical, row.getId()));
        int plannedMinutes = planned.values().stream().mapToInt(row -> Math.toIntExact(
                ChronoUnit.MINUTES.between(row.getStartAt(), row.getEndAt()))).sum();
        int actualMinutes = checkIns.stream().mapToInt(SessionCheckIn::getActualMinutes).sum();
        return new Snapshot(facts, Map.copyOf(byIdentity), plannedMinutes, actualMinutes,
                suggestsReplan(facts, checkIns), ledger.versionAt(ownerId, asOf));
    }

    private static void appendFuture(Map<Long, PlanSession> planned, List<PlanSession> rows,
            Instant asOf, Instant weekEnd) {
        for (var row : rows) {
            if (row.getStartAt().isAfter(asOf) && row.getStartAt().isBefore(weekEnd)) {
                planned.putIfAbsent(row.getLogicalSessionId(), row);
            }
        }
    }

    private static boolean suggestsReplan(WeeklyProgressFacts facts, List<SessionCheckIn> checkIns) {
        return facts.eligibleSessionCount() > facts.completedCount()
                || checkIns.stream().anyMatch(row -> row.getOutcome() != SessionOutcome.COMPLETED);
    }
}
