package com.uit.se.doan2.edumate.profile.domain;

public record ProfileValues(String fullName, String studentCode, String major, String notes, String timezone,
        int targetSessionMinutes, int maxDailyMinutes, String preferredPeriod, int sleepStartMinute, int wakeMinute) {
    public ProfileValues(String fullName, String studentCode, String major, String notes, String timezone,
            int targetSessionMinutes, int maxDailyMinutes, String preferredPeriod) {
        this(fullName, studentCode, major, notes, timezone, targetSessionMinutes, maxDailyMinutes,
                preferredPeriod, 1380, 420);
    }
    public ProfileValues {
        if (fullName == null || fullName.isBlank() || fullName.length() > 120
                || studentCode != null && studentCode.length() > 32
                || major != null && major.length() > 120 || notes != null && notes.length() > 1000
                || !"Asia/Ho_Chi_Minh".equals(timezone)
                || targetSessionMinutes < 30 || targetSessionMinutes > 120
                || maxDailyMinutes < 60 || maxDailyMinutes > 720
                || wakeMinute < 0 || wakeMinute >= sleepStartMinute || sleepStartMinute > 1440
                || 1440 - sleepStartMinute + wakeMinute < 360
                || preferredPeriod == null
                || !java.util.Set.of("MORNING", "AFTERNOON", "EVENING", "ANY").contains(preferredPeriod)) {
            throw new IllegalArgumentException("Invalid profile values");
        }
    }
}
