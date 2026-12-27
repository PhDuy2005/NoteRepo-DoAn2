package com.uit.se.doan2.edumate;

import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Local minute offsets from Monday. No dependency on the scheduling engine or its DTOs. */
final class W11Oracle {
    static final int DAY = 1440;
    static final int WEEK = 7 * DAY;
    record Busy(int day, int start, int end, boolean weekly) {}
    record Demand(long id, int deadline, int importance, int effort, int actual, int reserved) {
        int remaining() {
            return Math.max(0, effort - actual - reserved);
        }
    }
    record Row(long id, long task, int start, int end, boolean pin, boolean checked) {}
    record Input(int cap, int cutoff, List<Busy> blocks, List<Demand> tasks, List<Row> active) {
        BitSet unavailable() {
            var minutes = new BitSet(WEEK);
            for (int offset = 0; offset < WEEK; offset += DAY) {
                minutes.set(offset, offset + 480);
                minutes.set(offset + 1320, offset + DAY);
            }
            for (var b : blocks) {
                int base = (b.day - 1) * DAY;
                minutes.set(base + b.start, base + b.end);
            }
            return minutes;
        }

        List<Demand> priority() {
            return tasks.stream().sorted(Comparator.comparingInt(Demand::deadline)
                    .thenComparing(Comparator.comparingInt(Demand::importance).reversed())
                    .thenComparingLong(Demand::id)).toList();
        }
    }
    record Verdict(Set<Integer> broken, List<Integer> vector, List<Integer> shortage) {}

    private W11Oracle() {}

    static Verdict check(Input in, List<Row> candidate, List<Integer> floor) {
        var timeline = new Timeline(in);
        var fixed = in.active.stream().filter(r -> r.start <= in.cutoff || r.pin || r.checked).toList();
        if (!candidate.containsAll(fixed)) {
            timeline.errors.add(8);
        }
        for (var r : candidate.stream().sorted(Comparator.comparingInt(Row::start)).toList()) {
            timeline.add(r, fixed.contains(r));
        }
        var priority = in.priority();
        var vector = priority.stream().map(t -> timeline.used.getOrDefault(t.id, 0)).toList();
        compare(vector, floor, timeline.errors);
        return new Verdict(timeline.errors, vector, priority.stream()
                .map(t -> t.remaining() - timeline.used.getOrDefault(t.id, 0)).toList());
    }

    private static final class Timeline {
        private final Input in;
        private final BitSet busy;
        private final Set<Integer> errors = new TreeSet<>();
        private final HashMap<Long, Integer> used = new HashMap<>();
        private final Set<Long> ids = new java.util.HashSet<>();
        private final int[] daily = new int[7];
        private int next;

        Timeline(Input in) {
            this.in = in;
            busy = in.unavailable();
        }

        void add(Row r, boolean fixed) {
            var task = in.tasks.stream().filter(t -> t.id == r.task).findFirst().orElseThrow();
            int length = r.end - r.start;
            checkIdentity(r, fixed);
            checkBounds(r);
            checkTime(r, fixed, task);
            if (!r.checked && r.end > in.cutoff && used.merge(task.id, length, Integer::sum) > task.remaining()) {
                errors.add(5);
            }
        }

        private void checkIdentity(Row r, boolean fixed) {
            if (!ids.add(r.id) || !fixed && (r.start < in.cutoff || r.pin || r.checked)) {
                errors.add(8);
            }
        }

        private static void checkBounds(Row r) {
            if (r.start < 0 || r.end > WEEK || r.end <= r.start || r.start / DAY != (r.end - 1) / DAY) {
                throw new IllegalArgumentException("outside local day");
            }
        }

        private void checkTime(Row r, boolean fixed, Demand task) {
            if (r.start < next) {
                errors.add(7);
            }
            next = Math.min((r.start / DAY + 1) * DAY, Math.max(next, r.end + 15));
            int length = r.end - r.start;
            if (!fixed && (length < 30 || length > 180)) {
                errors.add(3);
            }
            if (!fixed && r.end > task.deadline) {
                errors.add(4);
            }
            fill(r);
        }

        private void fill(Row r) {
            for (int m = r.start; m < r.end; m++) {
                if (busy.get(m)) {
                    errors.add(1);
                }
                if (++daily[m / DAY] > in.cap) {
                    errors.add(2);
                }
            }
        }
    }

    private static void compare(List<Integer> vector, List<Integer> floor, Set<Integer> errors) {
        if (vector.size() != floor.size()) {
            throw new IllegalArgumentException("incomplete reference");
        }
        for (int i = 0; i < floor.size(); i++) {
            int delta = vector.get(i) - floor.get(i);
            if (delta != 0) {
                if (delta < 0) {
                    errors.add(6);
                }
                break;
            }
        }
    }

    // Exhaust all nonempty schedules for a single free 60-minute window (two sessions need 75).
    static List<Integer> enumerateHour(Input in) {
        var best = List.of(0, 0);
        for (var task : in.tasks) {
            for (int start = 480; start <= 510; start++) {
                for (int end = start + 30; end <= 540; end++) {
                    var row = new Row(1, task.id, start, end, false, false);
                    var result = check(in, List.of(row), best);
                    if (result.broken.isEmpty()) {
                        best = result.vector;
                    }
                }
            }
        }
        return best;
    }
}
