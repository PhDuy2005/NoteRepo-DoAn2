package com.uit.se.doan2.edumate.planning.engine;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Interval;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.TaskDemand;

/** Snapshot-only facts computed with the same demand and availability rules as W5. */
public final class PlanningAgentFacts {
    private PlanningAgentFacts() { }

    public record Demand(TaskDemand task, int protectedMinutes, int unscheduledMinutes) { }

    public record Capacity(int day, int dailyRemaining, List<Interval> free, int upperBoundMinutes) { }

    public static List<Demand> demands(PlanningSnapshot snapshot) {
        Map<Long, Integer> protectedTotals = PlanningEngine.totals(snapshot, snapshot.protectedAllocations());
        return PlanningEngine.eligible(snapshot).stream().map(task -> {
            int total = protectedTotals.getOrDefault(task.id(), 0);
            int unscheduled = Math.max(0, task.remainingMinutes() - task.reservedOtherWeeksMinutes() - total);
            return new Demand(task, total, unscheduled);
        }).toList();
    }

    public static Map<Long, Integer> baselineMinutes(PlanningSnapshot snapshot, PlanningEngine.Result baseline) {
        return Map.copyOf(PlanningEngine.totals(snapshot, baseline.allocations()));
    }

    public static List<Capacity> capacity(PlanningSnapshot snapshot) {
        List<Capacity> days = new ArrayList<>();
        for (int offset = 0; offset < 7; offset++) {
            LocalDate day = snapshot.weekStart().plusDays(offset);
            int used = snapshot.protectedAllocations().stream()
                    .filter(a -> a.start().toLocalDate().equals(day)).mapToInt(PlanningEngine::duration).sum();
            int remaining = Math.max(0, snapshot.dailyCapMinutes() - used);
            var intervals = PlanningFallback.freeIntervals(
                    snapshot, snapshot.protectedAllocations(), day, day.plusDays(1).atStartOfDay());
            List<Interval> free = new ArrayList<>();
            for (Interval interval : intervals) {
                LocalDateTime start = ceilMinute(interval.start());
                LocalDateTime end = interval.end().withSecond(0).withNano(0);
                if (start.isBefore(end)) {
                    free.add(new Interval(start, end));
                }
            }
            int minutes = free.stream().mapToInt(i -> (int) Duration.between(i.start(), i.end()).toMinutes()).sum();
            days.add(new Capacity(offset, remaining, List.copyOf(free), Math.min(remaining, minutes)));
        }
        return List.copyOf(days);
    }

    private static LocalDateTime ceilMinute(LocalDateTime time) {
        LocalDateTime floor = time.withSecond(0).withNano(0);
        return time.equals(floor) ? floor : floor.plusMinutes(1);
    }
}
