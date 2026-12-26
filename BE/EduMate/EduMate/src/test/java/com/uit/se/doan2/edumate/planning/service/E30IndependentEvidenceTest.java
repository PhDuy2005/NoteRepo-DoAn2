package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import com.uit.se.doan2.edumate.E30SummaryEvidence;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;

class E30IndependentEvidenceTest {
    private static final String ZONE_NAME = "Asia/Ho_Chi_Minh";

  private static final String V1 =
      """
      {"schemaVersion":1,"decisionType":"GENERATE","source":"AI","originRevisionId":3,\
      "logicalSessionId":4,"taskId":5,"startAt":"2026-12-24T12:00:00Z",\
      "endAt":"2026-12-24T13:00:00Z","deadlineAt":"2026-12-24T15:00:00Z",\
      "zoneId":"Asia/Ho_Chi_Minh","durationMinutes":60,"minutesBeforeDeadline":120,\
      "preferredPeriod":"EVENING","preferredPeriodMatched":true,\
      "reasonCodes":["DEADLINE_DISTANCE","PREFERRED_START"]}
      """;

  @Test
  void rejectsIndependentMutationsEvenWhenOriginalAndCopyMatch() {
    var reader = new ReasonFactsReader(JsonMapper.builder().build());
    assertThat(reader.read(factRow(V1), factRow(V1), ZONE_NAME)).isNotNull();
    var mutations =
        List.of(
            V1.replace(",\"preferredPeriod\":\"EVENING\"", ""),
            V1.replace("\"schemaVersion\":1", "\"schemaVersion\":2"),
            V1.replace("\"durationMinutes\":60", "\"durationMinutes\":9223372036854775808"),
            V1.replace("\"durationMinutes\":60", "\"durationMinutes\":\"60\""),
            V1.replace("\"minutesBeforeDeadline\":120", "\"minutesBeforeDeadline\":121"),
            V1.replace("\"preferredPeriodMatched\":true", "\"preferredPeriodMatched\":false"),
            V1.replace("\"DEADLINE_DISTANCE\",\"PREFERRED_START\"",
                "\"PREFERRED_START\",\"DEADLINE_DISTANCE\""),
            V1.replace("\"DEADLINE_DISTANCE\",\"PREFERRED_START\"",
                "\"DEADLINE_DISTANCE\",\"DEADLINE_DISTANCE\""),
            V1.replace("\"DEADLINE_DISTANCE\",\"PREFERRED_START\"", "\"DEADLINE_DISTANCE\""),
            V1.replace("\"DEADLINE_DISTANCE\",\"PREFERRED_START\"",
                "\"DEADLINE_DISTANCE\",\"PREFERRED_START\",\"EXTRA\""),
            V1.replace("\"logicalSessionId\":4", "\"logicalSessionId\":99"));
    for (String altered : mutations) {
      assertThat(altered).isNotEqualTo(V1);
      assertThat(reader.read(factRow(altered), factRow(altered), ZONE_NAME))
          .as("altered facts: %s", altered)
          .isNull();
    }
  }

  @Test
  void checksEveryClaimInFiveSessionWeeklySummaryAndDeadlineBoundaries() throws Exception {
    var rows =
        List.of(
            row(1, 11, "2026-12-21T01:00:00Z", 60),
            row(2, 11, "2026-12-22T01:00:00Z", 60),
            row(3, 12, "2026-12-22T02:00:00Z", 60),
            row(4, 11, "2026-12-23T01:00:00Z", 30),
            row(5, 12, "2026-12-23T01:30:00Z", 30));
    long[] gaps = {0, 86400, 86401, -1, 172800};
    Map<Long, ExplanationRenderer.Facts> facts = new HashMap<>();
    for (int i = 0; i < rows.size(); i++) {
      var row = rows.get(i);
      facts.put(row.getLogicalSessionId(),
          new ExplanationRenderer.Facts("GENERATE", row.getEndAt(),
              row.getEndAt().plusSeconds(gaps[i]),
              java.time.Duration.between(row.getStartAt(), row.getEndAt()).toMinutes(),
              gaps[i] / 60, null, false));
    }
    String withoutDeadline =
        "Tuần này bạn có 240 phút học trong 5 phiên trải trên 3 ngày."
            + " Thứ Ba có nhiều giờ học nhất với 120 phút."
            + " Công việc bắt đầu lúc 8:00 thứ Hai chiếm 150 phút trên tổng 240 phút,"
            + " chia thành 3 phiên. Có 2 công việc được chia thành ít nhất hai phiên.";
    var renderer = new WeeklyStrategyRenderer();
    String full = renderer.render(rows, ZONE_NAME, facts);
    String reversed = renderer.render(rows.reversed(), ZONE_NAME, facts);
    facts.remove(3L);
    String partial = renderer.render(rows, ZONE_NAME, facts);
    E30SummaryEvidence.record("distribution", java.util.Arrays.asList(full, reversed, partial));
    assertThat(full).isEqualTo(withoutDeadline + " Có 2 phiên kết thúc trong vòng 24 giờ trước hạn nộp.");
    assertThat(reversed).isEqualTo(full);
    assertThat(partial).isEqualTo(withoutDeadline);
    assertThat(renderer.render(List.of(), ZONE_NAME, Map.of())).isNull();
  }

  @Test
  void isolatedThresholdsAndInvalidAllocations() throws Exception {
    var renderer = new WeeklyStrategyRenderer();
    var session = row(1, 11, "2026-12-21T16:30:00Z", 60); // 23:30 Monday through Tuesday
    var rows = List.of(session);
    var actual = new java.util.ArrayList<String>();
    for (long seconds : new long[] {0, 86400, 86401, -1}) {
      var end = session.getEndAt();
      var fact = new ExplanationRenderer.Facts("GENERATE", end, end.plusSeconds(seconds),
          60, seconds / 60, null, false);
      actual.add(renderer.render(rows, ZONE_NAME, Map.of(1L, fact)));
    }
    actual.add(renderer.render(rows, null, Map.of()));
    actual.add(renderer.render(List.of(session, session), ZONE_NAME, Map.of()));
    actual.add(renderer.render(List.of(), ZONE_NAME, Map.of()));
    E30SummaryEvidence.record("bounds", actual);
    String single = "Tuần này bạn dành 60 phút cho một phiên học vào thứ Hai.";
    String near = single + " Có 1 phiên kết thúc trong vòng 24 giờ trước hạn nộp.";
    assertThat(actual).containsExactly(near, near, single, single,
        "Tuần này bạn dành 60 phút cho một phiên học.", null, null);
  }

  @Test
  void exactWordBudgetDropsOnlyOverflowingClause() throws Exception {
    // Fixed public templates are shorter. Exercise the real composition seam directly.
    var fit = WeeklyStrategyRenderer.class.getDeclaredMethod("fitText",
        String.class, String.class, String.class, String.class, String.class);
    fit.setAccessible(true);
    String base = "a ".repeat(98) + "b.";
    String atLimit = (String) fit.invoke(null, base, "", "", "", " c.");
    String over = (String) fit.invoke(null, base, "", "", "", " c d.");
    E30SummaryEvidence.record("budget", java.util.Arrays.asList(atLimit, over));
    assertThat(atLimit).isEqualTo(base + " c.");
    assertThat(over).isEqualTo(base);
  }

  private PlanSession factRow(String json) {
    return new PlanSession(1, 2, 3, 4, 5, Instant.parse("2026-12-24T12:00:00Z"),
        Instant.parse("2026-12-24T13:00:00Z"), false, "AI", json, null,
        Instant.parse("2026-12-20T00:00:00Z"));
  }

  private PlanSession row(long logical, long task, String start, int minutes) {
    Instant at = Instant.parse(start);
    return new PlanSession(1, 2, 3, logical, task, at, at.plusSeconds(minutes * 60L),
        false, "AI", null, null, Instant.parse("2026-12-20T00:00:00Z"));
  }
}
