package com.uit.se.doan2.edumate.planning.service;

import java.time.Duration;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;

/** Deterministic summary of immutable revision allocations and validated deadlines. */
public final class WeeklyStrategyRenderer {
  private static final String[] DAYS = {
    "thứ Hai", "thứ Ba", "thứ Tư", "thứ Năm", "thứ Sáu", "thứ Bảy", "Chủ nhật"
  };

  private static String day(java.time.DayOfWeek day) {
    return DAYS[day.getValue() - 1];
  }

  public String render(
      List<PlanSession> rows, String zoneName, Map<Long, ExplanationRenderer.Facts> evidence) {
    if (rows.isEmpty()) {
      return null;
    }
    ZoneId zone;
    try {
      zone = ZoneId.of(zoneName);
    } catch (RuntimeException ex) {
      zone = null;
    }
    var days = new HashMap<java.time.LocalDate, Long>();
    var tasks = new HashMap<Long, List<PlanSession>>();
    Long totalValue = collect(rows, zone, days, tasks);
    if (totalValue == null) {
      return null;
    }
    long total = totalValue;
    String opening = "Tuần này bạn có " + total + " phút học trong " + rows.size() + " phiên";
    if (!days.isEmpty()) {
      opening += " trải trên " + days.size() + " ngày";
    }
    opening += ".";
    if (rows.size() == 1) {
      return single(rows, zone, evidence, total);
    }
    String busiest = busiest(days);
    var ranked =
        tasks.values().stream()
            .sorted(
                Comparator.<List<PlanSession>>comparingLong(WeeklyStrategyRenderer::minutes)
                    .reversed())
            .toList();
    long maxTask = minutes(ranked.getFirst());
    long ties = ranked.stream().filter(task -> minutes(task) == maxTask).count();
    String focus = focus(rows, zone, tasks, ranked, maxTask, ties, total);
    long splitCount = tasks.values().stream().filter(t -> t.size() >= 2).count();
    String split =
        needsSplitSummary(splitCount, ties, ranked.getFirst())
            ? " Có " + splitCount + " công việc được chia thành ít nhất hai phiên."
            : "";
    String near = nearDeadline(rows, evidence);
    return fitText(opening, busiest, focus, split, near);

  }

  private static boolean needsSplitSummary(long splitCount, long ties, List<PlanSession> lead) {
    return splitCount > 0 && (ties > 1 || splitCount > 1 || lead.size() == 1);
  }

  private static String fitText(String opening, String busiest, String focus,
      String split, String near) {
    String text = opening + busiest + focus + split + near;
    if (words(text) > 100) {
      text = opening + busiest + focus + split;
    }
    if (words(text) > 100) {
      text = opening + busiest + focus;
    }
    if (words(text) > 100) {
      text = opening + focus;
    }
    return words(text) <= 100 ? text : null;
  }

  private static String single(List<PlanSession> rows, ZoneId zone,
      Map<Long, ExplanationRenderer.Facts> evidence, long total) {
    String opening;
      opening = "Tuần này bạn dành " + total + " phút cho một phiên học";
      if (zone != null) {
        opening += " vào " + day(rows.getFirst().getStartAt().atZone(zone).getDayOfWeek());
      }
      opening += ".";
      var fact = evidence.get(rows.getFirst().getLogicalSessionId());
      if (fact != null
          && !fact.endAt().isAfter(fact.deadlineAt())
          && Duration.between(fact.endAt(), fact.deadlineAt()).compareTo(Duration.ofHours(24))
              <= 0) {
        opening += " Có 1 phiên kết thúc trong vòng 24 giờ trước hạn nộp.";
      }
      return opening;
  }

  private static Long collect(List<PlanSession> rows, ZoneId zone,
      Map<java.time.LocalDate, Long> days, Map<Long, List<PlanSession>> tasks) {
    var seen = new HashSet<Long>();
    long total = 0;
    for (var row : rows) {
      if (invalidRow(row, seen)) {
        return null;
      }
      long minutes = Duration.between(row.getStartAt(), row.getEndAt()).toMinutes();
      if (minutes <= 0) {
        return null;
      }
      try {
        total = Math.addExact(total, minutes);
      } catch (ArithmeticException ex) {
        return null;
      }
      tasks.computeIfAbsent(row.getTaskId(), ignored -> new ArrayList<>()).add(row);
      if (zone != null) {
        days.merge(row.getStartAt().atZone(zone).toLocalDate(), minutes, Long::sum);
      }
    }
    return total;
  }

  private static boolean invalidRow(PlanSession row, java.util.Set<Long> seen) {
    return row.getLogicalSessionId() == null
          || row.getTaskId() == null
          || row.getStartAt() == null
          || row.getEndAt() == null
          || !row.getStartAt().isBefore(row.getEndAt())
          || !seen.add(row.getLogicalSessionId());
  }

  private static String busiest(Map<java.time.LocalDate, Long> days) {
    String busiest = "";
    if (days.size() > 1) {
      long max = days.values().stream().mapToLong(Long::longValue).max().orElseThrow();
      var top =
          days.entrySet().stream()
              .filter(e -> e.getValue() == max)
              .sorted(Map.Entry.comparingByKey())
              .toList();
      busiest =
          top.size() == 1
              ? " "
                  + capitalize(day(top.getFirst().getKey().getDayOfWeek()))
                  + " có nhiều giờ học nhất với "
                  + max
                  + " phút."
              : " Có "
                  + top.size()
                  + " ngày cùng có nhiều giờ học nhất, mỗi ngày "
                  + max
                  + " phút.";
    }
    return busiest;
  }

  private static String nearDeadline(List<PlanSession> rows,
      Map<Long, ExplanationRenderer.Facts> evidence) {
    String near = "";
    if (rows.stream().allMatch(r -> evidence.containsKey(r.getLogicalSessionId()))) {
      long n =
          rows.stream()
              .map(r -> evidence.get(r.getLogicalSessionId()))
              .filter(
                  f ->
                      !f.endAt().isAfter(f.deadlineAt())
                          && Duration.between(f.endAt(), f.deadlineAt())
                                  .compareTo(Duration.ofHours(24))
                              <= 0)
              .count();
      if (n > 0) {
        near = " Có " + n + " phiên kết thúc trong vòng 24 giờ trước hạn nộp.";
      }
    }
    return near;
  }

  private static String focus(List<PlanSession> rows, ZoneId zone,
      Map<Long, List<PlanSession>> tasks, List<List<PlanSession>> ranked,
      long maxTask, long ties, long total) {
    String focus;
    if (tasks.size() == 1) {
      focus = " Công việc này được chia thành " + rows.size() + " phiên.";
    } else if (ties > 1) {
      focus =
          " Có "
              + ties
              + " công việc cùng nhiều thời gian nhất, mỗi công việc "
              + maxTask
              + " phút.";
    } else {
      var lead = ranked.getFirst();
      var first =
          lead.stream()
              .min(
                  Comparator.comparing(PlanSession::getStartAt)
                      .thenComparing(PlanSession::getLogicalSessionId))
              .orElseThrow();
      String label = "Công việc có nhiều thời gian nhất";
      if (zone != null
          && rows.stream().filter(r -> r.getStartAt().equals(first.getStartAt())).count() == 1) {
        var local = first.getStartAt().atZone(zone);
        label =
            "Công việc bắt đầu lúc "
                + local.format(DateTimeFormatter.ofPattern("H:mm"))
                + " "
                + day(local.getDayOfWeek());
      }
      focus =
          " "
              + label
              + " chiếm "
              + maxTask
              + " phút trên tổng "
              + total
              + " phút, chia thành "
              + lead.size()
              + " phiên.";
    }
    return focus;
  }

  private static long minutes(List<PlanSession> rows) {
    return rows.stream()
        .mapToLong(r -> Duration.between(r.getStartAt(), r.getEndAt()).toMinutes())
        .sum();
  }

  private static int words(String text) {
    return text.trim().split("\\s+").length;
  }

  private static String capitalize(String text) {
    return text.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + text.substring(1);
  }
}
