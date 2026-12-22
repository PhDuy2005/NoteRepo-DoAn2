package com.uit.se.doan2.edumate.progress.service;

import java.time.Instant;
import java.time.LocalDate;

public record WeeklyProgress(LocalDate weekStart, Instant asOf, long ledgerVersion,
        boolean finalized, int plannedMinutes, int actualMinutes, int completedCount,
        int eligibleSessionCount, Double completionRate, int missedCount,
        int partialActualMinutes, boolean replanSuggested) {}
