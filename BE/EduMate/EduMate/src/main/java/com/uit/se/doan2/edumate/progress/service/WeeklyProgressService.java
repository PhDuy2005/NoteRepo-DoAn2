package com.uit.se.doan2.edumate.progress.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;
import com.uit.se.doan2.edumate.progress.domain.WeeklyProgressSnapshot;
import com.uit.se.doan2.edumate.progress.repository.SessionCheckInRepository;
import com.uit.se.doan2.edumate.progress.repository.WeeklyProgressSnapshotRepository;

@Service
public class WeeklyProgressService {
    private final StudentProfileRepository profiles;
    private final WeeklyStudyPlanRepository plans;
    private final WeeklyProgressSnapshotRepository snapshots;
    private final SessionCheckInRepository ledger;
    private final WeeklyProgressReader reader;
    private final ObjectMapper mapper;
    private final Clock clock;

    public WeeklyProgressService(StudentProfileRepository profiles, WeeklyStudyPlanRepository plans,
            WeeklyProgressSnapshotRepository snapshots, SessionCheckInRepository ledger, WeeklyProgressReader reader,
            ObjectMapper mapper, Clock clock) {
        this.profiles = profiles;
        this.plans = plans;
        this.snapshots = snapshots;
        this.ledger = ledger;
        this.reader = reader;
        this.mapper = mapper;
        this.clock = clock;
    }

    record Finalized(WeeklyProgress summary, Map<Long, Long> eligibleAllocations, Map<Long, Long> plannedAllocations) {}

    @Transactional
    public WeeklyProgress read(long owner, LocalDate week) {
        if (week.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Tuần phải bắt đầu vào thứ Hai.");
        }
        var profile = profiles.findByOwnerForUpdate(owner).orElseThrow(() ->
                new AppException(HttpStatus.NOT_FOUND, "PROFILE_REQUIRED", "Cần hồ sơ sinh viên."));
        ZoneId zone = ZoneId.of(profile.getTimezone());
        Instant start = week.atStartOfDay(zone).toInstant();
        Instant end = week.plusWeeks(1).atStartOfDay(zone).toInstant();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        boolean finalized = !now.isBefore(end);
        Instant asOf = finalized ? end : now;
        var plan = plans.findByOwnerIdAndWeekStart(owner, week);
        if (plan.isEmpty()) {
            return new WeeklyProgress(week, asOf, ledger.versionAt(owner, asOf), finalized,
                    0, 0, 0, 0, null, 0, 0, false);
        }
        var existing = snapshots.findByOwnerIdAndPlanId(owner, plan.get().getId());
        if (existing.isPresent()) {
            return mapper.readValue(existing.get().getSnapshotJson(), Finalized.class).summary();
        }
        var snapshot = reader.snapshot(owner, plan.get().getId(), plan.get().getActiveRevisionId(), start, end, asOf);
        var facts = snapshot.facts();
        var progress = new WeeklyProgress(week, asOf, snapshot.ledgerVersion(), finalized,
                snapshot.plannedMinutes(), snapshot.actualMinutes(), facts.completedCount(),
                facts.eligibleSessionCount(), facts.completionRate(), facts.missedCount(),
                facts.partialActualMinutes(), snapshot.replanSuggested());
        if (finalized) {
            snapshots.save(new WeeklyProgressSnapshot(owner, plan.get().getId(), asOf, progress.ledgerVersion(),
                    mapper.writeValueAsString(new Finalized(progress, facts.eligibleAllocations(),
                            snapshot.plannedAllocations()))));
        }
        return progress;
    }
}
