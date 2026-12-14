package com.uit.se.doan2.edumate.availability.domain;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Pure weekly availability calculation, independent of storage and transport. */
public final class AvailabilityEngine {
    private static final int DAY_MINUTES = 1440;

    private AvailabilityEngine() {
    }

    /** A recurring weekday or a single local date, with a half-open interval. */
    public record BusyInterval(DayOfWeek weekday, LocalDate localDate, int startMinute, int endMinute) {
        public BusyInterval {
            if ((weekday == null) == (localDate == null)) {
                throw new IllegalArgumentException("Exactly one of weekday and localDate is required");
            }
            validateInterval(startMinute, endMinute);
        }

        public boolean occursOn(LocalDate date) {
            return localDate == null ? weekday == date.getDayOfWeek() : localDate.equals(date);
        }

        /** Detect overlaps between recurrence patterns, including one-offs outside the displayed week. */
        public boolean overlaps(BusyInterval other) {
            boolean sameDay = localDate == null
                    ? (other.localDate == null ? weekday == other.weekday
                    : weekday == other.localDate.getDayOfWeek())
                    : (other.localDate == null ? localDate.getDayOfWeek() == other.weekday
                    : localDate.equals(other.localDate));
            return sameDay && startMinute < other.endMinute && other.startMinute < endMinute;
        }
    }

    public record Slot(int startMinute, int endMinute, Instant startAt, Instant endAt, int durationMinutes) { }

    public record DayAvailability(LocalDate date, List<Slot> intervals, int availableMinutes,
                                  int dailyBudgetMinutes) {
        public DayAvailability {
            intervals = List.copyOf(intervals);
        }
    }

    public record WeekAvailability(LocalDate weekStart, ZoneId zone, List<DayAvailability> days,
                                   int availableMinutes) {
        public WeekAvailability {
            days = List.copyOf(days);
        }
    }

    private record Interval(int start, int end) { }

    /** Calculates all free intervals without enforcing a minimum slot length. */
    public static WeekAvailability calculate(LocalDate monday, ZoneId zone, int sleepStartMinute,
                                             int wakeMinute, int dailyLimitMinutes,
                                             List<BusyInterval> blocks) {
        Objects.requireNonNull(monday, "monday");
        Objects.requireNonNull(zone, "zone");
        Objects.requireNonNull(blocks, "blocks");
        if (monday.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new IllegalArgumentException("weekStart must be a Monday");
        }
        if (!validSleep(sleepStartMinute, wakeMinute) || dailyLimitMinutes < 0) {
            throw new IllegalArgumentException("Invalid sleep preferences or daily limit");
        }
        List<DayAvailability> days = new ArrayList<>();
        int total = 0;
        for (int day = 0; day < 7; day++) {
            LocalDate date = monday.plusDays(day);
            DayAvailability result = calculateDay(date, zone, sleepStartMinute, wakeMinute, dailyLimitMinutes, blocks);
            days.add(result);
            total += result.availableMinutes();
        }
        return new WeekAvailability(monday, zone, days, total);
    }

    private static boolean validSleep(int start, int wake) {
        return wake >= 0 && wake < start && start <= DAY_MINUTES && DAY_MINUTES - start + wake >= 360;
    }

    private static DayAvailability calculateDay(LocalDate date, ZoneId zone, int sleepStart, int wake,
                                                int limit, List<BusyInterval> blocks) {
        List<Interval> busy = new ArrayList<>();
        if (wake > 0) {
            busy.add(new Interval(0, wake));
        }
        if (sleepStart < DAY_MINUTES) {
            busy.add(new Interval(sleepStart, DAY_MINUTES));
        }
        for (BusyInterval block : blocks) {
            if (block.occursOn(date)) {
                busy.add(new Interval(block.startMinute(), block.endMinute()));
            }
        }
        busy.sort(Comparator.comparingInt(Interval::start).thenComparingInt(Interval::end));
        List<Slot> slots = new ArrayList<>();
        int cursor = 0;
        for (Interval interval : busy) {
            if (cursor < interval.start()) {
                slots.add(slot(date, zone, cursor, interval.start()));
            }
            cursor = Math.max(cursor, interval.end());
        }
        if (cursor < DAY_MINUTES) {
            slots.add(slot(date, zone, cursor, DAY_MINUTES));
        }
        int minutes = slots.stream().mapToInt(Slot::durationMinutes).sum();
        return new DayAvailability(date, slots, minutes, Math.min(minutes, limit));
    }

    private static Slot slot(LocalDate date, ZoneId zone, int start, int end) {
        Instant startAt = date.atStartOfDay().plusMinutes(start).atZone(zone).toInstant();
        Instant endAt = date.atStartOfDay().plusMinutes(end).atZone(zone).toInstant();
        return new Slot(start, end, startAt, endAt, end - start);
    }

    private static void validateInterval(int start, int end) {
        if (start < 0 || start >= end || end > DAY_MINUTES) {
            throw new IllegalArgumentException("Invalid half-open interval");
        }
    }
}
