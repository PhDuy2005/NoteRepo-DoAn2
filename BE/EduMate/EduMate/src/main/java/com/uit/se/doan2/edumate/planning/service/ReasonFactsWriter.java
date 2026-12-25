package com.uit.se.doan2.edumate.planning.service;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

import tools.jackson.databind.ObjectMapper;

/** Captures decision-time evidence, including the original task deadline instant. */
final class ReasonFactsWriter {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private ReasonFactsWriter() { }

    static String create(String decisionType, String source, long revision, long logicalId, long taskId,
            Instant start, Instant end, Instant deadline, ZoneId zone, String preference) {
        if (deadline == null) {
            return null;
        }
        start = start.truncatedTo(ChronoUnit.MICROS);
        end = end.truncatedTo(ChronoUnit.MICROS);
        deadline = deadline.truncatedTo(ChronoUnit.MICROS);
        int hour = start.atZone(zone).getHour();
        Boolean matched = switch (preference == null ? "ANY" : preference) {
            case "MORNING" -> hour >= 5 && hour < 12;
            case "AFTERNOON" -> hour >= 12 && hour < 18;
            case "EVENING" -> hour >= 18;
            default -> null;
        };
        var codes = new ArrayList<String>();
        codes.add("DEADLINE_DISTANCE");
        if (Boolean.TRUE.equals(matched)) {
            codes.add("PREFERRED_START");
        }
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("schemaVersion", 1);
        values.put("decisionType", decisionType);
        values.put("source", source);
        values.put("originRevisionId", revision);
        values.put("logicalSessionId", logicalId);
        values.put("taskId", taskId);
        values.put("startAt", start.toString());
        values.put("endAt", end.toString());
        values.put("deadlineAt", deadline.toString());
        values.put("zoneId", zone.getId());
        values.put("durationMinutes", Duration.between(start, end).toMinutes());
        values.put("minutesBeforeDeadline", Duration.between(end, deadline).toMinutes());
        values.put("preferredPeriod", preference);
        values.put("preferredPeriodMatched", matched);
        values.put("reasonCodes", codes);
        return MAPPER.writeValueAsString(values);
    }
}
