package com.uit.se.doan2.edumate.planning.engine;

import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

import com.uit.se.doan2.edumate.planning.engine.PlanningEngine.Finding;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;

final class SessionSpacing {
    enum Mode { STRICT, MANUAL_ERROR, MANUAL_WARNING }

    private SessionSpacing() {}

    static void check(List<Allocation> candidate, Predicate<Allocation> historical, Mode mode,
            List<Finding> findings) {
        var sorted = candidate.stream().sorted(Comparator.comparing(Allocation::start)).toList();
        for (int i = 0; i < sorted.size(); i++) {
            var previous = sorted.get(i);
            for (int j = i + 1; j < sorted.size(); j++) {
                var next = sorted.get(j);
                if (!next.start().isBefore(previous.end().plusMinutes(15))) {
                    break;
                }
                if (previous.start().toLocalDate().equals(next.start().toLocalDate())
                        && !(historical.test(previous) && historical.test(next))) {
                    addFinding(mode, previous, next, next.start().isBefore(previous.end()), findings);
                }
            }
        }
    }

    private static void addFinding(Mode mode, Allocation previous, Allocation next, boolean overlap,
            List<Finding> findings) {
        if (mode == Mode.MANUAL_WARNING && !overlap) {
            findings.add(new Finding("BR-PLAN-007", "MANUAL_SHORT_BREAK", Long.toString(next.id())));
        } else if (mode == Mode.STRICT || mode == Mode.MANUAL_ERROR && overlap) {
            findings.add(new Finding("BR-PLAN-007", "BREAK_OR_OVERLAP", Long.toString(next.id()), previous.id()));
        }
    }
}
