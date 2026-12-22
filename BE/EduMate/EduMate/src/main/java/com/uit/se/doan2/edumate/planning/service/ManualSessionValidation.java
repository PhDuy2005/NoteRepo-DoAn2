package com.uit.se.doan2.edumate.planning.service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.availability.domain.entity.BusyBlock;
import com.uit.se.doan2.edumate.availability.repository.BusyBlockRepository;
import com.uit.se.doan2.edumate.availability.repository.ManualOverrideAuditRepository;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;
import com.uit.se.doan2.edumate.profile.domain.entity.StudentProfile;

@Component
class ManualSessionValidation {
    private final BusyBlockRepository blocks;
    private final ManualOverrideAuditRepository audits;
    private final PlanSessionRepository sessions;
    private final ObjectMapper mapper;

    ManualSessionValidation(BusyBlockRepository blocks, ManualOverrideAuditRepository audits,
            PlanSessionRepository sessions, ObjectMapper mapper) {
        this.blocks = blocks;
        this.audits = audits;
        this.sessions = sessions;
        this.mapper = mapper;
    }

    record Candidate(long logicalId, long taskId, Instant start, Instant end, boolean pinned,
            PlanSession previous) {
        static Candidate copy(PlanSession row) {
            return new Candidate(row.getLogicalSessionId(), row.getTaskId(), row.getStartAt(),
                    row.getEndAt(), row.isPinned(), row);
        }

        Allocation local(ZoneId zone, boolean checkedIn) {
            return new Allocation(logicalId, taskId, LocalDateTime.ofInstant(start, zone),
                    LocalDateTime.ofInstant(end, zone), pinned, checkedIn);
        }
    }

    record Conflict(long blockId, Instant startAt, Instant endAt) {}

    List<BusyBlock> busyBlocks(long owner) {
        return blocks.findByOwnerIdAndArchivedAtIsNull(owner);
    }

    List<Conflict> conflicts(List<BusyBlock> busy, Candidate row, ZoneId zone) {
        var day = LocalDateTime.ofInstant(row.start(), zone).toLocalDate();
        return busy.stream()
                .filter(b -> b.getLocalDate() != null ? day.equals(b.getLocalDate())
                        : Objects.equals(b.getWeekday(), day.getDayOfWeek().getValue()))
                .map(b -> new Conflict(b.getId(),
                        day.atStartOfDay().plusMinutes(b.getStartMinute()).atZone(zone).toInstant(),
                        day.atStartOfDay().plusMinutes(b.getEndMinute()).atZone(zone).toInstant()))
                .filter(c -> row.start().isBefore(c.endAt()) && c.startAt().isBefore(row.end()))
                .sorted(Comparator.comparing(Conflict::blockId))
                .toList();
    }

    record Result(PlanningSnapshot snapshot, PlanningEngine.Result validation) {}

    Result validate(long owner, StudentProfile profile, PlanningSnapshot snapshot, List<Candidate> rows,
            List<BusyBlock> busy, Candidate confirmationCandidate) {
        return validate(owner, profile, snapshot, rows, busy, confirmationCandidate, null);
    }

    Result validate(long owner, StudentProfile profile, PlanningSnapshot snapshot, List<Candidate> rows,
            List<BusyBlock> busy, Candidate confirmationCandidate, Long editableHistory) {
        var protectedRows = snapshot.protectedAllocations().stream()
                .filter(a -> a.checkedIn() || !a.start().isAfter(snapshot.cutoff()))
                .filter(a -> !Objects.equals(a.id(), editableHistory)).toList();
        var protectedById = protectedRows.stream().collect(java.util.stream.Collectors.toMap(
                Allocation::id, a -> a));
        var localRows = rows.stream().map(row -> {
            var protectedRow = protectedById.get(row.logicalId());
            return row.local(snapshot.zone(), protectedRow != null && protectedRow.checkedIn());
        }).toList();
        var authorized = new HashSet<Long>();
        for (var row : rows) {
            if (!awake(profile, row, snapshot.zone())) {
                continue;
            }
            var conflicts = conflicts(busy, row, snapshot.zone());
            if (!conflicts.isEmpty() && (row.equals(confirmationCandidate) || hasAudit(owner, row, conflicts))) {
                authorized.add(row.logicalId());
            }
        }
        var manual = new PlanningSnapshot(owner, snapshot.weekStart(), snapshot.cutoff(), snapshot.zone(),
                snapshot.rulesVersion(), snapshot.dailyCapMinutes(), snapshot.preferredDurationMinutes(),
                snapshot.preferredPeriod(), snapshot.unavailable(), snapshot.tasks(), protectedRows);
        Set<Long> historicalEdits = editableHistory != null && confirmationCandidate != null
                && !confirmationCandidate.local(snapshot.zone(), false).end().isAfter(snapshot.cutoff())
                ? Set.of(confirmationCandidate.logicalId()) : Set.of();
        return new Result(manual, PlanningEngine.validateManual(manual, localRows, authorized, historicalEdits));
    }

    Map<Long, Long> preservedOrigins(long owner, StudentProfile profile, List<PlanSession> active,
            List<Allocation> protectedRows, List<BusyBlock> busy, Instant now, ZoneId zone) {
        var protectedIds = new HashSet<>(protectedRows.stream().map(Allocation::id).toList());
        var origins = new HashMap<Long, Long>();
        for (var row : active) {
            if (!protectedIds.contains(row.getLogicalSessionId())) {
                continue;
            }
            Long origin = preservedOrigin(owner, profile, row, busy, now, zone);
            if (origin != null) {
                origins.put(row.getLogicalSessionId(), origin);
            }
        }
        return Map.copyOf(origins);
    }

    private Long preservedOrigin(long owner, StudentProfile profile, PlanSession row, List<BusyBlock> busy,
            Instant now, ZoneId zone) {
        Long originId = copyOrigin(owner, row);
        if (originId == null || !row.getStartAt().isAfter(now)) {
            return originId;
        }
        var candidate = Candidate.copy(row);
        var conflicts = conflicts(busy, candidate, zone);
        return awake(profile, candidate, zone) && (conflicts.isEmpty() || hasAudit(owner, candidate, conflicts))
                ? originId : null;
    }

    private static boolean awake(StudentProfile profile, Candidate row, ZoneId zone) {
        var local = row.local(zone, false);
        var day = local.start().toLocalDate().atStartOfDay();
        return !local.start().isBefore(day.plusMinutes(profile.getWakeMinute()))
                && !local.end().isAfter(day.plusMinutes(profile.getSleepStartMinute()));
    }

    private boolean hasAudit(long owner, Candidate row, List<Conflict> conflicts) {
        if (row.previous() == null) {
            return false;
        }
        long originId = origin(row.previous());
        var source = sessions.findByOwnerIdAndId(owner, originId).orElse(null);
        if (source == null || source.getLogicalSessionId() != row.logicalId()
                || source.getTaskId() != row.taskId() || source.isPinned() != row.pinned()
                || !source.getStartAt().equals(row.start()) || !source.getEndAt().equals(row.end())) {
            return false;
        }
        return audits.findByOwnerIdAndAllocationId(owner, originId)
                .map(audit -> {
                    var saved = mapper.treeToValue(mapper.readTree(audit.detailsJson()).path("conflicts"),
                            Conflict[].class);
                    return List.of(saved).equals(conflicts);
                })
                .orElse(false);
    }

    static long origin(PlanSession row) {
        return row.getOverrideOriginAllocationId() == null ? row.getId() : row.getOverrideOriginAllocationId();
    }

    Long copyOrigin(long owner, PlanSession row) {
        if (row.getOverrideOriginAllocationId() == null && !"MANUAL".equals(row.getSource())) {
            return null;
        }
        long originId = origin(row);
        return audits.findByOwnerIdAndAllocationId(owner, originId).isPresent() ? originId : null;
    }
}
