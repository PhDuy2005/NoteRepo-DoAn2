package com.uit.se.doan2.edumate.planning.service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.domain.StudySession;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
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

    private static Map<Slot, PriorityQueue<PlanSession>> editableSlots(List<PlanSession> base,
            Set<Long> protectedIds, Instant cutoff) {
        Map<Slot, PriorityQueue<PlanSession>> editable = new HashMap<>();
        for (var row : base) {
            if (!protectedIds.contains(row.getLogicalSessionId()) && !row.isPinned()
                    && row.getStartAt().isAfter(cutoff)) {
                editable.computeIfAbsent(slot(row), k -> new PriorityQueue<>(
                        Comparator.comparingLong(PlanSession::getLogicalSessionId))).add(row);
            }
        }
        return editable;
    }

    private static PlanSession take(Map<Slot, PriorityQueue<PlanSession>> editable, Slot key) {
        var pool = editable.get(key);
        return pool == null ? null : pool.poll();
    }

    /** Replay W9-03 on stored instants, without converting a DST overlap back through local time. */
    static boolean matchesPersisted(PlanningSnapshot snapshot, List<PlanSession> base,
            List<PlanSession> draft, Instant cutoff) {
        var required = snapshot.protectedAllocations().stream().map(Allocation::id)
                .collect(Collectors.toCollection(HashSet::new));
        var byId = new HashMap<Long, PlanSession>();
        for (var row : base) {
            byId.put(row.getLogicalSessionId(), row);
            if (row.isPinned() || !row.getStartAt().isAfter(cutoff)) {
                required.add(row.getLogicalSessionId());
            }
        }
        var editable = editableSlots(base, required, cutoff);
        var seen = new HashSet<Long>();
        for (var copy : draft.stream().sorted(Comparator.comparingLong(PlanSession::getLogicalSessionId)).toList()) {
            var id = copy.getLogicalSessionId();
            var expected = required.contains(id) ? byId.get(id) : take(editable, slot(copy));
            if (!seen.add(id) || !matchesCopy(expected, copy, byId.containsKey(id))) {
                return false;
            }
        }
        return byId.keySet().containsAll(required) && seen.containsAll(required);
    }

    private static boolean matchesCopy(PlanSession expected, PlanSession copy, boolean reusedId) {
        return expected == null ? !reusedId : expected.sameExecution(copy) && expected.isPinned() == copy.isPinned();
    }

    static List<Allocation> persistedAllocations(PlanningSnapshot snapshot, List<PlanSession> rows) {
        var checkedIn = snapshot.protectedAllocations().stream()
                .filter(Allocation::checkedIn).map(Allocation::id).collect(Collectors.toSet());
        return rows.stream().map(s -> new Allocation(s.getLogicalSessionId(), s.getTaskId(),
                LocalDateTime.ofInstant(s.getStartAt(), snapshot.zone()),
                LocalDateTime.ofInstant(s.getEndAt(), snapshot.zone()), s.isPinned(),
                checkedIn.contains(s.getLogicalSessionId()))).toList();
    }

    /** Preview identity without reserving logical IDs or writing a draft. */
    static List<Match> match(PlanningSnapshot snapshot, List<PlanningSnapshot.Allocation> allocations,
            List<PlanSession> base) {
        var cutoff = snapshot.cutoff().atZone(snapshot.zone()).toInstant();
        var protectedIds = snapshot.protectedAllocations().stream().map(Allocation::id).collect(Collectors.toSet());
        var byId = base.stream().collect(Collectors.toMap(PlanSession::getLogicalSessionId, row -> row));
        var editable = editableSlots(base, protectedIds, cutoff);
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
        return take(editable, key);
    }
    private static void validateProtected(PlanSession row, PlanningSnapshot.Allocation a, PlanningSnapshot snapshot) {
        if (row == null || row.getTaskId() != a.taskId() || row.isPinned() != a.pinned()
                || !java.time.LocalDateTime.ofInstant(row.getStartAt(), snapshot.zone()).equals(a.start())
                || !java.time.LocalDateTime.ofInstant(row.getEndAt(), snapshot.zone()).equals(a.end())) {
            throw new IllegalStateException("Protected allocation mismatch");
        }
    }

}
