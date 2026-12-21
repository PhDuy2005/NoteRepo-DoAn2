package com.uit.se.doan2.edumate.planning.service;

/** Token reports are serialized by the owning execution context. */
final class PlanningTokenUsage {
    private int reports;
    private Long input;
    private Long output;

    void record(Integer in, Integer out) {
        boolean hasInput = in != null && in >= 0;
        boolean hasOutput = out != null && out >= 0;
        if (hasInput) {
            input = (input == null ? 0L : input) + in;
        }
        if (hasOutput) {
            output = (output == null ? 0L : output) + out;
        }
        if (hasInput && hasOutput) {
            reports++;
        }
    }

    Long input() {
        return input;
    }

    Long output() {
        return output;
    }

    boolean complete(int calls) {
        return calls == reports;
    }
}
