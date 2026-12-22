package com.uit.se.doan2.edumate.progress.service;

import java.time.Instant;

import com.uit.se.doan2.edumate.progress.domain.SessionCheckIn;
import com.uit.se.doan2.edumate.progress.domain.SessionOutcome;

public record CheckInReceipt(long id, long planId, long logicalSessionId, long executedAllocationId,
        SessionOutcome outcome, int actualMinutes, int creditedMinutes, int remainingBefore,
        int remainingAfter, Integer reportedRemainingMinutes, String note, Instant recordedAt,
        long inputVersion) {
    static CheckInReceipt from(SessionCheckIn row) {
        return new CheckInReceipt(row.getId(), row.getPlanId(), row.getLogicalSessionId(),
                row.getExecutedAllocationId(), row.getOutcome(), row.getActualMinutes(),
                row.getCreditedMinutes(), row.getRemainingBefore(), row.getRemainingAfter(),
                row.getReportedRemainingMinutes(), row.getNote(), row.getRecordedAt(), row.getInputVersion());
    }

    CheckInInput normalizedInput() {
        return new CheckInInput(outcome, actualMinutes, reportedRemainingMinutes, note);
    }
}
