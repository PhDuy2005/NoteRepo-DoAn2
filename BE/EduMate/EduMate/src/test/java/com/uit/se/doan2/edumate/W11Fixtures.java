package com.uit.se.doan2.edumate;

import java.util.List;
import java.util.stream.IntStream;

import com.uit.se.doan2.edumate.W11Oracle.Busy;
import com.uit.se.doan2.edumate.W11Oracle.Demand;
import com.uit.se.doan2.edumate.W11Oracle.Input;

final class W11Fixtures {
    record Case(String name, Input input, List<Integer> vector, List<String> warnings) {}
    private W11Fixtures() {}

    static List<Case> cases() {
        var full = IntStream.rangeClosed(1, 7).mapToObj(i -> new Busy(i, 480, 1320, true)).toList();
        return List.of(
                single("E01", 120, 615, 120, new Busy(1, 540, 555, true)),
                single("E02", 60, 660, 60, new Busy(1, 450, 540, true), new Busy(1, 510, 600, false)),
                single("E03", 60, 540, 60, new Busy(1, 540, 600, true)),
                single("E04", 90, 525, 45),
                single("E05", 360, 1320, 360),
                new Case("E06", new Input(120, 420, List.of(), List.of(new Demand(1, 1320, 30, 300, 0, 0)),
                        List.of()), List.of(120), List.of("UNSCHEDULED_DEMAND")),
                single("E07", 60, 600, 60),
                scarce("E08", 540, 20, 47),
                scarce("E09", 541, 50, 10),
                single("E10", 20, 600, 0),
                new Case("E11", new Input(360, 420, List.of(), List.of(), List.of()), List.of(), List.of()),
                single("E12", 60, 1320, 0, full.toArray(Busy[]::new)));
    }

    private static Case scarce(String name, int later, int first, int second) {
        var tasks = List.of(new Demand(1, later, first, 60, 0, 0), new Demand(2, 540, second, 60, 0, 0));
        var input = new Input(360, 420, List.of(new Busy(1, 540, 600, true)), tasks, List.of());
        return new Case(name, input, W11Oracle.enumerateHour(input), List.of("UNSCHEDULED_DEMAND"));
    }

    private static Case single(String name, int effort, int deadline, int expected, Busy... blocks) {
        var input = new Input(360, 420, List.of(blocks), List.of(new Demand(1, deadline, 30, effort, 0, 0)),
                List.of());
        var warnings = new java.util.ArrayList<String>();
        if (expected == 0) {
            warnings.add("NO_CAPACITY");
        }
        if (effort > expected) {
            warnings.add(effort - expected < 30 ? "RESIDUAL_BELOW_MINIMUM" : "UNSCHEDULED_DEMAND");
        }
        return new Case(name, input, List.of(expected), warnings);
    }
}
