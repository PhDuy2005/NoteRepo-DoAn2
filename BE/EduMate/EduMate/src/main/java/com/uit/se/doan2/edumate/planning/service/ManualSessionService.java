package com.uit.se.doan2.edumate.planning.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.domain.PlanRevision;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.domain.WeeklyStudyPlan;
import com.uit.se.doan2.edumate.planning.repository.PlanRevisionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;
import com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository;
import com.uit.se.doan2.edumate.planning.service.ManualSessionValidation.Candidate;
import com.uit.se.doan2.edumate.profile.domain.entity.StudentProfile;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;
import com.uit.se.doan2.edumate.task.repository.AcademicTaskRepository;

@Service
public class ManualSessionService {
    static final long NEW_LOGICAL_ID = Long.MAX_VALUE;
    private static final String OPERATION = "PLAN_MANUAL_SESSION";

    private final StudentProfileRepository profiles;
    private final WeeklyStudyPlanRepository plans;
    private final PlanRevisionRepository revisions;
    private final PlanSessionRepository sessions;
    private final AcademicTaskRepository tasks;
    private final PlanningCommandService commands;
    private final PlanningSnapshotService snapshots;
    private final ManualSessionValidation validator;
    private final CheckedInSessions checkedIn;
    private final ManualRevisionPublisher publisher;
    private final ObjectMapper mapper;

    ManualSessionService(StudentProfileRepository profiles, WeeklyStudyPlanRepository plans,
            PlanRevisionRepository revisions, PlanSessionRepository sessions,
            AcademicTaskRepository tasks, ManualRevisionPublisher publisher,
            PlanningCommandService commands, PlanningSnapshotService snapshots,
            ManualSessionValidation validator, CheckedInSessions checkedIn, ObjectMapper mapper) {
        this.profiles = profiles;
        this.plans = plans;
        this.revisions = revisions;
        this.sessions = sessions;
        this.publisher = publisher;
        this.tasks = tasks;
        this.commands = commands;
        this.snapshots = snapshots;
        this.validator = validator;
        this.checkedIn = checkedIn;
        this.mapper = mapper;
    }

    public record Input(Long taskId, Instant startAt, Instant endAt, Boolean pinned,
            Boolean confirmBusyOverlap, String confirmationFingerprint) {}

    public record Mapping(long logicalSessionId, long allocationId) {}

    public record Result(long planId, long revisionId, long inputVersion, String state,
            List<Mapping> sessions) {}

    public enum Action { ADD, EDIT, REMOVE }

    private record Command(long planId, long revisionId, Long logicalId, String match,
            String key, Action action, Input input) {}

    record Base(WeeklyStudyPlan plan, PlanRevision revision, boolean draft) {}

    record Prepared(List<Candidate> candidates, Candidate changed, Instant now,
            ManualSessionValidation.Result validation, List<ManualSessionValidation.Conflict> conflicts,
            String fingerprint) {}

    @Transactional
    public Result edit(long owner, long planId, long revisionId, Long logicalId, String match,
            String key, Action action, Input input) {
        var command = new Command(planId, revisionId, logicalId, match, key, action, input);
        checkRequest(command);
        var profile = profiles.findByOwnerForUpdate(owner).orElseThrow(ManualSessionService::missing);
        String hash = PlanningCommandService.hash(mapper.writeValueAsString(command));
        var replay = commands.replay(owner, OPERATION, key, hash, Result.class);
        if (replay != null) {
            return replay;
        }
        var base = loadBase(owner, profile.getInputVersion(), command);
        var prepared = prepare(owner, profile, base, command);
        var result = publisher.publish(owner, profile, base, command.action(), prepared);
        commands.save(owner, OPERATION, key, hash, (short) (action == Action.ADD ? 201 : 200), result);
        return result;
    }

    private static void checkRequest(Command command) {
        PlanningCommandService.requireKey(command.key());
        if (command.match() == null) {
            throw new AppException(HttpStatus.PRECONDITION_REQUIRED, "PRECONDITION_REQUIRED",
                    "Thiếu phiên bản lịch cần chỉnh.");
        }
    }

    private Base loadBase(long owner, long inputVersion, Command command) {
        var plan = plans.findByOwnerIdAndIdForUpdate(owner, command.planId())
                .orElseThrow(ManualSessionService::missing);
        var base = revisions.findByOwnerIdAndPlanIdAndId(owner, plan.getId(), command.revisionId())
                .orElseThrow(ManualSessionService::missing);
        long revisionId = command.revisionId();
        boolean draft = Objects.equals(plan.getDraftRevisionId(), revisionId) && "DRAFT".equals(base.getState());
        boolean active = Objects.equals(plan.getActiveRevisionId(), revisionId) && "ACTIVE".equals(base.getState());
        if (!command.match().equals("\"" + revisionId + "\"") || !(draft || active)) {
            throw conflict("STALE_REVISION", "Lịch đã thay đổi. Hãy tải lại trước khi chỉnh.");
        }
        if (draft) {
            checkDraft(base, inputVersion, plan.getActiveRevisionId());
        }
        return new Base(plan, base, draft);
    }

    private void checkDraft(PlanRevision base, long inputVersion, Long activeRevision) {
        ReplanApplyValidation.checkManualDraft(base);
        if (base.getInputVersion() != inputVersion
                || !Objects.equals(base.getBaseActiveRevisionId(), activeRevision)) {
            throw conflict("STALE_INPUT", "Dữ liệu đã thay đổi. Hãy tạo lại bản nháp.");
        }
        if (base.getSummaryJson() != null
                && mapper.readTree(base.getSummaryJson()).has("archivePreparation")) {
            throw conflict("ARCHIVE_CONFIRMATION_REQUIRED", "Hãy xử lý xác nhận lưu trữ trước.");
        }
    }

    private Prepared prepare(long owner, StudentProfile profile, Base base, Command command) {
        var rows = sessions.findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(
                owner, command.planId(), command.revisionId());
        var current = command.logicalId() == null ? null : rows.stream()
                .filter(row -> command.logicalId().equals(row.getLogicalSessionId())).findFirst()
                .orElseThrow(ManualSessionService::missing);
        var snapshot = snapshot(owner, base.plan().getWeekStart()).snapshot();
        Instant now = snapshot.cutoff().atZone(snapshot.zone()).toInstant();
        boolean historical = checkEditable(owner, base, current, now);
        Candidate changed = command.action() == Action.REMOVE ? null
                : candidate(owner, current, command.input(), command.action());
        checkPinned(current, changed);
        checkTime(changed, historical, now);
        changed = replacementIfRescheduled(changed, historical, now);
        var candidates = new ArrayList<Candidate>();
        rows.stream().filter(row -> !row.getLogicalSessionId().equals(command.logicalId()))
                .map(Candidate::copy).forEach(candidates::add);
        if (changed != null) {
            candidates.add(changed);
        }
        var busy = validator.busyBlocks(owner);
        Long editableHistory = historical ? current.getLogicalSessionId() : null;
        var validation = validator.validate(owner, profile, snapshot, candidates, busy, changed, editableHistory);
        if (!validation.validation().valid()) {
            throw new AppException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_SESSION",
                    Map.of("violations", validation.validation().violations()));
        }
        var conflicts = changed == null ? List.<ManualSessionValidation.Conflict>of()
                : validator.conflicts(busy, changed, snapshot.zone());
        String fingerprint = checkConfirmation(owner, profile.getInputVersion(), command, changed, conflicts);
        return new Prepared(candidates, changed, now, validation, conflicts, fingerprint);
    }

    private static Candidate replacementIfRescheduled(Candidate changed, boolean historical, Instant now) {
        if (historical && changed != null && changed.start().isAfter(now)) {
            return new Candidate(NEW_LOGICAL_ID, changed.taskId(), changed.start(), changed.end(),
                    changed.pinned(), null);
        }
        return changed;
    }

    private PlanningSnapshotService.Result snapshot(long owner, LocalDate week) {
        try {
            return snapshots.assemble(owner, week);
        } catch (IllegalArgumentException ex) {
            throw conflict("STALE_INPUT", "Tuần này đã nằm ngoài phạm vi chỉnh lịch.");
        }
    }

    private boolean checkEditable(long owner, Base base, PlanSession current, Instant now) {
        if (current == null) {
            return false;
        }
        boolean historical = !current.getEndAt().isAfter(now);
        if (checkedIn.findLogicalIds(owner, List.of(current.getLogicalSessionId()))
                .contains(current.getLogicalSessionId())
                || !current.getStartAt().isAfter(now) && (base.draft() || !historical)) {
            throw conflict("PROTECTED_SESSION", "Phiên đang học, phiên đã được ghi nhận hoặc bản nháp đã qua giờ.");
        }
        return historical;
    }

    private static void checkPinned(PlanSession current, Candidate changed) {
        if (current != null && current.isPinned() && (changed == null || moved(current, changed))) {
            throw conflict("PROTECTED_SESSION", "Hãy bỏ ghim phiên trước khi dời, đổi công việc hoặc xóa.");
        }
    }

    private static void checkTime(Candidate changed, boolean historical, Instant now) {
        if (changed != null && !changed.start().isAfter(now)
                && (!historical || changed.end().isAfter(now))) {
            throw conflict("PROTECTED_SESSION", "Không thể tạo phiên trong quá khứ hoặc sửa phiên thành đang học.");
        }
    }

    private static boolean moved(PlanSession previous, Candidate changed) {
        return previous.getTaskId() != changed.taskId() || !previous.getStartAt().equals(changed.start())
                || !previous.getEndAt().equals(changed.end());
    }

    private Candidate candidate(long owner, PlanSession current, Input input, Action action) {
        if (input == null || empty(input)) {
            throw invalid();
        }
        var defaults = current == null ? new Input(null, null, null, false, null, null)
                : new Input(current.getTaskId(), current.getStartAt(), current.getEndAt(), current.isPinned(),
                        null, null);
        Long task = choose(input.taskId(), defaults.taskId());
        Instant start = choose(input.startAt(), defaults.startAt());
        Instant end = choose(input.endAt(), defaults.endAt());
        boolean pinned = choose(input.pinned(), defaults.pinned());
        if (!validSlot(task, start, end)) {
            throw invalid();
        }
        boolean newSession = action == Action.ADD || !task.equals(current.getTaskId());
        tasks.findByOwnerIdAndId(owner, task).orElseThrow(ManualSessionService::missing);
        return new Candidate(newSession ? NEW_LOGICAL_ID : current.getLogicalSessionId(),
                task, start, end, pinned, null);
    }

    private static <T> T choose(T proposed, T existing) {
        return proposed == null ? existing : proposed;
    }

    private static boolean empty(Input input) {
        return input.taskId() == null && input.startAt() == null && input.endAt() == null && input.pinned() == null;
    }

    private static boolean validSlot(Long task, Instant start, Instant end) {
        return task != null && task > 0 && start != null && end != null && start.isBefore(end);
    }

    private String checkConfirmation(long owner, long version, Command command, Candidate changed,
            List<ManualSessionValidation.Conflict> conflicts) {
        var input = command.input();
        if (conflicts.isEmpty()) {
            if (confirmed(input)) {
                throw conflict("STALE_INPUT", "Khoảng giờ bận đã thay đổi. Hãy xem lại trước khi lưu.");
            }
            return null;
        }
        String fingerprint = PlanningCommandService.hash(mapper.writeValueAsString(new Object[]{
                owner, version, command.action(), command.planId(), command.revisionId(),
                command.logicalId(), changed, conflicts
        }));
        if (!Boolean.TRUE.equals(input.confirmBusyOverlap()) || !fingerprint.equals(input.confirmationFingerprint())) {
            throw new AppException(HttpStatus.CONFLICT, "BUSY_CONFLICT",
                    Map.of("conflicts", conflicts, "confirmationFingerprint", fingerprint));
        }
        return fingerprint;
    }

    private static boolean confirmed(Input input) {
        return input != null && Boolean.TRUE.equals(input.confirmBusyOverlap());
    }

    private static AppException missing() {
        return new AppException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Không tìm thấy dữ liệu.");
    }

    private static AppException invalid() {
        return new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Thông tin phiên chưa hợp lệ.");
    }

    private static AppException conflict(String code, String message) {
        return new AppException(HttpStatus.CONFLICT, code, message);
    }
}
