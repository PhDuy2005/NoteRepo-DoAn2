package com.uit.se.doan2.edumate.profile;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.common.error.AppException;

@Service
public class ProfileService {
    private static final String ZONE = "Asia/Ho_Chi_Minh";
    private static final Set<String> FIELDS = Set.of("fullName", "studentCode", "major", "notes", "timezone",
            "targetSessionMinutes", "maxDailyMinutes", "preferredPeriod");
    private static final String CREATE_PROFILE = "CREATE_PROFILE";
    private final StudentProfileRepository profiles;
    private final CommandReceiptRepository receipts;
    private final ObjectMapper mapper;

    public ProfileService(StudentProfileRepository profiles, CommandReceiptRepository receipts, ObjectMapper mapper) {
        this.profiles = profiles;
        this.receipts = receipts;
        this.mapper = mapper;
    }

    public record Profile(String fullName, String studentCode, String major, String notes, String timezone,
            int targetSessionMinutes, int maxDailyMinutes, String preferredPeriod, long inputVersion,
            Instant createdAt, Instant updatedAt) { }

    @Transactional(readOnly = true)
    public Profile get(long owner) {
        return toResponse(profiles.findById(owner)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "PROFILE_REQUIRED")));
    }

    @Transactional
    public Profile create(long owner, String key, Map<String, Object> body) {
        validateKey(key);
        validateFields(body);
        String hash = hash(mapper.writeValueAsString(new TreeMap<>(body)));
        profiles.lockOwner(owner).orElseThrow(() -> error(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED"));
        var receipt = receipts.findByOwnerIdAndOperationAndIdempotencyKey(owner, CREATE_PROFILE, key);
        if (receipt.isPresent()) {
            CommandReceipt existing = receipt.get();
            if (!hash.equals(existing.requestHash())) {
                throw error(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT");
            }
            return mapper.readValue(existing.responseJson(), Profile.class);
        }
        if (profiles.existsById(owner)) {
            throw error(HttpStatus.CONFLICT, "PROFILE_EXISTS");
        }
        StudentProfile entity = profiles.saveAndFlush(new StudentProfile(owner, values(build(body, null))));
        Profile saved = toResponse(entity);
        receipts.save(new CommandReceipt(owner, CREATE_PROFILE, key, hash, mapper.writeValueAsString(saved)));
        return saved;
    }

    @Transactional
    public Profile patch(long owner, String match, Map<String, Object> body) {
        long version = parseVersion(match);
        validateFields(body);
        if (body.isEmpty()) {
            throw invalid();
        }
        StudentProfile entity = profiles.findByOwnerForUpdate(owner)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "PROFILE_REQUIRED"));
        Profile current = toResponse(entity);
        if (current.inputVersion() != version) {
            throw error(HttpStatus.CONFLICT, "STALE_INPUT");
        }
        entity.update(values(build(body, current)));
        return toResponse(entity);
    }

    private Profile toResponse(StudentProfile entity) {
        return new Profile(entity.fullName, entity.studentCode, entity.major, entity.notes, entity.timezone,
                entity.targetSessionMinutes, entity.maxDailyMinutes, entity.preferredPeriod, entity.inputVersion,
                entity.createdAt, entity.updatedAt);
    }

    private ProfileValues values(Profile profile) {
        return new ProfileValues(profile.fullName(), profile.studentCode(), profile.major(), profile.notes(),
                profile.timezone(), profile.targetSessionMinutes(), profile.maxDailyMinutes(),
                profile.preferredPeriod());
    }

    private Profile build(Map<String, Object> body, Profile current) {
        Profile base = current == null ? new Profile(null, null, null, null, ZONE, 60, 240, "ANY", 0, null, null)
                : current;
        String name = string(body, "fullName", base.fullName(), 120, false);
        String code = string(body, "studentCode", base.studentCode(), 32, true);
        String major = string(body, "major", base.major(), 120, true);
        String notes = string(body, "notes", base.notes(), 1000, true);
        String zone = string(body, "timezone", base.timezone(), 64, false);
        String period = string(body, "preferredPeriod", base.preferredPeriod(), 16, false);
        int target = number(body, "targetSessionMinutes", base.targetSessionMinutes(), 30, 120);
        int max = number(body, "maxDailyMinutes", base.maxDailyMinutes(), 60, 720);
        if (!ZONE.equals(zone)) {
            throw invalidField("timezone");
        }
        if (!Set.of("MORNING", "AFTERNOON", "EVENING", "ANY").contains(period)) {
            throw invalidField("preferredPeriod");
        }
        return new Profile(name, code, major, notes, zone, target, max, period, 0, null, null);
    }

    private String string(Map<String, Object> body, String field, String fallback, int max, boolean nullable) {
        Object value = body.containsKey(field) ? body.get(field) : fallback;
        if (value == null && nullable) {
            return null;
        }
        if (!(value instanceof String text) || text.length() > max || (!nullable && text.isBlank())) {
            throw invalidField(field);
        }
        return text;
    }

    private int number(Map<String, Object> body, String field, int fallback, int min, int max) {
        Object value = body.containsKey(field) ? body.get(field) : fallback;
        if (!(value instanceof Integer number) || number < min || number > max) {
            throw invalidField(field);
        }
        return number;
    }

    private void validateFields(Map<String, Object> body) {
        if (!FIELDS.containsAll(body.keySet())) {
            throw invalid();
        }
    }

    private void validateKey(String key) {
        if (key == null || key.isBlank() || key.length() > 128 || !key.matches("[!-~]+")) {
            throw invalid();
        }
    }

    private long parseVersion(String match) {
        if (match == null) {
            throw error(HttpStatus.PRECONDITION_REQUIRED, "PRECONDITION_REQUIRED");
        }
        if (!match.matches("\"input-(0|[1-9][0-9]*)\"")) {
            throw invalid();
        }
        try {
            return Long.parseLong(match.substring(7, match.length() - 1));
        } catch (NumberFormatException exception) {
            throw invalid();
        }
    }

    private String hash(String input) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(("POST /api/v1/profile\n" + input).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private AppException invalidField(String field) {
        return new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed",
                Map.of(field, "Invalid value"));
    }

    private AppException invalid() {
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
    }

    private AppException error(HttpStatus status, String code) {
        return new AppException(status, code, code);
    }
}
