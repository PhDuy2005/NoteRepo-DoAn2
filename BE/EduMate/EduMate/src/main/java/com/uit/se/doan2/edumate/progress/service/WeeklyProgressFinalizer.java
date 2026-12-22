package com.uit.se.doan2.edumate.progress.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.uit.se.doan2.edumate.progress.repository.WeeklyProgressSnapshotRepository;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "edumate.progress.finalization-enabled", havingValue = "true", matchIfMissing = true)
public class WeeklyProgressFinalizer {
    private static final Logger LOG = LoggerFactory.getLogger(WeeklyProgressFinalizer.class);
    private final WeeklyProgressSnapshotRepository snapshots;
    private final WeeklyProgressService progress;
    private final Clock clock;

    public WeeklyProgressFinalizer(WeeklyProgressSnapshotRepository snapshots, WeeklyProgressService progress,
            Clock clock) {
        this.snapshots = snapshots;
        this.progress = progress;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${edumate.progress.finalization-interval-ms:60000}",
            initialDelayString = "${edumate.progress.finalization-interval-ms:60000}")
    public void finalizeWeeks() {
        LocalDate latest = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC).minusDays(6);
        long after = 0;
        for (;;) {
            var batch = snapshots.pending(after, latest, PageRequest.of(0, 100));
            if (batch.isEmpty()) {
                return;
            }
            for (var candidate : batch) {
                try {
                    progress.read(candidate.getOwnerId(), candidate.getWeekStart());
                } catch (RuntimeException failure) {
                    LOG.warn("Unable to finalize progress for plan {}: {}", candidate.getPlanId(),
                            failure.getClass().getSimpleName());
                }
                after = candidate.getPlanId();
            }
        }
    }
}
