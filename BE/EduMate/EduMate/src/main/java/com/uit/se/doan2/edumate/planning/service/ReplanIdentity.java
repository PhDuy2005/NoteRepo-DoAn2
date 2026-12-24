package com.uit.se.doan2.edumate.planning.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

import org.springframework.stereotype.Service;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.domain.StudySession;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.repository.StudySessionRepository;

/** Normalizes provider IDs against persisted base rows after candidate verification. */
@Service
public class ReplanIdentity {
    private final StudySessionRepository logical;
    public ReplanIdentity(StudySessionRepository logical) {
        this.logical = logical;
    }
    private record Slot(long task, Instant start, Instant end) {}
    private static Slot slot(PlanSession s) {
        return new Slot(s.getTaskId(), s.getStartAt(), s.getEndAt());
    }
    public List<PlanSession> normalize(long owner, long plan, long revision, PlanningSnapshot snapshot,
            List<PlanningSnapshot.Allocation> allocations, String provenance, List<PlanSession> base, Instant now) {
        var cutoff = snapshot.cutoff().atZone(snapshot.zone()).toInstant();
        var protectedIds = new HashSet<Long>();
        snapshot.protectedAllocations().forEach(a -> protectedIds.add(a.id()));
        Map<Long, PlanSession> byId = new HashMap<>();
        Map<Slot, PriorityQueue<PlanSession>> editable = new HashMap<>();
        for (var row : base) {
            byId.put(row.getLogicalSessionId(), row);
            if (!protectedIds.contains(row.getLogicalSessionId()) && !row.isPinned()
                    && row.getStartAt().isAfter(cutoff)) {
                editable.computeIfAbsent(slot(row), k -> new PriorityQueue<>(
                        Comparator.comparingLong(PlanSession::getLogicalSessionId))).add(row);
            }
        }
        var ordered = allocations.stream().sorted(Comparator.comparing(PlanningSnapshot.Allocation::start)
                .thenComparing(PlanningSnapshot.Allocation::end).thenComparingLong(PlanningSnapshot.Allocation::taskId)
                .thenComparingLong(PlanningSnapshot.Allocation::id)).toList();
        List<PlanSession> result = new ArrayList<>();
        for (var a : ordered) {
            result.add(normalizeOne(owner, plan, revision, snapshot, a, provenance, now,
                    protectedIds, byId, editable));
        }
        return List.copyOf(result);
    }

    private PlanSession normalizeOne(long owner, long plan, long revision, PlanningSnapshot snapshot,
            PlanningSnapshot.Allocation a, String provenance, Instant now, java.util.Set<Long> protectedIds,
            Map<Long, PlanSession> byId, Map<Slot, PriorityQueue<PlanSession>> editable) {
        var start = a.start().atZone(snapshot.zone()).toInstant();
        var end = a.end().atZone(snapshot.zone()).toInstant();
        var original = original(a, new Slot(a.taskId(), start, end), protectedIds, byId, editable);
        long id = original == null ? logical.saveAndFlush(new StudySession(owner, plan, now)).getId()
                : original.getLogicalSessionId();
        return new PlanSession(owner, plan, revision, id, a.taskId(), start, end, a.pinned(),
                original == null ? provenance : original.getSource(),
                original == null ? null : original.getReasonFacts(),
                original == null ? null : original.getOverrideOriginAllocationId(), now);
    }

    private PlanSession original(PlanningSnapshot.Allocation a, Slot key, java.util.Set<Long> protectedIds,
            Map<Long, PlanSession> byId, Map<Slot, PriorityQueue<PlanSession>> editable) {
        if (protectedIds.contains(a.id())) {
            var row = byId.get(a.id());
            if (row == null || !slot(row).equals(key) || row.isPinned() != a.pinned()) {
                throw new IllegalStateException("Protected allocation mismatch");
            }
            return row;
        }
        var pool = editable.get(key);
        return pool == null || pool.isEmpty() ? null : pool.remove();
    }
}
