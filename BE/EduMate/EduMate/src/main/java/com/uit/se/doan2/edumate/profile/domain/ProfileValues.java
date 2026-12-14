package com.uit.se.doan2.edumate.profile.domain;

public record ProfileValues(String fullName, String studentCode, String major, String notes, String timezone,
        int targetSessionMinutes, int maxDailyMinutes, String preferredPeriod) {
    public ProfileValues {
        if (fullName == null || fullName.isBlank() || fullName.length() > 120
                || studentCode != null && studentCode.length() > 32
                || major != null && major.length() > 120 || notes != null && notes.length() > 1000
                || !"Asia/Ho_Chi_Minh".equals(timezone)
                || targetSessionMinutes < 30 || targetSessionMinutes > 120
                || maxDailyMinutes < 60 || maxDailyMinutes > 720
                || preferredPeriod == null
                || !java.util.Set.of("MORNING", "AFTERNOON", "EVENING", "ANY").contains(preferredPeriod)) {
            throw new IllegalArgumentException("Invalid profile values");
        }
    }
}
