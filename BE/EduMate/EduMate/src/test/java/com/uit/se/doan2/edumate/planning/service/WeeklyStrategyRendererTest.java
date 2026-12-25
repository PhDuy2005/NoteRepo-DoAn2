package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;

class WeeklyStrategyRendererTest {
  private final WeeklyStrategyRenderer renderer = new WeeklyStrategyRenderer();

  private PlanSession row(long logical, long task, String start, int minutes) {
    Instant s = Instant.parse(start);
    return new PlanSession(
        1,
        2,
        3,
        logical,
        task,
        s,
        s.plusSeconds(minutes * 60L),
        false,
        "AI",
        null,
        null,
        Instant.parse("2026-12-01T00:00:00Z"));
  }

  @Test
  void rendersAllocationAndOnlyCompleteDeadlineEvidence() {
    var a = row(1, 11, "2026-12-21T01:00:00Z", 60);
    var b = row(2, 11, "2026-12-22T01:00:00Z", 90);
    var c = row(3, 12, "2026-12-23T01:00:00Z", 90);
    var rows = List.of(a, b, c);
    var text = renderer.render(rows, "Asia/Ho_Chi_Minh", Map.of());
    assertThat(text)
        .contains("240 phút", "3 phiên", "3 ngày", "150 phút")
        .doesNotContain("hạn nộp");
    var evidence =
        rows.stream()
            .collect(
                java.util.stream.Collectors.toMap(
                    PlanSession::getLogicalSessionId,
                    r ->
                        new ExplanationRenderer.Facts(
                            "GENERATE",
                            r.getEndAt(),
                            r.getEndAt().plusSeconds(86400),
                            60,
                            1440,
                            null,
                            false)));
    assertThat(renderer.render(rows, "Asia/Ho_Chi_Minh", evidence))
        .contains("3 phiên kết thúc trong vòng 24 giờ");
    evidence.remove(1L);
    assertThat(renderer.render(rows, "Asia/Ho_Chi_Minh", evidence)).doesNotContain("hạn nộp");
  }

  @Test
  void rejectsDuplicatesAndHandlesEmptyAndInvalidZone() {
    var a = row(1, 11, "2026-12-21T01:00:00Z", 60);
    assertThat(renderer.render(List.of(), "UTC", Map.of())).isNull();
    assertThat(renderer.render(List.of(a, a), "UTC", Map.of())).isNull();
    assertThat(renderer.render(List.of(a), "bad/zone", Map.of()))
        .isEqualTo("Tuần này bạn dành 60 phút cho một phiên học.");
  }

  @Test
  void namesTiesInsteadOfChoosingOne() {
    var a = row(1, 11, "2026-12-21T01:00:00Z", 60);
    var b = row(2, 12, "2026-12-22T01:00:00Z", 60);
    assertThat(renderer.render(List.of(b, a), "UTC", Map.of()))
        .contains("2 ngày cùng", "2 công việc cùng nhiều thời gian nhất");
  }
}
