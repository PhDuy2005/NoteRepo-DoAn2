package com.uit.se.doan2.edumate.planning.engine;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Interval;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.TaskDemand;

/** Deterministic greedy baseline over available intervals. */
final class PlanningFallback {
    private PlanningFallback() { }

    static List<Allocation> baseline(PlanningSnapshot s) {
        List<Allocation> allocations = new ArrayList<>(s.protectedAllocations());
        for (TaskDemand task : PlanningEngine.eligible(s)) {
            allocateTask(s, task, allocations);
        }
        return allocations;
    }

    private static void allocateTask(PlanningSnapshot s, TaskDemand task, List<Allocation> allocations) {
        int remaining = task.remainingMinutes() - task.reservedOtherWeeksMinutes()
                - PlanningEngine.totals(s, allocations).getOrDefault(task.id(), 0);
        for (int day = 0; day < 7 && remaining >= 30; day++) {
            LocalDate date = s.weekStart().plusDays(day);
            List<Allocation> chronological = new ArrayList<>(allocations);
            int chronologicalRemaining = allocateDay(s, task, chronological, date, remaining, false);
            List<Allocation> preferred = new ArrayList<>(allocations);
            int preferredRemaining = allocateDay(s, task, preferred, date, remaining, true);
            List<Allocation> chosen = preferredRemaining <= chronologicalRemaining ? preferred : chronological;
            remaining = Math.min(preferredRemaining, chronologicalRemaining);
            allocations.clear();
            allocations.addAll(chosen);
        }
    }

    private static int allocateDay(PlanningSnapshot s, TaskDemand task, List<Allocation> allocations,
            LocalDate date, int remaining, boolean preferred) {
        List<Interval> free = new ArrayList<>(freeIntervals(s, allocations, date, task.deadline()));
        if (preferred) {
            List<Interval> candidates = new ArrayList<>();
            for (Interval interval : free) {
                candidates.add(interval);
                for (int hour : new int[] {5, 12, 18}) {
                    LocalDateTime boundary = date.atTime(hour, 0);
                    if (boundary.isAfter(interval.start()) && boundary.isBefore(interval.end())) {
                        candidates.add(new Interval(boundary, interval.end()));
                    }
                }
            }
            free = candidates;
            free.sort(Comparator.comparingInt(interval -> preferenceRank(s.preferredPeriod(), interval.start())));
        }
        int dailyUsed = allocations.stream().filter(a -> a.start().toLocalDate().equals(date))
                .mapToInt(PlanningEngine::duration).sum();
        int budget = Math.max(0, s.dailyCapMinutes() - dailyUsed);
        for (Interval interval : free) {
            List<Interval> available = new ArrayList<>(List.of(interval));
            for (Allocation existing : allocations) {
                available = subtract(available, existing.start().minusMinutes(15),
                        existing.end().plusMinutes(15));
            }
            for (Interval part : available) {
                int[] updated = allocateInterval(s, task, allocations, part, remaining, budget);
                remaining = updated[0];
                budget = updated[1];
            }
        }
        return remaining;
    }

    private static int[] allocateInterval(PlanningSnapshot s, TaskDemand task, List<Allocation> allocations,
            Interval interval, int remaining, int budget) {
        LocalDateTime cursor = interval.start();
        while (remaining >= 30 && budget >= 30) {
            int space = (int) Duration.between(cursor, interval.end()).toMinutes();
            int limit = Math.min(Math.min(space, budget), Math.min(remaining, 180));
            if (limit < 30) {
                break;
            }
            int desired = Math.max(30, Math.min(180, s.preferredDurationMinutes()));
            int length = Math.min(limit, desired);
            if (remaining > length && remaining - length < 30 && remaining - 30 >= 30) {
                length = remaining - 30;
            }
            LocalDateTime end = cursor.plusMinutes(length);
            Allocation allocation = new Allocation(stableId(task.id(), cursor, end), task.id(), cursor, end,
                    false, false);
            allocations.add(allocation);
            if (!PlanningEngine.structural(s, allocations).isEmpty()) {
                allocations.remove(allocations.size() - 1);
                break;
            }
            remaining -= length;
            budget -= length;
            cursor = end.plusMinutes(15);
        }
        return new int[] {remaining, budget};
    }

    private static int preferenceRank(String period, LocalDateTime time) {
        int start = switch (period) {
            case "MORNING" -> 5;
            case "AFTERNOON" -> 12;
            case "EVENING" -> 18;
            default -> -1;
        };
        int end = switch (period) {
            case "MORNING" -> 12;
            case "AFTERNOON" -> 18;
            case "EVENING" -> 24;
            default -> 25;
        };
        return time.getHour() >= start && time.getHour() < end ? 0 : 1;
    }

    private static long stableId(long taskId, LocalDateTime start, LocalDateTime end) {
        String value = taskId + ":" + start + ":" + end;
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            long id = java.nio.ByteBuffer.wrap(digest).getLong() & Long.MAX_VALUE;
            return id == 0 ? 1 : id;
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static List<Interval> freeIntervals(PlanningSnapshot s, List<Allocation> allocations,
            LocalDate date, LocalDateTime deadline) {
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.plusDays(1).atStartOfDay();
        if (s.cutoff().isAfter(start)) {
            start = s.cutoff().withSecond(0).withNano(0);
            if (start.isBefore(s.cutoff())) {
                start = start.plusMinutes(1);
            }
        }
        if (deadline.isBefore(end)) {
            end = deadline.withSecond(0).withNano(0);
        }
        if (!start.isBefore(end)) {
            return List.of();
        }
        List<Interval> free = new ArrayList<>();
        free.add(new Interval(start, end));
        for (Interval busy : s.unavailable()) {
            free = subtract(free, busy.start(), busy.end());
        }
        for (Allocation existing : allocations) {
            free = subtract(free, existing.start().minusMinutes(15), existing.end().plusMinutes(15));
        }
        return free;
    }

    private static List<Interval> subtract(List<Interval> input, LocalDateTime blockedStart, LocalDateTime blockedEnd) {
        List<Interval> output = new ArrayList<>();
        for (Interval free : input) {
            if (!blockedStart.isBefore(free.end()) || !free.start().isBefore(blockedEnd)) {
                output.add(free);
                continue;
            }
            if (free.start().isBefore(blockedStart)) {
                output.add(new Interval(free.start(), blockedStart));
            }
            if (blockedEnd.isBefore(free.end())) {
                output.add(new Interval(blockedEnd, free.end()));
            }
        }
        return output;
    }

}
