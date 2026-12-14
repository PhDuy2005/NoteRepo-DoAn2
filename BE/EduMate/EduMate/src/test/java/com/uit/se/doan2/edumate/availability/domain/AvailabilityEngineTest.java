package com.uit.se.doan2.edumate.availability.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.availability.domain.AvailabilityEngine.BusyInterval;

class AvailabilityEngineTest {
    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Test
    void t01RecurringAndOneOffUnionIsOrderIndependent() {
        BusyInterval recurring = new BusyInterval(DayOfWeek.MONDAY, null, 540, 660);
        BusyInterval once = new BusyInterval(null, MONDAY, 600, 720);
        BusyInterval sleepOverlap = new BusyInterval(null, MONDAY, 360, 480);
        var week = calculate(1380, 420, List.of(recurring, once, sleepOverlap));
        assertEquals(6480, week.availableMinutes());
        assertEquals(720, week.days().getFirst().availableMinutes());
        assertEquals(240, week.days().getFirst().dailyBudgetMinutes());
        assertEquals(List.of(480, 720), week.days().getFirst().intervals().stream()
                .map(AvailabilityEngine.Slot::startMinute).toList());
        assertEquals(week, calculate(1380, 420, List.of(sleepOverlap, once, recurring)));
        assertEquals(6600, AvailabilityEngine.calculate(MONDAY.plusWeeks(1), ZONE, 1380, 420, 240,
                List.of(recurring, once, sleepOverlap)).availableMinutes());
    }

    @Test
    void t02BoundariesUnionAndShortSlots() {
        BusyInterval a = new BusyInterval(DayOfWeek.MONDAY, null, 480, 540);
        BusyInterval adjacent = new BusyInterval(DayOfWeek.MONDAY, null, 540, 600);
        assertFalse(a.overlaps(adjacent));
        assertTrue(a.overlaps(new BusyInterval(null, MONDAY, 500, 520)));
        assertTrue(a.overlaps(new BusyInterval(DayOfWeek.MONDAY, null, 480, 540)));
        var week = calculate(1380, 420, List.of(a, adjacent,
                new BusyInterval(null, MONDAY, 610, 700),
                new BusyInterval(null, MONDAY, 650, 800),
                new BusyInterval(null, MONDAY, 700, 900)));
        assertTrue(week.days().getFirst().intervals().stream().anyMatch(slot -> slot.durationMinutes() == 10));
        assertEquals(0, calculate(1380, 420, List.of(new BusyInterval(null, MONDAY, 0, 1440)))
                .days().getFirst().availableMinutes());
        var allDays = java.util.Arrays.stream(DayOfWeek.values())
                .map(day -> new BusyInterval(day, null, 0, 1440)).toList();
        assertEquals(0, calculate(1380, 420, allDays).availableMinutes());
        assertFalse(new BusyInterval(DayOfWeek.SUNDAY, null, 1380, 1440)
                .overlaps(new BusyInterval(DayOfWeek.MONDAY, null, 0, 60)));
    }

    @Test
    void t08SleepAndMidnight() {
        assertEquals(6720, calculate(1380, 420, List.of()).availableMinutes());
        assertEquals(7560, calculate(1440, 360, List.of()).availableMinutes());
        assertEquals(7560, calculate(1380, 300, List.of()).availableMinutes());
        var week = calculate(1440, 360, List.of(new BusyInterval(null, MONDAY, 300, 420)));
        assertEquals(7500, week.availableMinutes());
        assertEquals(MONDAY.plusDays(1).atStartOfDay(ZONE).toInstant(),
                week.days().getFirst().intervals().getLast().endAt());
        assertThrows(IllegalArgumentException.class, () -> calculate(1440, 359, List.of()));
        assertThrows(IllegalArgumentException.class, () -> calculate(1441, 360, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new BusyInterval(null, MONDAY, 0, 1441));
        assertThrows(IllegalArgumentException.class, () -> AvailabilityEngine.calculate(MONDAY.plusDays(1),
                ZONE, 1380, 420, 240, List.of()));
    }

    private static AvailabilityEngine.WeekAvailability calculate(int sleep, int wake, List<BusyInterval> blocks) {
        return AvailabilityEngine.calculate(MONDAY, ZONE, sleep, wake, 240, blocks);
    }
}
