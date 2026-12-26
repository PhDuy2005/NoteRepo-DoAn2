package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class E30ReadSideProbeTest {
    @Test
    void recognizesWritesIncludingCommentedAndRollbackControls() {
        assertThat(E30ReadSideProbe.isWrite("/* hibernate */ update task set name='x'")).isTrue();
        assertThat(E30ReadSideProbe.isWrite(" INSERT INTO task(id) VALUES (1) ")).isTrue();
        assertThat(E30ReadSideProbe.isWrite("delete from task where id=1")).isTrue();
        assertThat(E30ReadSideProbe.isWrite("CREATE TABLE test_control(id int)")).isTrue();
        assertThat(E30ReadSideProbe.isWrite("select * from task")).isFalse();
        assertThat(E30ReadSideProbe.isWrite("rollback")).isFalse();
        assertThat(E30ReadSideProbe.isWrite(null)).isFalse();
    }

    @Test
    void refusesEnabledProbeWithoutAllProviderSpies() {
        assertThatThrownBy(() -> new E30ReadSideProbe(null, null, null, null, true, null, new Object()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void refusesControlWhenDisabled() {
        var probe = new E30ReadSideProbe(null, null, null, null, false, null);
        assertThatThrownBy(() -> probe.verifyWriteControl(() -> { }))
                .isInstanceOf(IllegalStateException.class);
        assertThat(probe.explanationRequests()).isZero();
        assertThat(probe.revisionRequests()).isZero();
        assertThat(probe.writes()).isZero();
    }

    @Test
    void fingerprintDistinguishesRowsChecksumAndMissingTables() {
        var original = java.util.Map.of("t", new E30ReadSideProbe.TableFingerprint(2, 12));
        assertThat(original).isNotEqualTo(java.util.Map.of("t", new E30ReadSideProbe.TableFingerprint(3, 12)));
        assertThat(original).isNotEqualTo(java.util.Map.of("t", new E30ReadSideProbe.TableFingerprint(2, 13)));
        assertThat(original).isNotEqualTo(java.util.Map.of());
    }
}
