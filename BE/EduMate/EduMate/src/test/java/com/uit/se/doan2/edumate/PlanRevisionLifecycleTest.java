package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.planning.domain.PlanRevision;

class PlanRevisionLifecycleTest {
    private PlanRevision draft() {
        Instant now = Instant.parse("2026-12-16T10:00:00Z");
        return PlanRevision.draft(1, 1, 1, "GENERATE", null, 0, now, now, "{}", "v1", "UTC");
    }

    @Test
    void onlyDraftOrActiveCanBeSuperseded() {
        var replaced = draft();
        replaced.supersede();
        assertThat(replaced.getState()).isEqualTo("SUPERSEDED");
        assertThatThrownBy(replaced::supersede).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(replaced::discard).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> replaced.apply(Instant.now())).isInstanceOf(IllegalStateException.class);
        var discarded = draft();
        discarded.discard();
        assertThatThrownBy(discarded::supersede).isInstanceOf(IllegalStateException.class);
        var active = draft();
        active.apply(Instant.now());
        assertThatThrownBy(active::discard).isInstanceOf(IllegalStateException.class);
        active.supersede();
        assertThat(active.getState()).isEqualTo("SUPERSEDED");
    }
}
