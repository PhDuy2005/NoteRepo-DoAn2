package com.uit.se.doan2.edumate.course.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.common.contract.PageResponse;
import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.course.domain.entity.Course;
import com.uit.se.doan2.edumate.course.repository.CourseRepository;
import com.uit.se.doan2.edumate.profile.domain.entity.CommandReceipt;
import com.uit.se.doan2.edumate.profile.domain.entity.StudentProfile;
import com.uit.se.doan2.edumate.profile.repository.CommandReceiptRepository;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;

@Service
public class CourseService {
    private static final String INPUT_HEADER = "If-Match";
    private final StudentProfileRepository profiles;
    private final CourseRepository courses;
    private final CommandReceiptRepository receipts;
    private final CourseArchiveImpactReader impactReader;
    private final ObjectMapper mapper;
    private final CourseTaskArchiveCommand taskArchive;
    private final Clock clock;

    public CourseService(
            StudentProfileRepository profiles,
            CourseRepository courses,
            CommandReceiptRepository receipts,
            CourseArchiveImpactReader impactReader,
            ObjectMapper mapper,
            CourseTaskArchiveCommand taskArchive,
            Clock clock) {
        this.profiles = profiles;
        this.courses = courses;
        this.receipts = receipts;
        this.impactReader = impactReader;
        this.mapper = mapper;
        this.taskArchive = taskArchive;
        this.clock = clock;
    }

    public record CourseDto(
            long id,
            String name,
            String code,
            String instructor,
            String color,
            Instant archivedAt) {}

    public record Result(int status, long version, Object body) {}

    public record ArchiveImpact(
            long courseId,
            long inputVersion,
            List<Long> linkedTaskIds,
            List<Long> affectedTaskIds,
            List<Long> affectedSessionIds,
            boolean blocked,
            String confirmationFingerprint) {}

    public record ArchiveResult(CourseDto course, ArchiveImpact impact) {}

    private record Stored(long version, CourseDto course, ArchiveImpact impact) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Result list(long owner, int page, int size, boolean archived) {
        StudentProfile profile = profile(owner);
        if (page < 0 || size < 1 || size > 100) {
            throw invalid(
                    Map.of("page", "Must be non-negative", "size", "Must be between 1 and 100"));
        }
        var pageable =
                PageRequest.of(page, size, Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id")));
        var found =
                archived
                        ? courses.findByOwnerIdAndArchivedAtIsNotNull(owner, pageable)
                        : courses.findByOwnerIdAndArchivedAtIsNull(owner, pageable);
        return new Result(
                200,
                profile.getInputVersion(),
                new PageResponse<>(
                        found.getContent().stream().map(this::view).toList(),
                        page,
                        size,
                        found.getTotalElements(),
                        found.getTotalPages()));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Result get(long owner, long id) {
        StudentProfile profile = profile(owner);
        Course course = course(owner, id);
        return new Result(200, profile.getInputVersion(), view(course));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Result archiveImpact(long owner, long id) {
        StudentProfile profile = profile(owner);
        Course course = course(owner, id);
        return new Result(
                200, profile.getInputVersion(), impact(owner, course, profile.getInputVersion()));
    }

    @Transactional
    public Result create(long owner, String key, Map<String, Object> body) {
        validateKey(key);
        CourseInputValidator.Fields input = CourseInputValidator.create(body);
        StudentProfile profile = lockProfile(owner);
        String operation = "COURSE_POST";
        String hash = digest("POST /api/v1/courses\n" + mapper.writeValueAsString(input));
        Result replay = replay(owner, operation, key, hash);
        if (replay != null) {
            return replay;
        }
        Course saved =
                courses.saveAndFlush(
                        new Course(
                                owner,
                                input.name(),
                                input.code(),
                                input.instructor(),
                                input.color()));
        profile.bumpInputVersion();
        return finish(owner, operation, key, hash, profile, saved, true, null);
    }

    @Transactional
    public Result patch(long owner, long id, String match, String key, Map<String, Object> body) {
        validateKey(key);
        Long expected = parseVersion(match);
        Map<String, Object> canonicalFields = CourseInputValidator.patch(body);
        StudentProfile profile = lockProfile(owner);
        Course course = course(owner, id);
        String operation = "COURSE_PATCH";
        String hash =
                digest(
                        "PATCH /api/v1/courses/"
                                + id
                                + "\n"
                                + match
                                + "\n"
                                + mapper.writeValueAsString(canonicalFields));
        Result replay = replay(owner, operation, key, hash);
        if (replay != null) {
            return replay;
        }
        checkVersion(profile, expected);
        if (course.getArchivedAt() != null) {
            throw error(HttpStatus.CONFLICT, "COURSE_ARCHIVED");
        }
        course.update(
                value(canonicalFields, CourseInputValidator.NAME, course.getName()),
                value(canonicalFields, CourseInputValidator.CODE, course.getCode()),
                value(canonicalFields, CourseInputValidator.INSTRUCTOR, course.getInstructor()),
                value(canonicalFields, CourseInputValidator.COLOR, course.getColor()));
        profile.bumpInputVersion();
        return finish(owner, operation, key, hash, profile, course, false, null);
    }

    @Transactional
    public Result archive(long owner, long id, String match, String key, Map<String, Object> body) {
        validateKey(key);
        Long expected = parseVersion(match);
        CourseInputValidator.ArchiveCommand command = CourseInputValidator.archive(body);
        StudentProfile profile = lockProfile(owner);
        Course course = course(owner, id);
        String operation = "COURSE_ARCHIVE";
        String hash =
                digest(
                        "POST /api/v1/courses/"
                                + id
                                + "/archive\n"
                                + match
                                + "\n"
                                + mapper.writeValueAsString(command));
        Result replay = replay(owner, operation, key, hash);
        if (replay != null) {
            return replay;
        }
        return archiveNew(
                owner,
                id,
                expected,
                profile,
                course,
                operation,
                key,
                hash,
                command.confirmationFingerprint());
    }

    private Result archiveNew(
            long owner,
            long id,
            Long expected,
            StudentProfile profile,
            Course course,
            String operation,
            String key,
            String hash,
            String fingerprint) {
        checkVersion(profile, expected);
        if (course.getArchivedAt() != null) {
            throw error(HttpStatus.CONFLICT, "COURSE_ARCHIVED");
        }
        ArchiveImpact current = impact(owner, course, profile.getInputVersion());
        if (current.blocked() || !fingerprint.equals(current.confirmationFingerprint())) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "ARCHIVE_CONFIRMATION_REQUIRED",
                    Map.of("impact", current));
        }
        taskArchive.archiveUnfinished(owner, id, clock.instant());
        course.archive();
        profile.bumpInputVersion();
        ArchiveImpact archivedImpact = current;
        return finish(owner, operation, key, hash, profile, course, false, archivedImpact);
    }

    private Result finish(
            long owner,
            String operation,
            String key,
            String hash,
            StudentProfile profile,
            Course course,
            boolean create,
            ArchiveImpact impact) {
        CourseDto dto = view(course);
        int status = create ? 201 : 200;
        if (key != null) {
            receipts.save(
                    new CommandReceipt(
                            owner,
                            operation,
                            key,
                            hash,
                            (short) status,
                            mapper.writeValueAsString(
                                    new Stored(profile.getInputVersion(), dto, impact))));
        }
        Object body = impact == null ? dto : new ArchiveResult(dto, impact);
        return new Result(status, profile.getInputVersion(), body);
    }

    private Result replay(long owner, String operation, String key, String hash) {
        var found = receipts.findByOwnerIdAndOperationAndIdempotencyKey(owner, operation, key);
        if (found.isEmpty()) {
            return null;
        }
        var receipt = found.get();
        if (!hash.equals(receipt.requestHash())) {
            throw error(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT");
        }
        Stored stored = mapper.readValue(receipt.responseJson(), Stored.class);
        Object response =
                stored.impact() == null
                        ? stored.course()
                        : new ArchiveResult(stored.course(), stored.impact());
        return new Result(receipt.responseStatus(), stored.version(), response);
    }

    private ArchiveImpact impact(long owner, Course course, long version) {
        var dependencies = impactReader.read(owner, course.getId());
        List<Long> linked = dependencies.linkedTaskIds().stream().sorted().toList();
        List<Long> affectedTasks = dependencies.affectedTaskIds().stream().sorted().toList();
        List<Long> affectedSessions = dependencies.affectedSessionIds().stream().sorted().toList();
        String fingerprint =
                digest(
                        mapper.writeValueAsString(
                                List.of(
                                        owner,
                                        course.getId(),
                                        version,
                                        linked,
                                        affectedTasks,
                                        affectedSessions,
                                        dependencies.blocked())));
        return new ArchiveImpact(
                course.getId(),
                version,
                linked,
                affectedTasks,
                affectedSessions,
                dependencies.blocked(),
                fingerprint);
    }

    private StudentProfile profile(long owner) {
        return profiles.findById(owner)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "PROFILE_REQUIRED"));
    }

    private StudentProfile lockProfile(long owner) {
        return profiles.findByOwnerForUpdate(owner)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "PROFILE_REQUIRED"));
    }

    private Course course(long owner, long id) {
        if (id <= 0) {
            throw error(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
        }
        return courses.findByOwnerIdAndId(owner, id)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND"));
    }

    private CourseDto view(Course course) {
        return new CourseDto(
                course.getId(),
                course.getName(),
                course.getCode(),
                course.getInstructor(),
                course.getColor(),
                course.getArchivedAt());
    }

    private void checkVersion(StudentProfile profile, Long expected) {
        if (profile.getInputVersion() != expected.longValue()) {
            throw error(HttpStatus.CONFLICT, "STALE_INPUT");
        }
    }

    private Long parseVersion(String match) {
        if (match == null) {
            throw error(HttpStatus.PRECONDITION_REQUIRED, "PRECONDITION_REQUIRED");
        }
        if (!match.matches("\"input-(0|[1-9][0-9]*)\"")) {
            throw invalid(Map.of(INPUT_HEADER, "Expected \"input-<version>\""));
        }
        try {
            return Long.parseLong(match.substring(7, match.length() - 1));
        } catch (NumberFormatException exception) {
            throw invalid(Map.of(INPUT_HEADER, "Invalid version"));
        }
    }

    private void validateKey(String key) {
        if (key == null || key.isBlank() || key.length() > 128 || !key.matches("[!-~]+")) {
            throw invalid(
                    Map.of(
                            "Idempotency-Key",
                            "Required printable ASCII key, up to 128 characters"));
        }
    }

    private String value(Map<String, Object> fields, String name, String current) {
        return fields.containsKey(name) ? (String) fields.get(name) : current;
    }

    private String digest(String value) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private AppException invalid(Map<String, String> fields) {
        return new AppException(
                HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed", fields);
    }

    private AppException error(HttpStatus status, String code) {
        return new AppException(status, code, code);
    }
}
