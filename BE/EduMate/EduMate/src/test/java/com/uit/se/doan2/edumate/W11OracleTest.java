package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.uit.se.doan2.edumate.W11Oracle.Busy;
import com.uit.se.doan2.edumate.W11Oracle.Demand;
import com.uit.se.doan2.edumate.W11Oracle.Input;
import com.uit.se.doan2.edumate.W11Oracle.Row;

class W11OracleTest {
    private static Row row(int end) {
        return new Row(1, 1, 480, end, false, false);
    }

    private static Input fixture(int cap, int deadline) {
        return new Input(cap, 420, List.of(), List.of(new Demand(1, deadline, 20, 300, 30, 30)), List.of());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5, 6, 7})
    void singleRuleMutation(int rule) {
        var in = fixture(360, 900);
        var valid = List.of(row(540));
        var bad = List.of(row(541));
        var floor = List.of(0);
        switch (rule) {
            case 1 -> in = new Input(360, 420, List.of(new Busy(1, 540, 600, true)), in.tasks(), List.of());
            case 2 -> in = fixture(60, 900);
            case 3 -> bad = List.of(row(509));
            case 4 -> in = fixture(360, 540);
            case 5 -> {
                valid = List.of(row(600), new Row(2, 1, 615, 735, false, false));
                bad = List.of(row(600), new Row(2, 1, 615, 736, false, false));
            }
            case 6 -> {
                in = W11Fixtures.cases().get(7).input();
                floor = List.of(60, 0);
                valid = List.of(new Row(1, 2, 480, 540, false, false));
                bad = List.of(row(540));
            }
            case 7 -> {
                valid = List.of(row(540), new Row(2, 1, 555, 585, false, false));
                bad = List.of(row(540), new Row(2, 1, 554, 584, false, false));
            }
            default -> throw new IllegalArgumentException();
        }
        assertThat(W11Oracle.check(in, valid, floor).broken()).isEmpty();
        assertThat(W11Oracle.check(in, bad, floor).broken()).containsExactly(rule);
    }

    @ParameterizedTest
    @ValueSource(ints = {480, 510, 540, 555})
    void protectedMutationRule8(int cutoff) {
        var original = List.of(row(540));
        var input = new Input(360, cutoff, List.of(), fixture(360, 900).tasks(), original);
        assertThat(W11Oracle.check(input, original, List.of(0)).broken()).isEmpty();
        var changed = new Row(2, 1, 480, 540, false, false);
        assertThat(W11Oracle.check(input, List.of(changed), List.of(0)).broken()).containsExactly(8);
    }

    @ParameterizedTest
    @ValueSource(ints = {29, 30, 31, 179, 180, 181})
    void duration(int length) {
        var verdict = W11Oracle.check(fixture(360, 900), List.of(row(480 + length)), List.of(0));
        assertThat(verdict.broken().contains(3)).isEqualTo(length == 29 || length == 181);
    }

    @Test
    void orderAndBoundary() {
        var input = new Input(360, 420, List.of(), List.of(new Demand(2, 540, 10, 60, 0, 0),
                new Demand(1, 540, 10, 60, 0, 0)), List.of());
        assertThat(input.priority().getFirst().id()).isOne();
        assertThat(W11Oracle.check(fixture(360, 541), List.of(row(540)), List.of(60)).broken()).isEmpty();
        assertThat(W11Oracle.check(fixture(360, 900), List.of(row(540),
                new Row(2, 1, 556, 616, false, false)), List.of(120)).broken()).isEmpty();
    }
}
