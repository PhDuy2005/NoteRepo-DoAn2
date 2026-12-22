package com.uit.se.doan2.edumate.progress.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.repository.PlanRevisionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;
import com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository;
import com.uit.se.doan2.edumate.profile.domain.entity.CommandReceipt;
import com.uit.se.doan2.edumate.profile.repository.CommandReceiptRepository;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;
import com.uit.se.doan2.edumate.progress.domain.SessionCheckIn;
import com.uit.se.doan2.edumate.progress.repository.SessionCheckInRepository;
import com.uit.se.doan2.edumate.progress.repository.WeeklyProgressSnapshotRepository;
import com.uit.se.doan2.edumate.task.repository.AcademicTaskRepository;

@Service
public class CheckInService {
    private static final String OPERATION = "SESSION_CHECK_IN";
    private final StudentProfileRepository profiles;
    private final WeeklyStudyPlanRepository plans;
    private final PlanRevisionRepository revisions;
    private final PlanSessionRepository allocations;
    private final AcademicTaskRepository tasks;
    private final SessionCheckInRepository ledger;
    private final WeeklyProgressSnapshotRepository snapshots;
    private final CommandReceiptRepository receipts;
    private final ObjectMapper mapper;
    private final Clock clock;

    public CheckInService(StudentProfileRepository profiles, WeeklyStudyPlanRepository plans,
            PlanRevisionRepository revisions, PlanSessionRepository allocations, AcademicTaskRepository tasks,
            SessionCheckInRepository ledger, WeeklyProgressSnapshotRepository snapshots,
            CommandReceiptRepository receipts, ObjectMapper mapper, Clock clock) {
        this.profiles = profiles;
        this.plans = plans;
        this.revisions = revisions;
        this.allocations = allocations;
        this.tasks = tasks;
        this.ledger = ledger;
        this.snapshots = snapshots;
        this.receipts = receipts;
        this.mapper = mapper;
        this.clock = clock;
    }

    public record Target(long ownerId, long planId, long revisionId, long logicalId) {}

    @Transactional
    public CheckInReceipt record(Target target, String match, String key, CheckInInput input) {
        requireHeaders(match, key);
        long owner = target.ownerId();
        var profile = profiles.findByOwnerForUpdate(owner).orElseThrow(CheckInService::missing);
        var plan = plans.findByOwnerIdAndId(owner, target.planId()).orElseThrow(CheckInService::missing);
        var revision = revisions.findByOwnerIdAndPlanIdAndId(owner, target.planId(), target.revisionId())
                .orElseThrow(CheckInService::missing);
        var existing = ledger.findByOwnerIdAndPlanIdAndLogicalSessionId(owner, target.planId(), target.logicalId());
        var requested = allocations.findByOwnerIdAndPlanIdAndRevisionIdAndLogicalSessionId(
                owner, target.planId(), target.revisionId(), target.logicalId());
        var executed = existing.map(row -> allocations.findByOwnerIdAndId(owner, row.getExecutedAllocationId())
                .orElseThrow(CheckInService::missing)).orElseGet(() -> requested.orElseThrow(CheckInService::missing));
        var normalized = input.normalize(duration(executed));
        String hash = hash(target.planId(), target.logicalId(), normalized);
        var replay = replay(owner, key, hash);
        if (replay != null) {
            return replay;
        }
        if (existing.isPresent()) {
            var original = CheckInReceipt.from(existing.get());
            if (!original.normalizedInput().equals(normalized)) {
                throw conflict("CHECK_IN_EXISTS", "Phiên học đã được ghi nhận.");
            }
            saveReceipt(owner, key, hash, original);
            return original;
        }
        if (!match.equals("\"" + target.revisionId() + "\"")
                || !Objects.equals(plan.getActiveRevisionId(), revision.getId())
                || !"ACTIVE".equals(revision.getState())) {
            throw conflict("STALE_REVISION", "Lịch tuần đã thay đổi.");
        }
        var task = tasks.findByOwnerIdAndId(owner, executed.getTaskId()).orElseThrow(CheckInService::missing);
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        ZoneId zone = ZoneId.of(revision.getZoneId());
        var weekStart = plan.getWeekStart().atStartOfDay(zone).toInstant();
        var weekEnd = plan.getWeekStart().plusWeeks(1).atStartOfDay(zone).toInstant();
        var original = committedAllocation(target, executed, weekStart, weekEnd, now);
        int before = task.getRemainingMinutes();
        int credited = task.creditProgress(normalized.actualMinutes(), now);
        profile.recordProgress();
        var row = ledger.saveAndFlush(new SessionCheckIn(original, normalized.outcome(),
                normalized.actualMinutes(), credited, before, normalized.reportedRemainingMinutes(),
                normalized.note(), profile.getInputVersion(), profile.getLedgerVersion(), now));
        var receipt = CheckInReceipt.from(row);
        saveReceipt(owner, key, hash, receipt);
        return receipt;
    }

    private PlanSession committedAllocation(Target target, PlanSession requested,
            Instant weekStart, Instant weekEnd, Instant now) {
        if (!now.isBefore(weekEnd) || snapshots.existsByOwnerIdAndPlanId(target.ownerId(), target.planId())) {
            throw conflict("WEEK_CLOSED", "Tuần học đã chốt tiến độ.");
        }
        if (requested.getStartAt().isAfter(now)) {
            throw new AppException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_SESSION", "Phiên học chưa bắt đầu.");
        }
        return allocations.startedAtEffectiveRevision(target.ownerId(), target.planId(), weekStart, weekEnd, now)
                .stream().filter(row -> row.getLogicalSessionId().equals(requested.getLogicalSessionId()))
                .findFirst().filter(row -> row.sameExecution(requested))
                .orElseThrow(() -> conflict("PROTECTED_SESSION", "Phiên học đã thay đổi so với lịch tại lúc bắt đầu."));
    }

    private static int duration(PlanSession row) {
        return Math.toIntExact(ChronoUnit.MINUTES.between(row.getStartAt(), row.getEndAt()));
    }

    private CheckInReceipt replay(long owner, String key, String hash) {
        return receipts.findByOwnerIdAndOperationAndIdempotencyKey(owner, OPERATION, key).map(receipt -> {
            if (!receipt.requestHash().equals(hash)) {
                throw conflict("IDEMPOTENCY_CONFLICT", "Khóa gửi lại đã được sử dụng cho nội dung khác.");
            }
            return mapper.readValue(receipt.responseJson(), CheckInReceipt.class);
        }).orElse(null);
    }

    private void saveReceipt(long owner, String key, String hash, CheckInReceipt receipt) {
        receipts.save(new CommandReceipt(owner, OPERATION, key, hash, mapper.writeValueAsString(receipt)));
    }

    private String hash(long plan, long logical, CheckInInput input) {
        try {
            var request = mapper.writeValueAsString(java.util.List.of(plan, logical, input));
            var digest = MessageDigest.getInstance("SHA-256").digest(request.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static void requireHeaders(String match, String key) {
        if (match == null || match.isBlank()) {
            throw new AppException(HttpStatus.PRECONDITION_REQUIRED,
                    "PRECONDITION_REQUIRED", "Cần phiên bản lịch.");
        }
        if (key == null || key.isBlank() || key.length() > 128) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Khóa gửi lại không hợp lệ.");
        }
    }

    private static AppException missing() {
        return new AppException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Không tìm thấy phiên học.");
    }

    private static AppException conflict(String code, String message) {
        return new AppException(HttpStatus.CONFLICT, code, message);
    }
}
