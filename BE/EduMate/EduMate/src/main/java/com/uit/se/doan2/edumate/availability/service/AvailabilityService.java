package com.uit.se.doan2.edumate.availability.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.availability.domain.AvailabilityEngine;
import com.uit.se.doan2.edumate.availability.domain.entity.BusyBlock;
import com.uit.se.doan2.edumate.availability.domain.entity.ManualOverrideAudit;
import com.uit.se.doan2.edumate.availability.repository.BusyBlockRepository;
import com.uit.se.doan2.edumate.availability.repository.ManualOverrideAuditRepository;
import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.profile.domain.entity.CommandReceipt;
import com.uit.se.doan2.edumate.profile.domain.entity.StudentProfile;
import com.uit.se.doan2.edumate.profile.repository.CommandReceiptRepository;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;

@Service
public class AvailabilityService {
    private final StudentProfileRepository profiles;
    private final BusyBlockRepository blocks;
    private final ManualOverrideAuditRepository audits;
    private final CommandReceiptRepository receipts;
    private final ObjectMapper mapper;

    public AvailabilityService(StudentProfileRepository profiles, BusyBlockRepository blocks,
            ManualOverrideAuditRepository audits, CommandReceiptRepository receipts, ObjectMapper mapper) {
        this.profiles = profiles;
        this.blocks = blocks;
        this.audits = audits;
        this.receipts = receipts;
        this.mapper = mapper;
    }

    public record Block(long id, String title, String kind, Integer weekday, LocalDate localDate,
            int startMinute, int endMinute) { }
    public record Result(int status, long version, Object body) { }
    public record Stored(long version, Block body) { }
    public record Conflict(long id, Integer weekday, LocalDate localDate, int startMinute, int endMinute) { }
    public record Input(String title, String kind, Integer weekday, LocalDate localDate, int startMinute,
            int endMinute, boolean confirmBusyOverlap, String confirmationFingerprint) { }
    public record Slots(LocalDate weekStart, String zone, int sleepStartMinute, int wakeMinute,
            List<AvailabilityEngine.DayAvailability> days, int availableMinutes) { }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Result list(long owner, LocalDate week) {
        StudentProfile profile = profile(owner);
        if (week != null) {
            AvailabilityInput.validateWeek(week);
        }
        List<Block> found = blocks.findByOwnerIdAndArchivedAtIsNull(owner).stream()
                .filter(b -> week == null || b.getLocalDate() == null
                        || (!b.getLocalDate().isBefore(week) && b.getLocalDate().isBefore(week.plusDays(7))))
                .map(this::view).toList();
        return new Result(200, profile.getInputVersion(), found);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Result slots(long owner, LocalDate week) {
        AvailabilityInput.validateWeek(week);
        StudentProfile p = profile(owner);
        var intervals = blocks.findByOwnerIdAndArchivedAtIsNull(owner).stream()
                .map(b -> new AvailabilityEngine.BusyInterval(b.getWeekday() == null ? null
                        : DayOfWeek.of(b.getWeekday()), b.getLocalDate(), b.getStartMinute(), b.getEndMinute()))
                .toList();
        var result = AvailabilityEngine.calculate(week, ZoneId.of(p.getTimezone()), p.getSleepStartMinute(),
                p.getWakeMinute(),
                p.getMaxDailyMinutes(), intervals);
        return new Result(200, p.getInputVersion(), new Slots(week, p.getTimezone(), p.getSleepStartMinute(),
                p.getWakeMinute(), result.days(), result.availableMinutes()));
    }

    @Transactional
    public Result mutate(long owner, String method, Long id, String match, String key, Map<String, Object> fields) {
        boolean create = "POST".equals(method);
        boolean delete = "DELETE".equals(method);
        validateKey(key, create || delete);
        Long expected = parseVersion(match, !create);
        Input input = delete ? null : AvailabilityInput.parse(fields);
        StudentProfile profile = profiles.findByOwnerForUpdate(owner)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "PROFILE_REQUIRED"));
        BusyBlock target = id == null ? null : blocks.findByOwnerIdAndId(owner, id)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND"));
        String operation = "AVAILABILITY_" + method;
        String hash = digest(method + " /api/v1/availability/blocks/" + (id == null ? "" : id)
                + "\n" + match + "\n" + (input == null ? "" : mapper.writeValueAsString(input)));
        Result replay = replay(owner, operation, key, hash);
        if (replay != null) {
            return replay;
        }
        checkPreconditions(target, expected, profile);
        if (delete) {
            target.archive();
        } else {
            target = saveBlock(owner, method, id, profile.getInputVersion(), input, target);
        }
        profile.bumpInputVersion();
        return finish(owner, operation, key, hash, profile, target, create, delete);
    }

    private void validateKey(String key, boolean required) {
        if (required && key == null) {
            throw invalid();
        }
        if (key != null && (key.isBlank() || key.length() > 128 || !key.matches("[!-~]+"))) {
            throw invalid();
        }
    }
    private void checkPreconditions(BusyBlock target, Long expected, StudentProfile profile) {
        if (target != null && target.getArchivedAt() != null) {
            throw error(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
        }
        if (expected != null && expected.longValue() != profile.getInputVersion()) {
            throw error(HttpStatus.CONFLICT, "STALE_INPUT");
        }
    }
    private Result finish(long owner, String operation, String key, String hash, StudentProfile profile,
            BusyBlock target, boolean create, boolean delete) {
        Block body = delete ? null : view(target);
        int status = create ? 201 : delete ? 204 : 200;
        if (key != null) {
            receipts.save(new CommandReceipt(owner, operation, key, hash, (short) status,
                    mapper.writeValueAsString(new Stored(profile.getInputVersion(), body))));
        }
        return new Result(status, profile.getInputVersion(), body);
    }

    private Result replay(long owner, String operation, String key, String hash) {
        if (key == null) {
            return null;
        }
        var receipt = receipts.findByOwnerIdAndOperationAndIdempotencyKey(owner, operation, key);
        if (receipt.isEmpty()) {
            return null;
        }
        CommandReceipt saved = receipt.get();
        if (!hash.equals(saved.requestHash())) {
            throw error(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT");
        }
        Stored stored = mapper.readValue(saved.responseJson(), Stored.class);
        return new Result(saved.responseStatus(), stored.version(), stored.body());
    }

    private BusyBlock saveBlock(long owner, String method, Long id, long version, Input input, BusyBlock target) {
        List<Conflict> conflicts = conflicts(owner, id, input);
        confirm(owner, method, id, version, input, conflicts);
        if (target == null) {
            target = new BusyBlock(owner, input.title(), input.kind(), input.weekday(),
                    input.localDate(), input.startMinute(), input.endMinute());
            if ("ONE_OFF".equals(input.kind())) {
                target.markOneOffCreated(Math.incrementExact(version));
            }
            target = blocks.saveAndFlush(target);
        } else {
            target.update(input.title(), input.kind(), input.weekday(), input.localDate(),
                    input.startMinute(), input.endMinute());
        }
        if (!conflicts.isEmpty()) {
            audits.save(new ManualOverrideAudit(owner, owner, target.getId(), mapper.writeValueAsString(
                    Map.of("operation", method, "input", input, "conflicts", conflicts))));
        }
        return target;
    }

    private List<Conflict> conflicts(long owner, Long id, Input input) {
        List<Conflict> result = new ArrayList<>();
        for (BusyBlock existing : blocks.findByOwnerIdAndArchivedAtIsNull(owner)) {
            if ((id == null || !id.equals(existing.getId())) && interval(input).overlaps(interval(existing))) {
                result.add(new Conflict(existing.getId(), existing.getWeekday(), existing.getLocalDate(),
                        Math.max(input.startMinute(), existing.getStartMinute()),
                        Math.min(input.endMinute(), existing.getEndMinute())));
            }
        }
        result.sort(Comparator.comparingLong(Conflict::id));
        return result;
    }

    private void confirm(long owner, String method, Long id, long version, Input input, List<Conflict> conflicts) {
        String fingerprint = digest(mapper.writeValueAsString(List.of(owner, method, id == null ? 0L : id,
                version, input.title(), input.kind(), input.weekday() == null ? 0 : input.weekday(),
                input.localDate() == null ? "" : input.localDate().toString(), input.startMinute(),
                input.endMinute(), conflicts)));
        if (requiresConfirmation(input, conflicts, fingerprint)) {
            throw new AppException(HttpStatus.CONFLICT, "BUSY_CONFLICT",
                    Map.of("conflicts", conflicts, "confirmationFingerprint", fingerprint));
        }
        if (conflicts.isEmpty() && input.confirmBusyOverlap()) {
            throw error(HttpStatus.CONFLICT, "STALE_INPUT");
        }
    }

    private boolean requiresConfirmation(Input input, List<Conflict> conflicts, String fingerprint) {
        return !conflicts.isEmpty() && (!input.confirmBusyOverlap()
                || !fingerprint.equals(input.confirmationFingerprint()));
    }

    private AvailabilityEngine.BusyInterval interval(Input input) {
        return new AvailabilityEngine.BusyInterval(input.weekday() == null ? null : DayOfWeek.of(input.weekday()),
                input.localDate(), input.startMinute(), input.endMinute());
    }
    private AvailabilityEngine.BusyInterval interval(BusyBlock block) {
        return new AvailabilityEngine.BusyInterval(block.getWeekday() == null ? null : DayOfWeek.of(block.getWeekday()),
                block.getLocalDate(), block.getStartMinute(), block.getEndMinute());
    }

    private Long parseVersion(String match, boolean required) {
        if (match == null) {
            if (required) {
                throw error(HttpStatus.PRECONDITION_REQUIRED, "PRECONDITION_REQUIRED");
            }
            return null;
        }
        if (!match.matches("\"input-(0|[1-9][0-9]*)\"")) {
            throw invalid();
        }
        try {
            return Long.parseLong(match.substring(7, match.length() - 1));
        } catch (NumberFormatException ex) {
            throw invalid();
        }
    }
    private StudentProfile profile(long owner) {
        return profiles.findById(owner).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "PROFILE_REQUIRED"));
    }
    private Block view(BusyBlock b) {
        return new Block(b.getId(), b.getTitle(), b.getKind(), b.getWeekday(), b.getLocalDate(),
                b.getStartMinute(), b.getEndMinute());
    }
    private String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
    private AppException invalid() {
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
    }
    private AppException error(HttpStatus status, String code) {
        return new AppException(status, code, code);
    }
}
