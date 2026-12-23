package com.uit.se.doan2.edumate.progress.service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.progress.domain.SessionCheckIn;

/** D-09 facts for one week as of the caller's read boundary. */
public record WeeklyProgressFacts(Map<Long, Long> eligibleAllocations, int completedCount,
        int partialActualMinutes, int missedCount) {
    public WeeklyProgressFacts {
        eligibleAllocations = Map.copyOf(eligibleAllocations);
    }

    public int eligibleSessionCount() {
        return eligibleAllocations.size();
    }

    public Double completionRate() {
        return eligibleAllocations.isEmpty() ? null : (double) completedCount / eligibleSessionCount();
    }

    static WeeklyProgressFacts from(List<PlanSession> started, List<SessionCheckIn> ledger, Instant asOf) {
        Map<Long, PlanSession> firstStarts = new LinkedHashMap<>();
        for (var allocation : started) {
            firstStarts.putIfAbsent(allocation.getLogicalSessionId(), allocation);
        }
        Map<Long, Long> eligible = new LinkedHashMap<>();
        for (var allocation : firstStarts.values()) {
            if (!allocation.getEndAt().isAfter(asOf)) {
                eligible.put(allocation.getLogicalSessionId(), allocation.getId());
            }
        }
        int completed = 0;
        int partialActual = 0;
        int missed = 0;
        for (var checkIn : ledger) {
            if (eligible.containsKey(checkIn.getLogicalSessionId())) {
                switch (checkIn.getOutcome()) {
                    case COMPLETED -> completed++;
                    case PARTIALLY_COMPLETED -> partialActual += checkIn.getActualMinutes();
                    case MISSED -> missed++;
                }
            }
        }
        return new WeeklyProgressFacts(eligible, completed, partialActual, missed);
    }
}
