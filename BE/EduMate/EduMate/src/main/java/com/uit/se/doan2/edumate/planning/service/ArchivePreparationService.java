package com.uit.se.doan2.edumate.planning.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.course.repository.CourseRepository;
import com.uit.se.doan2.edumate.course.service.CourseService;
import com.uit.se.doan2.edumate.course.service.CourseTaskArchiveCommand;
import com.uit.se.doan2.edumate.planning.domain.PlanRevision;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.repository.PlanRevisionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanningSessionImpactRepository;
import com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository;
import com.uit.se.doan2.edumate.profile.domain.entity.CommandReceipt;
import com.uit.se.doan2.edumate.profile.repository.CommandReceiptRepository;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;

/** Creates archive-only drafts without changing active schedules or archiving anything. */
@Service
public class ArchivePreparationService {
    private static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    private static final String ARCHIVE_IMPACT_STALE = "ARCHIVE_IMPACT_STALE";

    private final CourseService courses;
    private final StudentProfileRepository profiles;
    private final PlanningSessionImpactRepository impactSessions;
    private final WeeklyStudyPlanRepository plans;
    private final PlanRevisionRepository revisions;
    private final PlanSessionRepository sessions;
    private final Clock clock;
    private final ObjectMapper mapper;
    private final CourseRepository courseRepository;
    private final CourseTaskArchiveCommand taskArchive;
    private final CommandReceiptRepository receipts;
    private final PlanningSnapshotService snapshots;
    private final boolean enabled;
    private ManualSessionValidation manualValidation;
    private ExplanationOrigin explanationOrigin;
    @org.springframework.beans.factory.annotation.Autowired
    void setExplanationOrigin(ExplanationOrigin value) {
        this.explanationOrigin = value;
    }

    @org.springframework.beans.factory.annotation.Autowired
    void setManualValidation(ManualSessionValidation manualValidation) {
        this.manualValidation = manualValidation;
    }

    public ArchivePreparationService(
            CourseService courses,
            StudentProfileRepository profiles,
            PlanningSessionImpactRepository impactSessions,
            WeeklyStudyPlanRepository plans,
            PlanRevisionRepository revisions,
            PlanSessionRepository sessions,
            Clock clock,
            ObjectMapper mapper,
            CourseRepository courseRepository,
            CourseTaskArchiveCommand taskArchive,
            CommandReceiptRepository receipts,
            PlanningSnapshotService snapshots,
            @org.springframework.beans.factory.annotation.Value(
                            "${edumate.planning.archive-apply-enabled:false}")
                    boolean enabled,
            @org.springframework.beans.factory.annotation.Value(
                            "${edumate.course.archive-impact.session:READ_ONLY}")
                    String sessionState) {
        this.courses = courses;
        this.profiles = profiles;
        this.impactSessions = impactSessions;
        this.plans = plans;
        this.revisions = revisions;
        this.sessions = sessions;
        this.clock = clock;
        this.mapper = mapper;
        this.courseRepository = courseRepository;
        this.taskArchive = taskArchive;
        this.receipts = receipts;
        this.snapshots = snapshots;
        this.enabled = enabled && "INTEGRATED".equals(sessionState);
    }

    public record Revision(
            long planId, LocalDate weekStart, long revisionId, Long baseActiveRevisionId) {}

    public record Prepared(
            long courseId,
            long inputVersion,
            String confirmationFingerprint,
            List<Revision> revisions) {}

    @Transactional
    public Prepared prepare(long owner, long courseId, String match, Map<String, Object> body) {
        long expected = ArchiveChecks.parseVersion(match, enabled);
        String fingerprint = ArchiveChecks.parseFingerprint(body);
        var profile =
                profiles.findByOwnerForUpdate(owner)
                        .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "PROFILE_REQUIRED"));
        if (profile.getInputVersion() != expected) {
            throw error(HttpStatus.CONFLICT, ARCHIVE_IMPACT_STALE);
        }
        var course = (CourseService.CourseDto) courses.get(owner, courseId).body();
        if (course.archivedAt() != null) {
            throw error(HttpStatus.CONFLICT, "COURSE_ARCHIVED");
        }
        var impact = (CourseService.ArchiveImpact) courses.archiveImpact(owner, courseId).body();
        if (!fingerprint.equals(impact.confirmationFingerprint())) {
            throw error(HttpStatus.CONFLICT, ARCHIVE_IMPACT_STALE);
        }
        var now = clock.instant();
        var linked = impactSessions.activeForCourse(owner, courseId);
        if (ArchiveChecks.hasOngoing(linked, now)) {
            throw error(HttpStatus.CONFLICT, "ARCHIVE_BLOCKED");
        }
        var affected = linked.stream().filter(row -> row.getStartAt().isAfter(now)).toList();
        Set<Long> remove = affected.stream().map(PlanSession::getId).collect(Collectors.toSet());
        var planIds = affected.stream().map(PlanSession::getPlanId).distinct().sorted().toList();
        var archivedTasks = Set.copyOf(impact.linkedTaskIds());
        var result = new ArrayList<Revision>();
        prepareRevisions(owner, courseId, expected, fingerprint, profile.getTimezone(), now,
                remove, planIds, archivedTasks, result);
        result.sort(Comparator.comparing(Revision::weekStart));
        return new Prepared(courseId, expected, fingerprint, List.copyOf(result));
    }

    private void prepareRevisions(long owner, long courseId, long expected, String fingerprint,
            String timezone, java.time.Instant now, Set<Long> remove, List<Long> planIds,
            Set<Long> archivedTasks, List<Revision> result) {
        for (long planId : planIds) {
            var plan =
                    plans.findByOwnerIdAndIdForUpdate(owner, planId)
                            .orElseThrow(() -> error(HttpStatus.CONFLICT, ARCHIVE_IMPACT_STALE));
            Long base = plan.getActiveRevisionId();
            if (base == null) {
                throw error(HttpStatus.CONFLICT, ARCHIVE_IMPACT_STALE);
            }
            var rows =
                    sessions.findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(
                            owner, planId, base);
            var kept = rows.stream().filter(row -> !remove.contains(row.getId())).toList();
            var live =
                    snapshots.assembleForArchive(owner, plan.getWeekStart(), remove, archivedTasks);
            var validated = validateCandidate(live, kept);
            var summaryValues =
                    new java.util.HashMap<String, Object>(
                            com.uit.se.doan2.edumate.planning.engine.PlanningSummary.build(
                                    live.snapshot(), validated, "MANUAL"));
            summaryValues.put("archivePreparation", true);
            summaryValues.put("courseId", courseId);
            summaryValues.put("confirmationFingerprint", fingerprint);
            var summary = mapper.writeValueAsString(summaryValues);
            if (plan.getDraftRevisionId() != null) {
                var existing =
                        revisions
                                .findByOwnerIdAndPlanIdAndId(
                                        owner, planId, plan.getDraftRevisionId())
                                .orElseThrow(
                                        () -> error(HttpStatus.CONFLICT, "DRAFT_ALREADY_EXISTS"));
                if (!ArchiveChecks.matchesDraft(existing, expected, base)
                        || existing.getSummaryJson() == null
                        || !matchesMarker(existing.getSummaryJson(), courseId, fingerprint)) {
                    throw error(HttpStatus.CONFLICT, "DRAFT_ALREADY_EXISTS");
                }
                verifyDraftRows(owner, planId, existing.getId(), remove, rows);
                result.add(new Revision(planId, plan.getWeekStart(), existing.getId(), base));
                continue;
            }
            var revision =
                    revisions.saveAndFlush(
                            PlanRevision.draft(
                                    owner,
                                    planId,
                                    plan.reserveRevisionNumber(now),
                                    "MANUAL_DRAFT",
                                    base,
                                    expected,
                                    now,
                                    now,
                                    summary,
                                    "W5-1",
                                    timezone));
            savePreparedRows(owner, planId, revision.getId(), now, remove, rows);
            plan.publishDraft(revision.getId(), now);
            result.add(new Revision(planId, plan.getWeekStart(), revision.getId(), base));
        }
    }

    private void verifyDraftRows(long owner, long planId, long revisionId,
            Set<Long> remove, List<PlanSession> rows) {
                var expectedRows =
                        rows.stream()
                                .filter(row -> !remove.contains(row.getId()))
                                .map(row -> expectedRowKey(owner, row))
                                .toList();
                var savedRows =
                        sessions
                                .findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(
                                        owner, planId, revisionId)
                                .stream()
                                .map(ArchivePreparationService::rowKey)
                                .toList();
                if (!expectedRows.equals(savedRows)) {
                    throw error(HttpStatus.CONFLICT, "DRAFT_ALREADY_EXISTS");
                }
    }

    private void savePreparedRows(long owner, long planId, long revisionId,
            java.time.Instant now, Set<Long> remove, List<PlanSession> rows) {
            for (var row : rows) {
                if (!remove.contains(row.getId())) {
                    var copy = new PlanSession(
                                    owner,
                                    planId,
                                    revisionId,
                                    row.getLogicalSessionId(),
                                    row.getTaskId(),
                                    row.getStartAt(),
                                    row.getEndAt(),
                                    row.isPinned(),
                                    row.getSource(),
                                    row.getReasonFacts(),
                                    manualValidation.copyOrigin(owner, row),
                                    now);
                    copy.inheritExplanationOrigin(explanationOrigin.copy(row));
                    sessions.save(copy);
                }
            }
    }

    public record Confirmation(
            boolean confirmed, String confirmationFingerprint, List<Revision> revisions) {}

    public record ArchiveReceipt(
            CourseService.CourseDto course,
            long courseId,
            long inputVersion,
            String confirmationFingerprint,
            List<Revision> revisions) {}

    @Transactional
    public ArchiveReceipt archiveAndApply(
            long owner, long courseId, String match, String key, Confirmation command) {
        long expected = ArchiveChecks.validateConfirmation(enabled, match, key, command);
        var sorted =
                command.revisions().stream()
                        .sorted(Comparator.comparingLong(Revision::planId))
                        .toList();
        String hash =
                digest(
                        courseId
                                + "|"
                                + match
                                + "|"
                                + command.confirmed()
                                + "|"
                                + command.confirmationFingerprint()
                                + "|"
                                + mapper.writeValueAsString(sorted));
        var profile =
                profiles.findByOwnerForUpdate(owner)
                        .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "PROFILE_REQUIRED"));
        var replay = replay(owner, key, hash);
        if (replay != null) {
            return replay;
        }
        validateConfirmationState(command, profile.getInputVersion(), expected);
        var course = checkedCourse(owner, courseId);
        var impact = checkedImpact(owner, courseId, command.confirmationFingerprint());
        var now = clock.instant();
        var linked = impactSessions.activeForCourse(owner, courseId);
        if (ArchiveChecks.hasOngoing(linked, now)) {
            throw error(HttpStatus.CONFLICT, "ARCHIVE_BLOCKED");
        }
        var affected = linked.stream().filter(row -> row.getStartAt().isAfter(now)).toList();
        var ids = affected.stream().map(PlanSession::getPlanId).distinct().sorted().toList();
        if (!ids.equals(sorted.stream().map(Revision::planId).toList())) {
            throw error(HttpStatus.CONFLICT, ARCHIVE_IMPACT_STALE);
        }
        var removed = affected.stream().map(PlanSession::getId).collect(Collectors.toSet());
        var archivedTasks = Set.copyOf(impact.linkedTaskIds());
        applyRevisions(owner, courseId, expected, command.confirmationFingerprint(), now,
                sorted, removed, archivedTasks);
        var finalNow = clock.instant();
        if (ArchiveChecks.started(affected, finalNow)) {
            throw error(HttpStatus.CONFLICT, "ARCHIVE_BLOCKED");
        }
        taskArchive.archiveUnfinished(owner, courseId, finalNow);
        course.archive();
        profile.bumpInputVersion();
        var result =
                new ArchiveReceipt(
                        (CourseService.CourseDto) courses.get(owner, courseId).body(),
                        courseId,
                        profile.getInputVersion(),
                        command.confirmationFingerprint(),
                        sorted);
        receipts.save(
                new CommandReceipt(
                        owner,
                        "COURSE_ARCHIVE_APPLY",
                        key,
                        hash,
                        (short) 200,
                        mapper.writeValueAsString(result)));
        return result;
    }

    private void validateConfirmationState(Confirmation command, long actual, long expected) {
        if (!command.confirmed()) {
            throw error(HttpStatus.CONFLICT, "ARCHIVE_CONFIRMATION_REQUIRED");
        }
        if (actual != expected) {
            throw error(HttpStatus.CONFLICT, ARCHIVE_IMPACT_STALE);
        }
    }

    private com.uit.se.doan2.edumate.course.domain.entity.Course checkedCourse(long owner, long courseId) {
        var course =
                courseRepository
                        .findByOwnerIdAndId(owner, courseId)
                        .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND"));
        if (course.getArchivedAt() != null) {
            throw error(HttpStatus.CONFLICT, "COURSE_ARCHIVED");
        }
        return course;
    }

    private CourseService.ArchiveImpact checkedImpact(long owner, long courseId, String fingerprint) {
        var impact = (CourseService.ArchiveImpact) courses.archiveImpact(owner, courseId).body();
        if (!fingerprint.equals(impact.confirmationFingerprint())) {
            throw error(HttpStatus.CONFLICT, ARCHIVE_IMPACT_STALE);
        }
        return impact;
    }

    private ArchiveReceipt replay(long owner, String key, String hash) {
        var receipt =
                receipts.findByOwnerIdAndOperationAndIdempotencyKey(
                        owner, "COURSE_ARCHIVE_APPLY", key);
        if (receipt.isPresent()) {
            if (!hash.equals(receipt.get().requestHash())) {
                throw error(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT");
            }
            return mapper.readValue(receipt.get().responseJson(), ArchiveReceipt.class);
        }
        return null;
    }

    private void applyRevisions(long owner, long courseId, long expected, String fingerprint,
            java.time.Instant now, List<Revision> sorted, Set<Long> removed, Set<Long> archivedTasks) {
        for (var item : sorted) {
            var plan =
                    plans.findByOwnerIdAndIdForUpdate(owner, item.planId())
                            .orElseThrow(() -> error(HttpStatus.CONFLICT, ARCHIVE_IMPACT_STALE));
            var rev =
                    revisions
                            .findByOwnerIdAndPlanIdAndId(owner, item.planId(), item.revisionId())
                            .orElseThrow(() -> error(HttpStatus.CONFLICT, ARCHIVE_IMPACT_STALE));
            if (!ArchiveChecks.matchesRevision(plan, rev, item, expected)
                    || rev.getSummaryJson() == null
                    || !matchesMarker(rev.getSummaryJson(), courseId, fingerprint)) {
                throw error(HttpStatus.CONFLICT, ARCHIVE_IMPACT_STALE);
            }
            var original =
                    sessions
                            .findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(
                                    owner, item.planId(), item.baseActiveRevisionId())
                            .stream()
                            .filter(row -> !removed.contains(row.getId()))
                            .map(row -> expectedRowKey(owner, row))
                            .toList();
            var draftRows =
                    sessions.findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(
                            owner, item.planId(), item.revisionId());
            var draft = draftRows.stream().peek(row -> {
                if (!java.util.Objects.equals(manualValidation.copyOrigin(owner, row),
                        row.getOverrideOriginAllocationId())) {
                    throw error(HttpStatus.CONFLICT, ARCHIVE_IMPACT_STALE);
                }
            }).map(ArchivePreparationService::rowKey).toList();
            if (!original.equals(draft)) {
                throw error(HttpStatus.CONFLICT, ARCHIVE_IMPACT_STALE);
            }
            var live =
                    snapshots.assembleForArchive(owner, item.weekStart(), removed, archivedTasks);
            validateCandidate(live, draftRows);
            revisions
                    .findByOwnerIdAndPlanIdAndId(owner, item.planId(), item.baseActiveRevisionId())
                    .orElseThrow()
                    .supersede();
            rev.apply(now);
            plan.applyDraft(item.revisionId(), now);
        }
    }

    private boolean matchesMarker(String json, long courseId, String fingerprint) {
        if (json == null) {
            return false;
        }
        var node = mapper.readTree(json);
        return node.path("archivePreparation").asBoolean(false)
                && node.path("courseId").asLong() == courseId
                && fingerprint.equals(node.path("confirmationFingerprint").asText());
    }

    private static com.uit.se.doan2.edumate.planning.engine.PlanningEngine.Result validateCandidate(
            PlanningSnapshotService.Result live, List<PlanSession> rows) {
        var checkedIn = live.snapshot().protectedAllocations().stream()
                .filter(Allocation::checkedIn).map(Allocation::id).collect(Collectors.toSet());
        var candidate =
                rows.stream()
                        .map(
                                row ->
                                        new Allocation(
                                                row.getLogicalSessionId(),
                                                row.getTaskId(),
                                                java.time.LocalDateTime.ofInstant(
                                                        row.getStartAt(), live.snapshot().zone()),
                                                java.time.LocalDateTime.ofInstant(
                                                        row.getEndAt(), live.snapshot().zone()),
                                                row.isPinned(),
                                                checkedIn.contains(row.getLogicalSessionId())))
                        .toList();
        var result =
                com.uit.se.doan2.edumate.planning.engine.PlanningEngine.validate(
                        live.snapshot(), candidate);
        if (!result.valid()) {
            throw error(HttpStatus.CONFLICT, "PLAN_INVALID");
        }
        return result;
    }

    private List<Object> expectedRowKey(long owner, PlanSession row) {
        var key = new java.util.ArrayList<>(rowKey(row));
        key.set(key.size() - 2, manualValidation.copyOrigin(owner, row));
        key.set(key.size() - 1, explanationOrigin.copy(row));
        return key;
    }

    private static List<Object> rowKey(PlanSession row) {
        return java.util.Arrays.asList(
                row.getLogicalSessionId(),
                row.getTaskId(),
                row.getStartAt(),
                row.getEndAt(),
                row.isPinned(),
                row.getSource(),
                row.getReasonFacts(),
                row.getOverrideOriginAllocationId(),
                row.getExplanationOriginRevisionId());
    }

    private static String digest(String value) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static AppException error(HttpStatus status, String code) {
        return new AppException(status, code, code);
    }
}
