package com.uit.se.doan2.edumate.progress.domain;

public enum SessionOutcome {
    COMPLETED,
    PARTIALLY_COMPLETED,
    MISSED;

    /** Resolve actual minutes without deciding the amount credited to the task. */
    public int actualMinutes(int scheduledMinutes, Integer reportedMinutes) {
        if (scheduledMinutes <= 0) {
            throw new IllegalArgumentException("Thời lượng phiên học không hợp lệ.");
        }
        return switch (this) {
            case COMPLETED -> fixedActual(scheduledMinutes, reportedMinutes);
            case MISSED -> fixedActual(0, reportedMinutes);
            case PARTIALLY_COMPLETED -> partialActual(scheduledMinutes, reportedMinutes);
        };
    }

    private static int fixedActual(int actual, Integer reported) {
        if (reported != null && reported != actual) {
            throw new IllegalArgumentException("Số phút thực tế không khớp với kết quả phiên học.");
        }
        return actual;
    }

    private static int partialActual(int scheduled, Integer reported) {
        if (reported == null || reported <= 0 || reported >= scheduled) {
            throw new IllegalArgumentException("Số phút thực tế phải lớn hơn 0 và nhỏ hơn thời lượng phiên học.");
        }
        return reported;
    }
}
