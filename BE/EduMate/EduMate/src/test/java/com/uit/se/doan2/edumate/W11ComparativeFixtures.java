package com.uit.se.doan2.edumate;

import java.util.List;
import java.util.stream.IntStream;

import com.uit.se.doan2.edumate.W11Oracle.Busy;
import com.uit.se.doan2.edumate.W11Oracle.Demand;

final class W11ComparativeFixtures {
    static final String NO_BASE = "none";
    private static final String ANY = "ANY";

    record Fixture(String id, int courses, int cap, int cutoff, String preference, List<Busy> busy,
            List<Demand> tasks, List<Integer> floor, String base) {
        String mode() {
            return base.equals(NO_BASE) ? "GENERATE" : "REPLAN";
        }
    }

    private W11ComparativeFixtures() {}

    static List<Fixture> all() {
        return List.of(
                small("C01", List.of(demand(1, 720, 30, 60)), List.of(60)),
                small("C02", List.of(demand(1, 720, 30, 60), demand(2, 900, 30, 90)), List.of(60, 90)),
                new Fixture("C03", 3, 180, 420, ANY, List.of(),
                        List.of(demand(1, 540, 20, 60), demand(2, 540, 40, 60), demand(3, 540, 40, 60)),
                        List.of(60, 0, 0), NO_BASE),
                new Fixture("C04", 3, 180, 420, ANY, List.of(new Busy(1, 615, 720, false)),
                        List.of(demand(1, 540, 30, 60), demand(2, 615, 30, 60), demand(3, 720, 30, 20)),
                        List.of(60, 60, 0), NO_BASE),
                new Fixture("C05", 1, 180, 420, ANY, List.of(),
                        List.of(demand(1, 900, 30, 120)), List.of(120), "pin"),
                new Fixture("C06", 2, 180, 420, "EVENING",
                        List.of(new Busy(1, 525, 600, true), new Busy(1, 645, 900, true)),
                        List.of(demand(1, 645, 30, 90), demand(2, 960, 20, 60)), List.of(90, 60), NO_BASE),
                large(false), large(true));
    }

    private static Fixture small(String id, List<Demand> tasks, List<Integer> floor) {
        return new Fixture(id, tasks.size(), 180, 420, ANY, List.of(), tasks, floor, NO_BASE);
    }

    private static Fixture large(boolean replan) {
        var tasks = IntStream.rangeClosed(1, 25).mapToObj(i -> replan && i == 1
                ? new Demand(1, W11Oracle.WEEK + 540, 30, 240, 60, 60)
                : demand(i, 2 * W11Oracle.DAY + 1320 + ((i - 1) % 5) * W11Oracle.DAY, 30, 60)).toList();
        var busy = IntStream.rangeClosed(1, 7).mapToObj(day -> new Busy(day, 720, 780, true)).toList();
        var floor = IntStream.rangeClosed(1, 25).map(i -> replan && i == 25 ? 120 : 60).boxed().toList();
        return new Fixture(replan ? "Replan25" : "C12", 10, 360, replan ? 545 : 420,
                ANY, busy, tasks, floor, replan ? "history-pin-reservation" : NO_BASE);
    }

    private static Demand demand(long id, int deadline, int importance, int effort) {
        return new Demand(id, deadline, importance, effort, 0, 0);
    }
}
