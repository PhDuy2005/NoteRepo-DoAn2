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
    private final ManualSessionValidation validator;
    private ExplanationOrigin explanationOrigin;
    @org.springframework.beans.factory.annotation.Autowired
    void setExplanationOrigin(ExplanationOrigin value) {
        this.explanationOrigin = value;
    }
    public ReplanIdentity(StudySessionRepository logical, ManualSessionValidation validator) {
        this.logical = logical;
        this.validator = validator;
    }
    PlanSession copyProtected(long owner, long plan, long revision, PlanSession original, Instant now) {
        var copy = new PlanSession(owner, plan, revision, original.getLogicalSessionId(), original.getTaskId(),
                original.getStartAt(), original.getEndAt(), original.isPinned(), original.getSource(),
                original.getReasonFacts(), validator.copyOrigin(owner, original), now);
        copy.inheritExplanationOrigin(explanationOrigin.copy(original));
        return copy;
    }
    Long validateOrigin(long owner, PlanSession row) {
        Long origin = validator.copyOrigin(owner, row);
        if (row.getExplanationOriginRevisionId() != null) {
            explanationOrigin.copy(row);
        }
        return origin;
    }
    private record Slot(long task, Instant start, Instant end) {}
    private static Slot slot(PlanSession s) {
        return new Slot(s.getTaskId(), s.getStartAt(), s.getEndAt());
    }
    record Match(PlanningSnapshot.Allocation allocation, Instant start, Instant end, PlanSession original) { }

    /** Preview identity without reserving logical IDs or writing a draft. */
    static List<Match> match(PlanningSnapshot snapshot, List<PlanningSnapshot.Allocation> allocations,
            List<PlanSession> base) {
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
        List<Match> result = new ArrayList<>();
        for (var a : ordered) {
            var start = a.start().atZone(snapshot.zone()).toInstant();
            var end = a.end().atZone(snapshot.zone()).toInstant();
            var original = original(a, new Slot(a.taskId(), start, end), protectedIds, byId, editable, snapshot);
            result.add(original == null ? new Match(a, start, end, null)
                    : new Match(a, original.getStartAt(), original.getEndAt(), original));
        }
        return List.copyOf(result);
    }

    public List<PlanSession> normalize(long owner, long plan, long revision, PlanningSnapshot snapshot,
            List<PlanningSnapshot.Allocation> allocations, String provenance, List<PlanSession> base, Instant now,
            Map<Long, Instant> originalDeadlines) {
        return match(snapshot, allocations, base).stream()
                .map(m -> normalizeOne(owner, plan, revision, snapshot, m, provenance, now, originalDeadlines))
                .toList();
    }

    private PlanSession normalizeOne(long owner, long plan, long revision, PlanningSnapshot snapshot,
            Match match, String provenance, Instant now, Map<Long, Instant> originalDeadlines) {
        var a = match.allocation();
        var start = match.start();
        var end = match.end();
        var original = match.original();
        long id = original == null ? logical.saveAndFlush(new StudySession(owner, plan, now)).getId()
                : original.getLogicalSessionId();
        var copy = new PlanSession(owner, plan, revision, id, a.taskId(), start, end, a.pinned(),
                original == null ? provenance : original.getSource(),
                original == null ? ReasonFactsWriter.create("REPLAN", provenance, revision, id, a.taskId(),
                        start, end, originalDeadlines.get(a.taskId()), snapshot.zone(), snapshot.preferredPeriod())
                        : original.getReasonFacts(),
                original == null ? null : validator.copyOrigin(owner, original), now);
        if (original != null) {
            copy.inheritExplanationOrigin(explanationOrigin.copy(original));
        }
        return copy;
    }

    private static PlanSession original(PlanningSnapshot.Allocation a, Slot key, java.util.Set<Long> protectedIds,
            Map<Long, PlanSession> byId, Map<Slot, PriorityQueue<PlanSession>> editable, PlanningSnapshot snapshot) {
        if (protectedIds.contains(a.id())) {
            var row = byId.get(a.id());
            validateProtected(row, a, snapshot);
            return row;
        }
        var pool = editable.get(key);
        return pool == null || pool.isEmpty() ? null : pool.remove();
    }
    private static void validateProtected(PlanSession row, PlanningSnapshot.Allocation a, PlanningSnapshot snapshot) {
        if (row == null || row.getTaskId() != a.taskId() || row.isPinned() != a.pinned()
                || !java.time.LocalDateTime.ofInstant(row.getStartAt(), snapshot.zone()).equals(a.start())
                || !java.time.LocalDateTime.ofInstant(row.getEndAt(), snapshot.zone()).equals(a.end())) {
            throw new IllegalStateException("Protected allocation mismatch");
        }
    }

}
