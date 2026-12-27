package com.uit.se.doan2.edumate.planning.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Renders only facts already validated against the persisted original decision. */
public final class ExplanationRenderer {
  public record Facts(
      String decisionType,
      Instant endAt,
      Instant deadlineAt,
      long durationMinutes,
      long minutesBeforeDeadline,
      String preferredPeriod,
      boolean preferredPeriodMatched) {}

  public record Result(String text, List<Map<String, Object>> factors) {}

  private static String distance(Facts f) {
    String distance =
        f.endAt().equals(f.deadlineAt())
            ? "đúng hạn nộp"
            : (f.endAt().isBefore(f.deadlineAt()) ? "trước hạn nộp " : "sau hạn nộp ")
                + (f.minutesBeforeDeadline() == 0
                    ? "chưa đầy một phút"
                    : Math.abs(f.minutesBeforeDeadline()) + " phút");
    return distance;
  }

  private static String addPreferred(Facts f, String text, List<Map<String, Object>> factors) {
    if (f.preferredPeriodMatched()) {
      String period =
          switch (f.preferredPeriod()) {
            case "MORNING" -> "sáng";
            case "AFTERNOON" -> "chiều";
            case "EVENING" -> "tối";
            default -> throw new IllegalArgumentException("Invalid period");
          };
      String extra = " Giờ bắt đầu nằm trong buổi " + period + " bạn ưu tiên.";
      String candidate = f.decisionType().startsWith("MANUAL_")
          ? text.substring(0, text.length() - 1) + ", giờ bắt đầu nằm trong buổi " + period + " bạn ưu tiên."
          : text + extra;
      if (candidate.split(" ").length <= 60) {
        text = candidate;
        factors.add(
            Map.of(
                "code",
                "PREFERRED_START",
                "preferredPeriod",
                f.preferredPeriod(),
                "preferredPeriodMatched",
                true));
      }
    }
    return text;
  }

  public Result render(Facts f) {
    String distance = distance(f);
    String text =
        switch (f.decisionType()) {
          case "LEGACY" ->
              "Dựa trên thời điểm được ghi lại trong dữ liệu đã lưu khi xếp lịch, phiên học này kết"
                  + " thúc "
                  + distance
                  + ".";
          case "MANUAL_ADD" ->
              "Bạn đã thêm phiên học này vào lịch. Theo thông tin được ghi trong lịch đã lưu, phiên"
                  + " học kết thúc "
                  + distance
                  + ".";
          case "MANUAL_RESCHEDULE" ->
              "Bạn đã đổi giờ học của phiên này. Theo thông tin được ghi trong lịch đã lưu, phiên"
                  + " học kết thúc "
                  + distance
                  + ".";
          case "MANUAL_REPLACE" ->
              "Bạn đã đổi nhiệm vụ của phiên học này. Theo thông tin được ghi trong lịch đã lưu,"
                  + " phiên học kết thúc "
                  + distance
                  + ".";
          default ->
              "Theo dữ liệu đã được ghi lại khi xếp lịch, phiên học này kéo dài "
                  + f.durationMinutes()
                  + " phút và kết thúc "
                  + distance
                  + ".";
        };
    var factors = new ArrayList<Map<String, Object>>();
    factors.add(
        Map.of(
            "code",
            "DEADLINE_DISTANCE",
            "endAt",
            f.endAt().toString(),
            "deadlineAt",
            f.deadlineAt().toString(),
            "minutesBeforeDeadline",
            f.minutesBeforeDeadline()));
    text = addPreferred(f, text, factors);
    if (text.split(" ").length < 20 || text.split(" ").length > 60) {
      return null;
    }
    return new Result(text, List.copyOf(factors));
  }
}
