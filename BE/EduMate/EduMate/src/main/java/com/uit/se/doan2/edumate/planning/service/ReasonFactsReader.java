package com.uit.se.doan2.edumate.planning.service;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;

/** Validates a v1 snapshot against its persisted original before rendering. */
public final class ReasonFactsReader {
  private static final String KEY_SCHEMA_VERSION = "schemaVersion";
  private static final String KEY_ORIGIN_REVISION_ID = "originRevisionId";
  private static final String KEY_DEADLINE_AT = "deadlineAt";
  private static final String KEY_DURATION_MINUTES = "durationMinutes";
  private static final String KEY_MINUTES_BEFORE_DEADLINE = "minutesBeforeDeadline";
  private static final Set<String> KEYS =
      Set.of(
          KEY_SCHEMA_VERSION,
          "decisionType",
          "source",
          KEY_ORIGIN_REVISION_ID,
          "logicalSessionId",
          "taskId",
          "startAt",
          "endAt",
          KEY_DEADLINE_AT,
          "zoneId",
          KEY_DURATION_MINUTES,
          KEY_MINUTES_BEFORE_DEADLINE,
          "preferredPeriod",
          "preferredPeriodMatched",
          "reasonCodes");
  private static final ObjectMapper STRICT =
      JsonMapper.builder(
              JsonFactory.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build())
          .build();

  public ReasonFactsReader(ObjectMapper mapper) {
    java.util.Objects.requireNonNull(mapper);
  }

  /** This untrusted ID is only a lookup hint; read() verifies the complete origin. */
  public Long originRevisionId(String json) {
    try {
      if (json == null) {
        return null;
      }
      JsonNode node = STRICT.readTree(json);
      if (!node.isObject() || !node.has(KEY_SCHEMA_VERSION) || !node.has(KEY_ORIGIN_REVISION_ID)) {
        return null;
      }
      JsonNode id = node.get(KEY_ORIGIN_REVISION_ID);
      return id.isIntegralNumber() && id.canConvertToLong() && id.longValue() > 0
          ? id.longValue()
          : null;
    } catch (RuntimeException ex) {
      return null;
    }
  }

  public ExplanationRenderer.Facts read(PlanSession row, PlanSession origin, String originZone) {
    try {
      if (missingInput(row, originZone)) {
        return null;
      }
      JsonNode n = STRICT.readTree(row.getReasonFacts());
      if (!n.isObject()) {
        return null;
      }
      if (!n.has(KEY_SCHEMA_VERSION)) {
        return readLegacy(row, origin, n, originZone);
      }
      if (!Validation.structure(n, origin)) {
        return null;
      }
      String decision = n.get("decisionType").textValue(), source = n.get("source").textValue();
      if (!Validation.identity(n, row, origin, decision, source)) {
        return null;
      }
      ZoneId zone = originZone(n, originZone);
      Instant start = instant(n.get("startAt").textValue()),
          end = instant(n.get("endAt").textValue()),
          deadline = instant(n.get(KEY_DEADLINE_AT).textValue());
      long duration = Duration.between(start, end).toMinutes(),
          minutes = Duration.between(end, deadline).toMinutes();
      if (!validTiming(n, row, start, end, duration, minutes)) {
        return null;
      }
      boolean matched = Validation.matched(n, start, zone);
      JsonNode p = n.get("preferredPeriod");
      String period = p.isNull() ? null : p.textValue();
      return new ExplanationRenderer.Facts(
          decision, end, deadline, duration, minutes, period, matched);
    } catch (RuntimeException ex) {
      return null;
    }
  }

  private static boolean missingInput(PlanSession row, String originZone) {
    return row.getReasonFacts() == null || originZone == null;
  }

  private static ZoneId originZone(JsonNode n, String originZone) {
    String zoneName = n.get("zoneId").textValue();
    ZoneId zone = ZoneId.of(zoneName);
    if (!zoneName.equals(originZone)) {
      throw new IllegalArgumentException();
    }
    return zone;
  }

  private static boolean validTiming(JsonNode n, PlanSession row, Instant start, Instant end,
      long duration, long minutes) {
      if (!start.equals(row.getStartAt()) || !end.equals(row.getEndAt()) || !start.isBefore(end)) {
        return false;
      }
      if (duration <= 0
          || duration != n.get(KEY_DURATION_MINUTES).longValue()
          || minutes != n.get(KEY_MINUTES_BEFORE_DEADLINE).longValue()) {
        return false;
      }
    return true;
  }

  private ExplanationRenderer.Facts readLegacy(
      PlanSession row, PlanSession origin, JsonNode n, String originZone) {
    if (!Validation.legacy(n, row, origin)) {
      return null;
    }
    Instant deadline = instant(n.get(KEY_DEADLINE_AT).textValue());
    ZoneId zone = ZoneId.of(originZone);
    if (zone.getRules().getValidOffsets(deadline.atZone(zone).toLocalDateTime()).size() != 1) {
      return null;
    }
    long duration = Duration.between(row.getStartAt(), row.getEndAt()).toMinutes();
    long minutes = Duration.between(row.getEndAt(), deadline).toMinutes();
    if (duration <= 0
        || row.getEndAt().isAfter(deadline)
        || duration != n.get(KEY_DURATION_MINUTES).longValue()
        || minutes != n.get(KEY_MINUTES_BEFORE_DEADLINE).longValue()) {
      return null;
    }
    return new ExplanationRenderer.Facts(
        "LEGACY", row.getEndAt(), deadline, duration, minutes, null, false);
  }

  private static final class Validation {
    private static boolean matched(JsonNode n, Instant start, ZoneId zone) {
      JsonNode p = n.get("preferredPeriod"), m = n.get("preferredPeriodMatched");
      String period = periodValue(p);
      boolean matched = false;
      if (period == null || period.equals("ANY")) {
        if (!m.isNull()) {
          throw new IllegalArgumentException();
        }
      } else {
        int hour = start.atZone(zone).getHour();
        boolean expected = expectedPeriod(period, hour);
        if (!m.isBoolean() || m.booleanValue() != expected) {
          throw new IllegalArgumentException();
        }
        matched = expected;
      }
      validateCodes(n, matched);
      return matched;
    }

    private static String periodValue(JsonNode p) {
      return p.isNull() ? null : p.isTextual() ? p.textValue() : "INVALID";
    }

    private static boolean expectedPeriod(String period, int hour) {
      return
            switch (period) {
              case "MORNING" -> hour >= 5 && hour < 12;
              case "AFTERNOON" -> hour >= 12 && hour < 18;
              case "EVENING" -> hour >= 18;
              default -> throw new IllegalArgumentException();
            };
    }

    private static void validateCodes(JsonNode n, boolean matched) {
      JsonNode codes = n.get("reasonCodes");
      if (!codes.isArray()
          || codes.size() != (matched ? 2 : 1)
          || !"DEADLINE_DISTANCE".equals(codes.get(0).textValue())
          || matched && !"PREFERRED_START".equals(codes.get(1).textValue())) {
        throw new IllegalArgumentException();
      }
    }

    private static boolean legacy(JsonNode n, PlanSession row, PlanSession origin) {
    if (origin == null
        || origin.getExplanationOriginRevisionId() != null
        || origin.getReasonFacts() == null
        || !row.sameExecution(origin)
        || !row.getOwnerId().equals(origin.getOwnerId())
        || !row.getPlanId().equals(origin.getPlanId())
        || !row.getSource().equals(origin.getSource())
        || !n.equals(STRICT.readTree(origin.getReasonFacts()))) {
      return false;
    }
    return legacyFields(n, row);
    }

    private static boolean validLegacyContent(JsonNode n, PlanSession row) {
      if (!Set.of("AI", "RULE_BASED").contains(row.getSource())
        || !n.get("code").isTextual()
        || !"AVAILABLE_BEFORE_DEADLINE".equals(n.get("code").textValue())
        || !n.get("text").isTextual()
        || !n.get("preferredPeriodMatched").isBoolean()
        || !n.get(KEY_DEADLINE_AT).isTextual()) {
      return false;
    }
      return true;
    }

    private static boolean legacyFields(JsonNode n, PlanSession row) {
    Set<String> keys =
        Set.of(
            "code",
            KEY_DURATION_MINUTES,
            KEY_DEADLINE_AT,
            KEY_MINUTES_BEFORE_DEADLINE,
            "preferredPeriodMatched",
            "text");
    if (n.size() != keys.size()) {
      return false;
    }
    for (String key : keys) {
      if (!n.has(key)) {
        return false;
      }
    }
    if (!validLegacyContent(n, row)) {
      return false;
    }
    for (String key : List.of(KEY_DURATION_MINUTES, KEY_MINUTES_BEFORE_DEADLINE)) {
      if (!n.get(key).isIntegralNumber() || !n.get(key).canConvertToLong()) {
        return false;
      }
    }
      return true;
    }

    private static boolean validDecision(String decision, String source) {
      if (!(Set.of("GENERATE", "REPLAN").contains(decision)
              && Set.of("AI", "RULE_BASED").contains(source)
          || Set.of("MANUAL_ADD", "MANUAL_RESCHEDULE", "MANUAL_REPLACE").contains(decision)
              && source.equals("MANUAL"))) {
        return false;
      }
      return true;
    }

    private static boolean invalidIdentity(JsonNode n, PlanSession row, PlanSession origin,
        String source) {
      return n.get(KEY_SCHEMA_VERSION).longValue() != 1
          || !source.equals(row.getSource())
          || !source.equals(origin.getSource())
          || !row.sameExecution(origin)
          || !row.getOwnerId().equals(origin.getOwnerId())
          || !row.getPlanId().equals(origin.getPlanId())
          || n.get(KEY_ORIGIN_REVISION_ID).longValue() != origin.getRevisionId()
          || n.get("logicalSessionId").longValue() != row.getLogicalSessionId()
          || n.get("taskId").longValue() != row.getTaskId();
    }

    private static boolean identity(JsonNode n, PlanSession row, PlanSession origin,
        String decision, String source) {
      if (!validDecision(decision, source)) {
        return false;
      }
      if (invalidIdentity(n, row, origin, source)) {
        return false;
      }
      return true;
    }

    private static boolean structure(JsonNode n, PlanSession origin) {
      if (origin == null
          || origin.getReasonFacts() == null
          || n.size() != KEYS.size()
          || !n.equals(STRICT.readTree(origin.getReasonFacts()))) {
        return false;
      }
      for (String key : KEYS) {
        if (!n.has(key)) {
          return false;
        }
      }
      return validTypes(n);
    }

    private static boolean validTypes(JsonNode n) {
      for (String key :
          List.of(
              KEY_SCHEMA_VERSION,
              KEY_ORIGIN_REVISION_ID,
              "logicalSessionId",
              "taskId",
              KEY_DURATION_MINUTES,
              KEY_MINUTES_BEFORE_DEADLINE)) {
        if (!n.get(key).isIntegralNumber() || !n.get(key).canConvertToLong()) {
          return false;
        }
      }
      for (String key :
          List.of("decisionType", "source", "startAt", "endAt", KEY_DEADLINE_AT, "zoneId")) {
        if (!n.get(key).isTextual()) {
          return false;
        }
      }
      return true;
    }
  }

  private static Instant instant(String value) {
    if (!value.matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d{1,6})?Z")) {
      throw new IllegalArgumentException();
    }
    return Instant.parse(value);
  }
}
