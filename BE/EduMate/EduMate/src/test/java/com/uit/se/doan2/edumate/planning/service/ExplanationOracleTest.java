package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Fixed, independently annotated examples; these are not the E30 runtime corpus. */
class ExplanationOracleTest {
  @Test void manualReplacementWithPreferredPeriodKeepsTwoSentencesAndBothFactors() {
    var facts = new ExplanationRenderer.Facts("MANUAL_REPLACE", Instant.parse("2026-12-20T14:30:00Z"),
        Instant.parse("2026-12-27T10:00:00Z"), 30, 9810, "EVENING", true);
    var result = new ExplanationRenderer().render(facts);
    assertThat(result.text()).isEqualTo("Bạn đã đổi nhiệm vụ của phiên học này. "
        + "Theo thông tin được ghi trong lịch đã lưu, phiên học kết thúc trước hạn nộp 9810 phút, "
        + "giờ bắt đầu nằm trong buổi tối bạn ưu tiên.");
    assertThat(result.text().chars().filter(c -> c == '.').count()).isEqualTo(2);
    assertThat(result.factors()).containsExactly(
        Map.of("code", "DEADLINE_DISTANCE", "endAt", "2026-12-20T14:30:00Z",
            "deadlineAt", "2026-12-27T10:00:00Z", "minutesBeforeDeadline", 9810L),
        Map.of("code", "PREFERRED_START", "preferredPeriod", "EVENING", "preferredPeriodMatched", true));
  }

  @Test void matchesAnnotatedTextAndFactorsAndRejectsMutations() {
    var end = Instant.parse("2026-11-01T04:30:00Z");
    var deadline = Instant.parse("2026-11-01T06:30:00Z");
    var fixture = new ExplanationRenderer.Facts("GENERATE", end, deadline, 60, 120, "EVENING", true);
    String expected = "Theo dữ liệu đã được ghi lại khi xếp lịch, phiên học này kéo dài "
        + "60 phút và kết thúc trước hạn nộp 120 phút. "
        + "Giờ bắt đầu nằm trong buổi tối bạn ưu tiên.";
    List<Map<String, Object>> factors = List.of(
        Map.of("code", "DEADLINE_DISTANCE", "endAt", "2026-11-01T04:30:00Z",
            "deadlineAt", "2026-11-01T06:30:00Z", "minutesBeforeDeadline", 120L),
        Map.of("code", "PREFERRED_START", "preferredPeriod", "EVENING", "preferredPeriodMatched", true));
    var result = new ExplanationRenderer().render(fixture);
    assertThat(result.text()).isEqualTo(expected);
    assertThat(result.factors()).isEqualTo(factors);
    assertThat(matches(result, expected, factors)).isTrue();
    assertThat(matches(result, expected.replace("120 phút", "60 phút"), factors)).isFalse();
    assertThat(matches(result, expected, factors.subList(0, 1))).isFalse();
    assertThat(matches(result, expected.replace("kéo dài", "đổi giờ"), factors)).isFalse();
  }

  private boolean matches(ExplanationRenderer.Result actual, String text, List<Map<String, Object>> factors) {
    return actual != null && actual.text().equals(text) && actual.factors().equals(factors);
  }
}
