package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;

class ReasonFactsReaderTest {
    private static final String ZONE_NAME = "Asia/Ho_Chi_Minh";

  private final ReasonFactsReader reader = new ReasonFactsReader(JsonMapper.builder().build());
  private static final String V1 =
      """
      {"schemaVersion":1,"decisionType":"GENERATE","source":"AI","originRevisionId":3,\
      "logicalSessionId":4,"taskId":5,"startAt":"2026-12-24T12:00:00Z",\
      "endAt":"2026-12-24T13:00:00Z","deadlineAt":"2026-12-24T15:00:00Z",\
      "zoneId":"Asia/Ho_Chi_Minh","durationMinutes":60,"minutesBeforeDeadline":120,\
      "preferredPeriod":"EVENING","preferredPeriodMatched":true,\
      "reasonCodes":["DEADLINE_DISTANCE","PREFERRED_START"]}
      """;

  private PlanSession session(long revision, String facts) {
    return new PlanSession(
        1,
        2,
        revision,
        4,
        5,
        Instant.parse("2026-12-24T12:00:00Z"),
        Instant.parse("2026-12-24T13:00:00Z"),
        false,
        "AI",
        facts,
        null,
        Instant.parse("2026-12-20T00:00:00Z"));
  }

  @Test
  void validatesOriginalAndRendersMatchedFactors() {
    var f = reader.read(session(6, V1), session(3, V1), ZONE_NAME);
    assertThat(f).isNotNull();
    var rendered = new ExplanationRenderer().render(f);
    assertThat(rendered.text()).contains("trước hạn nộp 120 phút", "buổi tối");
    assertThat(rendered.factors()).hasSize(2);
  }

  @Test
  void rejectsDuplicateAndMismatchedOriginalOrZone() {
    var duplicate = V1.replace("\"schemaVersion\":1", "\"schemaVersion\":1,\"schemaVersion\":1");
    assertThat(reader.read(session(3, duplicate), session(3, duplicate), ZONE_NAME))
        .isNull();
    assertThat(
            reader.read(session(6, V1), session(3, V1.replace("120", "121")), ZONE_NAME))
        .isNull();
    assertThat(reader.read(session(6, V1), session(3, V1), "UTC")).isNull();
    assertThat(
            reader.read(
                session(6, V1.replace("\"schemaVersion\":1", "\"schemaVersion\":null")),
                session(3, V1),
                ZONE_NAME))
        .isNull();
  }

  @Test
  void acceptsLegacyOnlyWithUnambiguousDeadline() {
    String legacy =
        """
        {"code":"AVAILABLE_BEFORE_DEADLINE","durationMinutes":60,\
        "deadlineAt":"2026-12-24T15:00:00Z","minutesBeforeDeadline":120,\
        "preferredPeriodMatched":true,"text":"untrusted"}
        """;
    var f = reader.read(session(6, legacy), session(3, legacy), ZONE_NAME);
    assertThat(f).isNotNull();
    var rendered = new ExplanationRenderer().render(f);
    assertThat(rendered.text()).doesNotContain("untrusted");
    assertThat(rendered.factors()).hasSize(1);
    assertThat(
            reader.read(
                session(6, legacy.replace("120", "121")), session(3, legacy), ZONE_NAME))
        .isNull();
    assertThat(reader.read(session(6, legacy), session(3, legacy), null)).isNull();
  }

  @Test
  void malformedLegacyDoesNotPreventReadingItsNeighbor() {
    var bad = session(3, "{broken");
    assertThat(reader.read(bad, bad, ZONE_NAME)).isNull();
    assertThat(reader.read(session(6, V1), session(3, V1), ZONE_NAME)).isNotNull();
  }

  @org.junit.jupiter.params.ParameterizedTest
  @org.junit.jupiter.params.provider.CsvSource({"05,60", "06,120"})
  void rejectsLegacyDeadlineInDstOverlap(String hour, int minutes) {
    String legacy =
        """
        {"code":"AVAILABLE_BEFORE_DEADLINE","durationMinutes":60,\
        "deadlineAt":"2026-11-01T%s:30:00Z","minutesBeforeDeadline":%d,\
        "preferredPeriodMatched":false,"text":"old"}
        """.formatted(hour, minutes);
    var row =
        new PlanSession(
            1,
            2,
            3,
            4,
            5,
            Instant.parse("2026-11-01T03:30:00Z"),
            Instant.parse("2026-11-01T04:30:00Z"),
            false,
            "AI",
            legacy,
            null,
            Instant.parse("2026-10-01T00:00:00Z"));
    assertThat(reader.read(row, row, "America/New_York")).isNull();
    assertThat(reader.read(row, row, "UTC")).isNotNull();
  }

  @Test
  void rendersExactAndSubMinuteDeadlinesWithRequiredWordCount() {
    var end = Instant.parse("2026-12-24T13:00:00Z");
    for (String decision :
        java.util.List.of(
            "GENERATE", "MANUAL_ADD", "MANUAL_RESCHEDULE", "MANUAL_REPLACE", "LEGACY")) {
      for (var deadline : java.util.List.of(end, end.plusSeconds(30), end.minusSeconds(30))) {
        var facts = new ExplanationRenderer.Facts(decision, end, deadline, 60, 0, null, false);
        var rendered = new ExplanationRenderer().render(facts);
        assertThat(rendered).isNotNull();
        assertThat(rendered.text().split(" ").length).isBetween(20, 60);
        assertThat(rendered.factors()).hasSize(1);
      }
    }
  }
}
