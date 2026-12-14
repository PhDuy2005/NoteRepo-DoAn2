package com.uit.se.doan2.edumate.profile.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.profile.domain.ProfileValues;
import com.uit.se.doan2.edumate.profile.domain.dto.request.CreateProfileRequest;
import com.uit.se.doan2.edumate.profile.domain.dto.request.UpdateProfileRequest;
import com.uit.se.doan2.edumate.profile.domain.dto.response.ProfileResponse;
import com.uit.se.doan2.edumate.profile.domain.entity.CommandReceipt;
import com.uit.se.doan2.edumate.profile.domain.entity.StudentProfile;
import com.uit.se.doan2.edumate.profile.repository.CommandReceiptRepository;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;

@Service
public class ProfileService {
    private static final String CREATE_PROFILE = "CREATE_PROFILE";
    private final StudentProfileRepository profiles;
    private final CommandReceiptRepository receipts;
    private final ObjectMapper mapper;

    public ProfileService(StudentProfileRepository profiles, CommandReceiptRepository receipts, ObjectMapper mapper) {
        this.profiles = profiles;
        this.receipts = receipts;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public ProfileResponse get(long owner) {
        return toResponse(profiles.findById(owner)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "PROFILE_REQUIRED")));
    }

    @Transactional
    public ProfileResponse create(long owner, String key, CreateProfileRequest request) {
        validateKey(key);
        request.validateFields();
        String hash = hash(request.canonicalJson(mapper));
        profiles.lockOwner(owner).orElseThrow(() -> error(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED"));
        var receipt = receipts.findByOwnerIdAndOperationAndIdempotencyKey(owner, CREATE_PROFILE, key);
        if (receipt.isPresent()) {
            CommandReceipt existing = receipt.get();
            if (!hash.equals(existing.requestHash())) {
                throw error(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT");
            }
            return mapper.readValue(existing.responseJson(), ProfileResponse.class);
        }
        if (profiles.existsById(owner)) {
            throw error(HttpStatus.CONFLICT, "PROFILE_EXISTS");
        }
        StudentProfile entity = profiles.saveAndFlush(new StudentProfile(owner, request.values(null)));
        ProfileResponse saved = toResponse(entity);
        receipts.save(new CommandReceipt(owner, CREATE_PROFILE, key, hash, mapper.writeValueAsString(saved)));
        return saved;
    }

    @Transactional
    public ProfileResponse patch(long owner, String match, UpdateProfileRequest request) {
        long version = parseVersion(match);
        request.validateFields();
        if (request.isEmpty()) {
            throw invalid();
        }
        StudentProfile entity = profiles.findByOwnerForUpdate(owner)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "PROFILE_REQUIRED"));
        ProfileResponse current = toResponse(entity);
        if (current.inputVersion() != version) {
            throw error(HttpStatus.CONFLICT, "STALE_INPUT");
        }
        entity.update(request.values(values(entity)));
        return toResponse(entity);
    }

    private ProfileResponse toResponse(StudentProfile entity) {
        return new ProfileResponse(entity.getFullName(), entity.getStudentCode(), entity.getMajor(),
                entity.getNotes(), entity.getTimezone(),
                entity.getTargetSessionMinutes(), entity.getMaxDailyMinutes(), entity.getPreferredPeriod(),
                entity.getInputVersion(),
                entity.getCreatedAt(), entity.getUpdatedAt(), (int) entity.getSleepStartMinute(),
                (int) entity.getWakeMinute());
    }

    private ProfileValues values(StudentProfile entity) {
        return new ProfileValues(entity.getFullName(), entity.getStudentCode(), entity.getMajor(), entity.getNotes(),
                entity.getTimezone(), entity.getTargetSessionMinutes(), entity.getMaxDailyMinutes(),
                entity.getPreferredPeriod(), entity.getSleepStartMinute(), entity.getWakeMinute());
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

    private AppException invalid() {
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
    }

    private AppException error(HttpStatus status, String code) {
        return new AppException(status, code, code);
    }
}
