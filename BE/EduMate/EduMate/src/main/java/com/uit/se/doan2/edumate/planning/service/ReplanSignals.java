package com.uit.se.doan2.edumate.planning.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.uit.se.doan2.edumate.availability.domain.entity.BusyBlock;
import com.uit.se.doan2.edumate.availability.repository.BusyBlockRepository;
import com.uit.se.doan2.edumate.planning.domain.ReplanSignal;
import com.uit.se.doan2.edumate.planning.domain.ReplanSignalAck;
import com.uit.se.doan2.edumate.planning.repository.ReplanSignalAckRepository;
import com.uit.se.doan2.edumate.planning.repository.ReplanSignalRepository;
import com.uit.se.doan2.edumate.progress.domain.SessionCheckIn;
import com.uit.se.doan2.edumate.progress.domain.SessionOutcome;
import com.uit.se.doan2.edumate.progress.repository.SessionCheckInRepository;

/** Called inside the owner's existing capture, publish, or apply transaction. */
@Service
public class ReplanSignals {
    public record Signal(String kind, long sourceId) {}
    private final BusyBlockRepository blocks;
    private final SessionCheckInRepository checkIns;
    private final ReplanSignalRepository runSignals;
    private final ReplanSignalAckRepository acknowledgements;
    public ReplanSignals(BusyBlockRepository blocks, SessionCheckInRepository checkIns,
            ReplanSignalRepository runSignals, ReplanSignalAckRepository acknowledgements) {
        this.blocks = blocks;
        this.checkIns = checkIns;
        this.runSignals = runSignals;
        this.acknowledgements = acknowledgements;
    }
    public List<Signal> capture(long owner, LocalDate week, long planId, ZoneId zone, Instant now) {
        Set<Signal> acknowledged = new HashSet<>();
        acknowledgements.findByOwnerIdAndWeekStart(owner, week).forEach(a ->
                acknowledged.add(new Signal(a.getSignalKind(), a.getSourceId())));
        List<Signal> result = new ArrayList<>();
        checkIns.findByOwnerIdAndPlanIdAndRecordedAtLessThanEqual(owner, planId, now).stream()
                .filter(c -> c.getOutcome() == SessionOutcome.MISSED)
                .sorted(Comparator.comparingLong(SessionCheckIn::getLedgerVersion)
                        .thenComparingLong(c -> c.getId()))
                .map(c -> new Signal("MISSED", c.getId())).filter(s -> !acknowledged.contains(s))
                .forEach(result::add);
        Instant end = week.plusWeeks(1).atStartOfDay(zone).toInstant();
        blocks.findByOwnerIdAndArchivedAtIsNull(owner).stream()
                .filter(b -> "ONE_OFF".equals(b.getKind()) && b.getReplanOneOffCreateVersion() != null)
                .filter(b -> !b.getLocalDate().isBefore(week) && b.getLocalDate().isBefore(week.plusWeeks(1)))
                .filter(b -> b.getLocalDate().atStartOfDay().plusMinutes(b.getEndMinute())
                        .atZone(zone).toInstant().isAfter(now)
                        && b.getLocalDate().atStartOfDay().plusMinutes(b.getStartMinute())
                        .atZone(zone).toInstant().isBefore(end))
                .sorted(Comparator.comparingLong((BusyBlock b) -> b.getReplanOneOffCreateVersion())
                        .thenComparingLong(b -> b.getId()))
                .map(b -> new Signal("ONE_OFF", b.getId())).filter(s -> !acknowledged.contains(s))
                .forEach(result::add);
        return List.copyOf(result);
    }
    public void persist(long runId, List<Signal> signals) {
        runSignals.saveAll(signals.stream().map(s -> new ReplanSignal(runId, s.kind(), s.sourceId())).toList());
    }
    public Instant validUntil(long owner, LocalDate week, ZoneId zone, Instant now, List<Signal> signals) {
        Set<Long> ids = new HashSet<>();
        signals.stream().filter(s -> "ONE_OFF".equals(s.kind())).forEach(s -> ids.add(s.sourceId()));
        Instant end = week.plusWeeks(1).atStartOfDay(zone).toInstant();
        return blocks.findByOwnerIdAndArchivedAtIsNull(owner).stream().filter(b -> ids.contains(b.getId()))
                .map(b -> b.getLocalDate().atStartOfDay().plusMinutes(b.getEndMinute()).atZone(zone).toInstant())
                .filter(t -> t.isAfter(now) && t.isBefore(end)).min(Comparator.naturalOrder()).orElse(end);
    }
    public void acknowledge(long owner, LocalDate week, long plan, long revision, long runId) {
        Set<Signal> existing = new HashSet<>();
        acknowledgements.findByOwnerIdAndWeekStart(owner, week).forEach(a ->
                existing.add(new Signal(a.getSignalKind(), a.getSourceId())));
        acknowledgements.saveAll(runSignals.findByRunId(runId).stream()
                .filter(s -> !existing.contains(new Signal(s.getSignalKind(), s.getSourceId())))
                .map(s -> new ReplanSignalAck(owner, week, s.getSignalKind(), s.getSourceId(), plan, revision))
                .toList());
    }
}
