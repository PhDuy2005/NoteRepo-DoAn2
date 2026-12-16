package com.uit.se.doan2.edumate.planning.service;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.common.error.AppException;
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
  private final ObjectMapper mapper;

  public PlanningQueryService(
      WeeklyStudyPlanRepository plans,
      PlanRevisionRepository revisions,
      PlanSessionRepository sessions,
      PlanWarningRepository warnings,
      StudentProfileRepository profiles,
      ObjectMapper mapper) {
    this.plans = plans;
    this.revisions = revisions;
    this.sessions = sessions;
    this.warnings = warnings;
    this.profiles = profiles;
    this.mapper = mapper;
  }

  public record Week(
      Long planId, LocalDate weekStart, Long activeRevisionId, Long draftRevisionId) {}

  public record Allocation(
      long allocationId,
      long logicalSessionId,
      long taskId,
      Instant startAt,
      Instant endAt,
      boolean pinned,
      String source,
      JsonNode reasonFacts,
      Long overrideOriginAllocationId) {}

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
      String zoneId) {}

  public record Result(long version, Object body) {}

  private long version(long owner) {
    return profiles
        .findById(owner)
        .orElseThrow(
            () -> new AppException(HttpStatus.NOT_FOUND, "PROFILE_REQUIRED", "Profile required"))
        .getInputVersion();
  }

  @Transactional(readOnly = true)
  public Result week(long owner, LocalDate weekStart) {
    if (weekStart.getDayOfWeek() != DayOfWeek.MONDAY) {
      throw new AppException(
          HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "weekStart must be Monday");
    }
    long version = version(owner);
    var plan = plans.findByOwnerIdAndWeekStart(owner, weekStart);
    return new Result(
        version,
        plan.map(
                p ->
                    new Week(
                        p.getId(),
                        p.getWeekStart(),
                        p.getActiveRevisionId(),
                        p.getDraftRevisionId()))
            .orElseGet(() -> new Week(null, weekStart, null, null)));
  }

  @Transactional(readOnly = true)
  public Result revision(long owner, long planId, long revisionId) {
    long version = version(owner);
    var plan = plans.findByOwnerIdAndId(owner, planId).orElseThrow(PlanningQueryService::missing);
    var revision =
        revisions
            .findByOwnerIdAndPlanIdAndId(owner, planId, revisionId)
            .orElseThrow(PlanningQueryService::missing);
    var allocations =
        sessions
            .findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(owner, planId, revisionId)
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
                        s.getOverrideOriginAllocationId()))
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
            diff(owner, planId, revision.getBaseActiveRevisionId(), allocations),
            revision.getRulesVersion(),
            revision.getZoneId()));
  }

  private JsonNode json(String value) {
    return value == null ? null : mapper.readTree(value);
  }

  private Diff diff(long owner, long planId, Long baseId, List<Allocation> current) {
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
                            s.getOverrideOriginAllocationId()))
                .toList();
    Map<Long, Allocation> before =
        base.stream().collect(Collectors.toMap(Allocation::logicalSessionId, Function.identity()));
    Map<Long, Allocation> after =
        current.stream()
            .collect(Collectors.toMap(Allocation::logicalSessionId, Function.identity()));
    var added =
        after.keySet().stream()
            .filter(
                id -> !before.containsKey(id) || before.get(id).taskId() != after.get(id).taskId())
            .sorted()
            .toList();
    var removed =
        before.keySet().stream()
            .filter(
                id -> !after.containsKey(id) || before.get(id).taskId() != after.get(id).taskId())
            .sorted()
            .toList();
    var moved =
        after.keySet().stream()
            .filter(before::containsKey)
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

  private static AppException missing() {
    return new AppException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Resource not found");
  }
}
