package com.uit.se.doan2.edumate.profile.domain.dto.request;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.springframework.http.HttpStatus;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.profile.domain.ProfileValues;

/** Keeps original JSON values and presence for strict validation and stable command hashes. */
public abstract class ProfileInput {
    private static final String ZONE = "Asia/Ho_Chi_Minh";
    private static final Set<String> FIELDS = Set.of("fullName", "studentCode", "major", "notes", "timezone",
            "targetSessionMinutes", "maxDailyMinutes", "preferredPeriod", "sleepStartMinute", "wakeMinute");
    private final Map<String, Object> fields;

    protected ProfileInput(Map<String, Object> fields) {
        this.fields = fields;
    }

    public void validateFields() {
        if (!FIELDS.containsAll(fields.keySet())) {
            throw invalid();
        }
    }

    public boolean isEmpty() {
        return fields.isEmpty();
    }

    public String canonicalJson(ObjectMapper mapper) {
        return mapper.writeValueAsString(new TreeMap<>(fields));
    }

    public ProfileValues values(ProfileValues current) {
        String name = string("fullName", current == null ? null : current.fullName(), 120, false);
        ProfileValues base = current == null
                ? new ProfileValues(name, null, null, null, ZONE, 60, 240, "ANY") : current;
        String code = string("studentCode", base.studentCode(), 32, true);
        String major = string("major", base.major(), 120, true);
        String notes = string("notes", base.notes(), 1000, true);
        String zone = string("timezone", base.timezone(), 64, false);
        String period = string("preferredPeriod", base.preferredPeriod(), 16, false);
        int target = number("targetSessionMinutes", base.targetSessionMinutes(), 30, 120);
        int max = number("maxDailyMinutes", base.maxDailyMinutes(), 60, 720);
        if (!ZONE.equals(zone)) {
            throw invalidField("timezone");
        }
        if (!Set.of("MORNING", "AFTERNOON", "EVENING", "ANY").contains(period)) {
            throw invalidField("preferredPeriod");
        }
        int sleep = number("sleepStartMinute", base.sleepStartMinute(), 0, 1440);
        int wake = number("wakeMinute", base.wakeMinute(), 0, 1439);
        if (!validSleep(sleep, wake)) {
            throw invalidField("sleepStartMinute");
        }
        return new ProfileValues(name, code, major, notes, zone, target, max, period, sleep, wake);
    }

    private boolean validSleep(int sleep, int wake) {
        return wake < sleep && 1440 - sleep + wake >= 360;
    }

    private String string(String field, String fallback, int max, boolean nullable) {
        Object value = fields.containsKey(field) ? fields.get(field) : fallback;
        if (value == null && nullable) {
            return null;
        }
        if (!(value instanceof String text) || text.length() > max || (!nullable && text.isBlank())) {
            throw invalidField(field);
        }
        return text;
    }

    private int number(String field, int fallback, int min, int max) {
        Object value = fields.containsKey(field) ? fields.get(field) : fallback;
        if (!(value instanceof Integer number) || number < min || number > max) {
            throw invalidField(field);
        }
        return number;
    }

    private AppException invalidField(String field) {
        return new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed",
                Map.of(field, "Invalid value"));
    }

    private AppException invalid() {
        return new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "VALIDATION_FAILED");
    }
}
