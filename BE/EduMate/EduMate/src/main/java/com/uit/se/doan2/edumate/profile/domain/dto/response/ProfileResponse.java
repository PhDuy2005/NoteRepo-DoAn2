package com.uit.se.doan2.edumate.profile.domain.dto.response;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonInclude;

public record ProfileResponse(String fullName, String studentCode, String major, String notes, String timezone,
        int targetSessionMinutes, int maxDailyMinutes, String preferredPeriod, long inputVersion,
        Instant createdAt, Instant updatedAt,
        @JsonInclude(JsonInclude.Include.NON_NULL) Integer sleepStartMinute,
        @JsonInclude(JsonInclude.Include.NON_NULL) Integer wakeMinute) { }
