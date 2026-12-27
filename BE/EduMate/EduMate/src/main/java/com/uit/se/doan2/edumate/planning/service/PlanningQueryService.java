package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.domain.PlanRevision;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.domain.WeeklyStudyPlan;
import com.uit.se.doan2.edumate.planning.repository.PlanRevisionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanWarningRepository;
import com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;

@Service
public class PlanningQueryService {
  private final WeeklyStudyPlanRepository plans;
  private final PlanRevisionRepository revisions;
  private final PlanSessionRepository sessions;
  private final PlanWarningRepository warnings;
  private final StudentProfileRepository profiles;
  private final CheckedInSessions checkIns;
  private final ObjectMapper mapper;
  private final Clock clock;
  private final ReplanSignals replanSignals;

  public PlanningQueryService(
      WeeklyStudyPlanRepository plans,
      PlanRevisionRepository revisions,
      PlanSessionRepository sessions,
      PlanWarningRepository warnings,
      StudentProfileRepository profiles,
      CheckedInSessions checkIns,
      ObjectMapper mapper,
      Clock clock,
      ReplanSignals replanSignals) {
    this.plans = plans;
    this.revisions = revisions;
    this.sessions = sessions;
    this.warnings = warnings;
    this.profiles = profiles;
    this.checkIns = checkIns;
    this.mapper = mapper;
    this.clock = clock;
    this.replanSignals = replanSignals;
  }

  public record Week(
      Long planId,
      LocalDate weekStart,
      Long activeRevisionId,
      Long draftRevisionId,
      Replan replan) {}

  public record Replan(
      boolean eligible,
      String unavailableReason,
      long unaddressedMissedCount,
      boolean hasNewOneOff,
      boolean recommended,
      Instant asOf,
      Instant validUntil) {}

  public record Allocation(
      long allocationId,
      long logicalSessionId,
      long taskId,
      Instant startAt,
      Instant endAt,
      boolean pinned,
      String source,
      JsonNode reasonFacts,
      Long overrideOriginAllocationId,
      @JsonInclude(JsonInclude.Include.NON_NULL) CheckedInSessions.Summary checkIn,
      boolean checkInEligible) {}

  public record Warning(
      String code, String severity, Long taskId, Integer minutes, JsonNode evidence) {}

  public record Diff(
      List<Long> added, List<Long> removed, List<Long> moved, List<Long> unchanged) {}

  public record Revision(
      long planId,
      long revisionId,
      int revisionNo,
      String state,
      String source,
      Long baseActiveRevisionId,
      long inputVersion,
      boolean stale,
      LocalDate weekStart,
      Instant cutoffAt,
      Instant createdAt,
      Instant appliedAt,
      JsonNode summary,
      List<Allocation> sessions,
      List<Warning> warnings,
      Diff diff,
      String rulesVersion,
      String zoneId,
      String weeklyStrategySummary) {}

  public record Result(long version, Object body) {}

  public record RevisionItem(
      long revisionId, int revisionNo, String state, String source, Instant createdAt) {}

  public record History(
      List<RevisionItem> items, int page, int size, long totalElements, int totalPages) {}

  @Transactional(readOnly = true)
  public Result history(long owner, long planId, int page, int size) {
    if (page < 0 || size < 1 || size > 100) {
      throw new AppException(
          HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Trang lịch sử không hợp lệ.");
    }
    var plan = plans.findByOwnerIdAndId(owner, planId).orElseThrow(PlanningQueryService::missing);
    var result =
        revisions.findByOwnerIdAndPlanIdOrderByRevisionNoDesc(
            owner, plan.getId(), PageRequest.of(page, size));
    var items =
        result.map(
            r ->
                new RevisionItem(
                    r.getId(), r.getRevisionNo(), r.getState(), r.getSource(), r.getCreatedAt()));
    return new Result(
        version(owner),
        new History(
            items.getContent(), page, size, items.getTotalElements(), items.getTotalPages()));
  }

  private long version(long owner) {
    return profiles
        .findById(owner)
        .orElseThrow(
            () -> new AppException(HttpStatus.NOT_FOUND, "PROFILE_REQUIRED", "Profile required"))
        .getInputVersion();
  }

  @Transactional(
      readOnly = true,
      isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
  public Result week(long owner, LocalDate weekStart) {
    if (weekStart.getDayOfWeek() != DayOfWeek.MONDAY) {
      throw new AppException(
          HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "weekStart must be Monday");
    }
    long version = version(owner);
    var plan = plans.findByOwnerIdAndWeekStart(owner, weekStart);
    var profile = profiles.findById(owner).orElseThrow(PlanningQueryService::missing);
    var zone = ZoneId.of(profile.getTimezone());
    var now = clock.instant();
    var today = LocalDate.ofInstant(now, zone);
    var currentWeek = today.minusDays(today.getDayOfWeek().getValue() - 1L);
    boolean eligible =
        weekStart.equals(currentWeek)
            && plan.isPresent()
            && plan.get().getActiveRevisionId() != null;
    var signals =
        eligible
            ? replanSignals.capture(owner, weekStart, plan.get().getId(), zone, now)
            : List.<ReplanSignals.Signal>of();
    long missed = signals.stream().filter(s -> s.kind().equals("MISSED")).count();
    boolean oneOff = signals.stream().anyMatch(s -> s.kind().equals("ONE_OFF"));
    var status =
        new Replan(
            eligible,
            eligible
                ? null
                : weekStart.equals(currentWeek) ? "ACTIVE_PLAN_REQUIRED" : "REPLAN_WINDOW_CLOSED",
            missed,
            oneOff,
            missed >= 2 || oneOff,
            now,
            eligible ? replanSignals.validUntil(owner, weekStart, zone, now, signals) : null);
    return new Result(
        version,
        plan.map(
                p ->
                    new Week(
                        p.getId(),
                        p.getWeekStart(),
                        p.getActiveRevisionId(),
                        p.getDraftRevisionId(),
                        status))
            .orElseGet(() -> new Week(null, weekStart, null, null, status)));
  }

  public record Explanation(
      long planId,
      long revisionId,
      long logicalSessionId,
      String status,
      String text,
      List<Map<String, Object>> factors) {}

  @Transactional(readOnly = true)
  public Result explanation(long owner, long planId, long revisionId, long logicalSessionId) {
    if (planId <= 0 || revisionId <= 0 || logicalSessionId <= 0) {
      throw new AppException(
          HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed");
    }
    long currentVersion = version(owner);
    plans.findByOwnerIdAndId(owner, planId).orElseThrow(PlanningQueryService::missing);
    var revision =
        revisions
            .findByOwnerIdAndPlanIdAndId(owner, planId, revisionId)
            .orElseThrow(PlanningQueryService::missing);
    var row =
        sessions
            .findByOwnerIdAndPlanIdAndRevisionIdAndLogicalSessionId(
                owner, planId, revisionId, logicalSessionId)
            .orElseThrow(PlanningQueryService::missing);
    var reader = new ReasonFactsReader(mapper);
    var rendered = renderExplanation(owner, planId, logicalSessionId, revision, row, reader);
    var explanation =
        rendered == null
            ? new Explanation(
                planId, revisionId, logicalSessionId, "INSUFFICIENT_EVIDENCE", null, List.of())
            : new Explanation(
                planId,
                revisionId,
                logicalSessionId,
                "GROUNDED",
                rendered.text(),
                rendered.factors());
    return new Result(currentVersion, explanation);
  }

  private ExplanationRenderer.Result renderExplanation(long owner, long planId,
      long logicalSessionId, PlanRevision revision, PlanSession row, ReasonFactsReader reader) {
    Long v1OriginId = reader.originRevisionId(row.getReasonFacts());
    Long originId = v1OriginId != null ? v1OriginId : row.getExplanationOriginRevisionId();
    PlanSession origin = null;
    String zone = null;
    if (originId != null) {
      origin =
          sessions
              .findByOwnerIdAndPlanIdAndRevisionIdAndLogicalSessionId(
                  owner, planId, originId, logicalSessionId)
              .orElse(null);
      var originRevision =
          revisions.findByOwnerIdAndPlanIdAndId(owner, planId, originId).orElse(null);
      if (originRevision != null && (v1OriginId != null || legacyOriginal(originRevision))) {
        zone = originRevision.getZoneId();
      }
    } else if (legacyOriginal(revision)) {
      origin = row;
      zone = revision.getZoneId();
    }
    var facts = reader.read(row, origin, zone);
    var rendered = facts == null ? null : new ExplanationRenderer().render(facts);
    return rendered;
  }

  @Transactional(readOnly = true)
  public Result revision(long owner, long planId, long revisionId) {
    if (planId <= 0 || revisionId <= 0) {
      throw new AppException(
          HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed");
    }
    long version = version(owner);
    var plan = plans.findByOwnerIdAndId(owner, planId).orElseThrow(PlanningQueryService::missing);
    var revision =
        revisions
            .findByOwnerIdAndPlanIdAndId(owner, planId, revisionId)
            .orElseThrow(PlanningQueryService::missing);
    var summaries = checkIns.allocationSummaries(owner, revisionId);
    var startSnapshots = committedStarts(owner, plan, revision);
    var rows =
        sessions.findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(
            owner, planId, revisionId);
    var allocations =
        rows.stream()
            .map(
                s ->
                    new Allocation(
                        s.getId(),
                        s.getLogicalSessionId(),
                        s.getTaskId(),
                        s.getStartAt(),
                        s.getEndAt(),
                        s.isPinned(),
                        s.getSource(),
                        json(s.getReasonFacts()),
                        s.getOverrideOriginAllocationId(),
                        summaries.get(s.getId()),
                        !summaries.containsKey(s.getId())
                            && s.sameExecution(startSnapshots.get(s.getLogicalSessionId()))))
            .toList();
    var foundWarnings =
        warnings.findByOwnerIdAndPlanIdAndRevisionIdOrderByIdAsc(owner, planId, revisionId).stream()
            .map(
                w ->
                    new Warning(
                        w.getCode(),
                        w.getSeverity(),
                        w.getTaskId(),
                        w.getMinutes(),
                        json(w.getEvidenceJson())))
            .toList();
    return new Result(
        version,
        new Revision(
            planId,
            revisionId,
            revision.getRevisionNo(),
            revision.getState(),
            revision.getSource(),
            revision.getBaseActiveRevisionId(),
            revision.getInputVersion(),
            revision.getState().equals("DRAFT") && revision.getInputVersion() != version,
            plan.getWeekStart(),
            revision.getCutoffAt(),
            revision.getCreatedAt(),
            revision.getAppliedAt(),
            json(revision.getSummaryJson()),
            allocations,
            foundWarnings,
            diff(
                owner,
                planId,
                revision.getBaseActiveRevisionId(),
                allocations,
                "REPLAN".equals(revision.getSource())),
            revision.getRulesVersion(),
            revision.getZoneId(),
            new WeeklyStrategyRenderer()
                .render(
                    rows, revision.getZoneId(), validatedEvidence(owner, planId, revision, rows))));
  }

  private Map<Long, ExplanationRenderer.Facts> validatedEvidence(
      long owner, long planId, PlanRevision revision, List<PlanSession> rows) {
    var reader = new ReasonFactsReader(mapper);
    var originIds =
        rows.stream()
            .map(row -> evidenceOriginId(reader, row))
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    var logicalIds =
        rows.stream()
            .map(PlanSession::getLogicalSessionId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    Map<Long, PlanRevision> originRevisions =
        originIds.isEmpty()
            ? Map.of()
            : revisions.findByOwnerIdAndPlanIdAndIdIn(owner, planId, originIds).stream()
                .collect(Collectors.toMap(PlanRevision::getId, Function.identity()));
    record OriginKey(Long revisionId, Long logicalId) {}
    Map<OriginKey, PlanSession> origins =
        originIds.isEmpty() || logicalIds.isEmpty()
            ? Map.of()
            : sessions
                .findByOwnerIdAndPlanIdAndRevisionIdInAndLogicalSessionIdIn(
                    owner, planId, originIds, logicalIds)
                .stream()
                .collect(
                    Collectors.toMap(
                        s -> new OriginKey(s.getRevisionId(), s.getLogicalSessionId()),
                        Function.identity()));
    var result = new java.util.HashMap<Long, ExplanationRenderer.Facts>();
    for (var row : rows) {
      var facts = validatedRow(reader, row, revision, originRevisions,
          id -> origins.get(new OriginKey(id, row.getLogicalSessionId())));
      if (facts != null) {
        result.put(row.getLogicalSessionId(), facts);
      }
    }
    return result;
  }

  private static ExplanationRenderer.Facts validatedRow(ReasonFactsReader reader, PlanSession row,
      PlanRevision revision, Map<Long, PlanRevision> originRevisions,
      Function<Long, PlanSession> lookup) {
      Long v1Id = reader.originRevisionId(row.getReasonFacts());
      Long id = evidenceOriginId(reader, row);
      var original = id == null ? null : lookup.apply(id);
      var originalRevision = id == null ? null : originRevisions.get(id);
      String zone =
          originalRevision != null && (v1Id != null || legacyOriginal(originalRevision))
              ? originalRevision.getZoneId()
              : null;
      if (id == null && legacyOriginal(revision)) {
        original = row;
        zone = revision.getZoneId();
      }
      var facts = reader.read(row, original, zone);
    return facts;
  }

  private static Long evidenceOriginId(ReasonFactsReader reader, PlanSession row) {
    Long v1Id = reader.originRevisionId(row.getReasonFacts());
    return v1Id != null ? v1Id : row.getExplanationOriginRevisionId();
  }

  private static boolean legacyOriginal(PlanRevision revision) {
    return "GENERATE".equals(revision.getSource()) && revision.getBaseActiveRevisionId() == null;
  }

  private JsonNode json(String value) {
    return value == null ? null : mapper.readTree(value);
  }

  private Diff diff(
      long owner, long planId, Long baseId, List<Allocation> current, boolean replan) {
    var base =
        baseId == null
            ? List.<Allocation>of()
            : sessions
                .findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(owner, planId, baseId)
                .stream()
                .map(
                    s ->
                        new Allocation(
                            s.getId(),
                            s.getLogicalSessionId(),
                            s.getTaskId(),
                            s.getStartAt(),
                            s.getEndAt(),
                            s.isPinned(),
                            s.getSource(),
                            json(s.getReasonFacts()),
                            s.getOverrideOriginAllocationId(),
                            null,
                            false))
                .toList();
    Map<Long, Allocation> before =
        base.stream().collect(Collectors.toMap(Allocation::logicalSessionId, Function.identity()));
    Map<Long, Allocation> after =
        current.stream()
            .collect(Collectors.toMap(Allocation::logicalSessionId, Function.identity()));
    var added =
        after.keySet().stream()
            .filter(
                id ->
                    !before.containsKey(id)
                        || before.get(id).taskId() != after.get(id).taskId()
                        || replan && changed(before.get(id), after.get(id)))
            .sorted()
            .toList();
    var removed =
        before.keySet().stream()
            .filter(
                id ->
                    !after.containsKey(id)
                        || before.get(id).taskId() != after.get(id).taskId()
                        || replan && changed(before.get(id), after.get(id)))
            .sorted()
            .toList();
    var moved =
        after.keySet().stream()
            .filter(before::containsKey)
            .filter(id -> !replan)
            .filter(id -> before.get(id).taskId() == after.get(id).taskId())
            .filter(id -> changed(before.get(id), after.get(id)))
            .sorted()
            .toList();
    var unchanged =
        after.keySet().stream()
            .filter(before::containsKey)
            .filter(id -> before.get(id).taskId() == after.get(id).taskId())
            .filter(id -> !changed(before.get(id), after.get(id)))
            .sorted()
            .toList();
    return new Diff(added, removed, moved, unchanged);
  }

  private boolean changed(Allocation a, Allocation b) {
    return !a.startAt().equals(b.startAt()) || !a.endAt().equals(b.endAt());
  }

  private Map<Long, PlanSession> committedStarts(
      long owner, WeeklyStudyPlan plan, PlanRevision revision) {
    if (!"ACTIVE".equals(revision.getState())
        || revision.getId() == null
        || !Objects.equals(plan.getActiveRevisionId(), revision.getId())) {
      return Map.of();
    }
    var zone = ZoneId.of(revision.getZoneId());
    var weekEnd = plan.getWeekStart().plusWeeks(1).atStartOfDay(zone).toInstant();
    var now = clock.instant();
    if (!now.isBefore(weekEnd)) {
      return Map.of();
    }
    return sessions
        .startedAtEffectiveRevision(
            owner, plan.getId(), plan.getWeekStart().atStartOfDay(zone).toInstant(), weekEnd, now)
        .stream()
        .collect(
            Collectors.toMap(
                PlanSession::getLogicalSessionId, Function.identity(), (first, later) -> first));
  }

  private static AppException missing() {
    return new AppException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Resource not found");
  }
}
