package com.uit.se.doan2.edumate.task.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.common.contract.PageResponse;
import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.course.repository.CourseRepository;
import com.uit.se.doan2.edumate.profile.domain.entity.CommandReceipt;
import com.uit.se.doan2.edumate.profile.domain.entity.StudentProfile;
import com.uit.se.doan2.edumate.profile.repository.CommandReceiptRepository;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;
import com.uit.se.doan2.edumate.task.domain.AcademicTask;
import com.uit.se.doan2.edumate.task.repository.AcademicTaskRepository;

@Service
public class TaskService {
    private final AcademicTaskRepository tasks;
    private final CourseRepository courses;
    private final StudentProfileRepository profiles;
    private final CommandReceiptRepository receipts;
    private final ObjectMapper mapper;
    private final Clock clock;

    public TaskService(
            AcademicTaskRepository tasks,
            CourseRepository courses,
            StudentProfileRepository profiles,
            CommandReceiptRepository receipts,
            ObjectMapper mapper,
            Clock clock) {
        this.tasks = tasks;
        this.courses = courses;
        this.profiles = profiles;
        this.receipts = receipts;
        this.mapper = mapper;
        this.clock = clock;
    }

    public record Dto(
            long id,
            long courseId,
            String title,
            String type,
            Instant deadlineAt,
            int estimatedMinutes,
            int remainingMinutes,
            BigDecimal importance,
            String status,
            Instant completedAt,
            Instant archivedAt) {}

    public record Impact(
            long taskId, long inputVersion, boolean blocked, String confirmationFingerprint) {}

    public record Result(int status, long version, Object body) {}

    private record Stored(long version, Dto task) {}

    @Transactional(readOnly = true)
    public Result list(
            long owner,
            int page,
            int size,
            boolean archived,
            Long course,
            String status,
            Instant from,
            Instant to) {
        var profile = profile(owner);
        validateFilters(page, size, status, from, to);
        var sort =
                Sort.by(
                        Sort.Order.asc("deadlineAt"),
                        Sort.Order.desc("importanceTenths"),
                        Sort.Order.asc("id"));
        Instant asOf = now();
        var found =
                tasks.search(
                        owner,
                        archived,
                        course,
                        from,
                        to,
                        status,
                        asOf,
                        PageRequest.of(page, size, sort));
        return new Result(
                200,
                profile.getInputVersion(),
                new PageResponse<>(
                        found.getContent().stream().map(t -> view(t, asOf)).toList(),
                        page,
                        size,
                        found.getTotalElements(),
                        found.getTotalPages()));
    }

    @Transactional(readOnly = true)
    public Result get(long owner, long id) {
        var profile = profile(owner);
        return new Result(200, profile.getInputVersion(), view(task(owner, id)));
    }

    @Transactional(readOnly = true)
    public Result impact(long owner, long id) {
        var profile = profile(owner);
        var task = task(owner, id);
        return new Result(
                200, profile.getInputVersion(), impact(owner, task, profile.getInputVersion()));
    }

    @Transactional
    public Result create(long owner, String match, String key, Map<String, Object> body) {
        validateKey(key);
        long version = version(match);
        TaskInputValidator.Input input = TaskInputValidator.parse(body, null);
        var profile = lock(owner);
        String operation = "TASK_POST";
        String hash =
                hash(
                        "POST\n"
                                + match
                                + "\n"
                                + mapper.writeValueAsString(new java.util.TreeMap<>(body)));
        Result replay = replay(owner, operation, key, hash);
        if (replay != null) {
            return replay;
        }
        check(profile, version);
        activeCourse(owner, input.courseId());
        future(input.deadlineAt());
        var task =
                tasks.saveAndFlush(
                        new AcademicTask(
                                owner,
                                input.courseId(),
                                input.title(),
                                input.type(),
                                input.deadlineAt(),
                                input.estimatedMinutes(),
                                input.importance()));
        profile.bumpInputVersion();
        return finish(owner, operation, key, hash, profile, task, 201);
    }

    @Transactional
    public Result patch(long owner, long id, String match, String key, Map<String, Object> body) {
        validateKey(key);
        long version = version(match);
        var profile = lock(owner);
        var task = task(owner, id);
        String op = "TASK_PATCH";
        String hash =
                hash(
                        "PATCH "
                                + id
                                + "\n"
                                + match
                                + "\n"
                                + mapper.writeValueAsString(new java.util.TreeMap<>(body)));
        Result replay = replay(owner, op, key, hash);
        if (replay != null) {
            return replay;
        }
        check(profile, version);
        if (task.getArchivedAt() != null || task.getCompletedAt() != null) {
            throw error(HttpStatus.CONFLICT, "TASK_IMMUTABLE");
        }
        TaskInputValidator.Input input = TaskInputValidator.parse(body, task);
        activeCourse(owner, input.courseId());
        if (body.containsKey("deadlineAt")) {
            future(input.deadlineAt());
        }
        try {
            task.update(
                    input.courseId(),
                    input.title(),
                    input.type(),
                    input.deadlineAt(),
                    input.estimatedMinutes(),
                    input.importance());
        } catch (IllegalStateException ex) {
            throw error(HttpStatus.CONFLICT, "ESTIMATE_REQUIRES_REESTIMATE");
        }
        profile.bumpInputVersion();
        return finish(owner, op, key, hash, profile, task, 200);
    }

    @Transactional
    public Result command(
            long owner,
            long id,
            String match,
            String key,
            Map<String, Object> body,
            boolean archive) {
        validateKey(key);
        long version = version(match);
        var profile = lock(owner);
        var task = task(owner, id);
        String op = archive ? "TASK_ARCHIVE" : "TASK_COMPLETE";
        String hash =
                hash(
                        op
                                + id
                                + "\n"
                                + match
                                + "\n"
                                + mapper.writeValueAsString(new java.util.TreeMap<>(body)));
        Result replay = replay(owner, op, key, hash);
        if (replay != null) {
            return replay;
        }
        check(profile, version);
        applyCommand(owner, version, task, body, archive);
        profile.bumpInputVersion();
        return finish(owner, op, key, hash, profile, task, 200);
    }

    private void applyCommand(
            long owner,
            long version,
            AcademicTask task,
            Map<String, Object> body,
            boolean archive) {
        if (archive) {
            applyArchive(owner, version, task, body);
        } else {
            applyCompletion(task, body);
        }
    }

    private void applyArchive(
            long owner, long version, AcademicTask task, Map<String, Object> body) {
        if (!body.keySet().equals(Set.of("confirmationFingerprint"))
                || !impact(owner, task, version)
                        .confirmationFingerprint()
                        .equals(body.get("confirmationFingerprint"))) {
            throw error(HttpStatus.CONFLICT, "ARCHIVE_CONFIRMATION_REQUIRED");
        }
        if (task.getArchivedAt() != null) {
            throw error(HttpStatus.CONFLICT, "TASK_ARCHIVED");
        }
        task.archive(now());
    }

    private void applyCompletion(AcademicTask task, Map<String, Object> body) {
        if (!body.isEmpty()) {
            throw invalid("body");
        }
        if (task.getArchivedAt() != null || task.getCompletedAt() != null) {
            throw error(HttpStatus.CONFLICT, "TASK_IMMUTABLE");
        }
        task.complete(now());
    }

    private void validateFilters(int page, int size, String status, Instant from, Instant to) {
        if (page < 0
                || size < 1
                || size > 100
                || (status != null
                        && !Set.of("PENDING", "IN_PROGRESS", "OVERDUE", "COMPLETED")
                                .contains(status))
                || invalidRange(from, to)) {
            throw invalid("filter");
        }
    }

    private boolean invalidRange(Instant from, Instant to) {
        return from != null && to != null && from.isAfter(to);
    }

    private Result finish(
            long owner,
            String op,
            String key,
            String hash,
            StudentProfile profile,
            AcademicTask task,
            int status) {
        Dto dto = view(task);
        receipts.save(
                new CommandReceipt(
                        owner,
                        op,
                        key,
                        hash,
                        (short) status,
                        mapper.writeValueAsString(new Stored(profile.getInputVersion(), dto))));
        return new Result(status, profile.getInputVersion(), dto);
    }

    private Result replay(long owner, String op, String key, String hash) {
        var found = receipts.findByOwnerIdAndOperationAndIdempotencyKey(owner, op, key);
        if (found.isEmpty()) {
            return null;
        }
        var receipt = found.get();
        if (!hash.equals(receipt.requestHash())) {
            throw error(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT");
        }
        var stored = mapper.readValue(receipt.responseJson(), Stored.class);
        return new Result(receipt.responseStatus(), stored.version(), stored.task());
    }

    private Dto view(AcademicTask t) {
        return view(t, now());
    }

    private Dto view(AcademicTask t, Instant asOf) {
        return new Dto(
                t.getId(),
                t.getCourseId(),
                t.getTitle(),
                t.getType(),
                t.getDeadlineAt(),
                t.getEstimatedMinutes(),
                t.getRemainingMinutes(),
                BigDecimal.valueOf(t.getImportanceTenths(), 1),
                t.status(asOf),
                t.getCompletedAt(),
                t.getArchivedAt());
    }

    private Impact impact(long owner, AcademicTask task, long version) {
        return new Impact(
                task.getId(),
                version,
                false,
                hash(owner + ":" + task.getId() + ":" + version + ":" + task.getArchivedAt()));
    }

    private AcademicTask task(long owner, long id) {
        return tasks.findByOwnerIdAndId(owner, id)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND"));
    }

    private StudentProfile profile(long owner) {
        return profiles.findById(owner)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "PROFILE_REQUIRED"));
    }

    private StudentProfile lock(long owner) {
        return profiles.findByOwnerForUpdate(owner)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "PROFILE_REQUIRED"));
    }

    private void activeCourse(long owner, long id) {
        var c =
                courses.findByOwnerIdAndId(owner, id)
                        .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND"));
        if (c.getArchivedAt() != null) {
            throw error(HttpStatus.CONFLICT, "COURSE_ARCHIVED");
        }
    }

    private void future(Instant date) {
        if (!date.isAfter(now())) {
            throw invalid("deadlineAt");
        }
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private void check(StudentProfile p, long v) {
        if (p.getInputVersion() != v) {
            throw error(HttpStatus.CONFLICT, "STALE_INPUT");
        }
    }

    private long version(String v) {
        if (v == null) {
            throw error(HttpStatus.PRECONDITION_REQUIRED, "PRECONDITION_REQUIRED");
        }
        if (!v.matches("\\\"input-(0|[1-9][0-9]*)\\\"")) {
            throw invalid("If-Match");
        }
        try {
            return Long.parseLong(v.substring(7, v.length() - 1));
        } catch (NumberFormatException e) {
            throw invalid("If-Match");
        }
    }

    private void validateKey(String k) {
        if (k == null || k.isBlank() || k.length() > 128 || !k.matches("[!-~]+")) {
            throw invalid("Idempotency-Key");
        }
    }

    private String hash(String value) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private AppException invalid(String field) {
        return new AppException(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_FAILED",
                "Request validation failed",
                Map.of(field, "Invalid value"));
    }

    private AppException error(HttpStatus status, String code) {
        return new AppException(status, code, code);
    }
}
