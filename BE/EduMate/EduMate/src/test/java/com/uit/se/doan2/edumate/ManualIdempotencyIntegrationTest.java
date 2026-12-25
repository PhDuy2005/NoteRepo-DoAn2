package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;

import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService.Action;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService.Input;
import com.uit.se.doan2.edumate.profile.repository.CommandReceiptRepository;

class ManualIdempotencyIntegrationTest extends PlanningCommandIntegrationTest {
    private static final String RETRY_EDIT = "retry-edit";
    @Autowired TransactionTemplate tx;
    @MockitoSpyBean CommandReceiptRepository receipts;

    private static String match(long revision) {
        return "\"" + revision + "\"";
    }

    private long logical(long revision) {
        return jdbc.queryForObject("select logical_session_id from plan_session where revision_id=? "
                + "order by start_at desc limit 1",
                Long.class, revision);
    }

    @Test
    void allActionsRequireValidKey() {
        var s = setup();
        for (var action : Action.values()) {
            for (var key : new String[]{null, "", " ", "x".repeat(129)}) {
                assertThatThrownBy(() -> manual.edit(s.owner(), s.plan(), s.revision(), null,
                        match(s.revision()), key, action, null))
                        .isInstanceOf(AppException.class).extracting("code").isEqualTo("VALIDATION_FAILED");
            }
        }
    }

    @Test
    void retriesReplayAndChangedCommandConflicts() {
        var s = setup();
        long logical = logical(s.revision());
        var input = new Input(null, null, null, true, null, null);
        var result = manual.edit(s.owner(), s.plan(), s.revision(), logical, match(s.revision()),
                RETRY_EDIT, Action.EDIT, input);
        assertThat(manual.edit(s.owner(), s.plan(), s.revision(), logical, match(s.revision()),
                RETRY_EDIT, Action.EDIT, input)).isEqualTo(result);
        assertThatThrownBy(() -> manual.edit(s.owner(), s.plan(), s.revision(), logical, match(s.revision()),
                RETRY_EDIT, Action.EDIT, new Input(null, null, null, false, null, null)))
                .isInstanceOf(AppException.class).extracting("code").isEqualTo("IDEMPOTENCY_CONFLICT");
        assertThatThrownBy(() -> manual.edit(s.owner(), s.plan(), s.revision(), logical, "\"999\"",
                RETRY_EDIT, Action.EDIT, input)).isInstanceOf(AppException.class)
                .extracting("code").isEqualTo("IDEMPOTENCY_CONFLICT");
        assertThatThrownBy(() -> manual.edit(s.owner(), s.plan(), s.revision(), logical, match(s.revision()),
                RETRY_EDIT, Action.REMOVE, null)).isInstanceOf(AppException.class)
                .extracting("code").isEqualTo("IDEMPOTENCY_CONFLICT");
    }

    @Test
    void successiveManualDraftsKeepDecisionAndUseActualParentAtApply() {
        var s = setup();
        long id = logical(s.revision());
        var original = jdbc.queryForMap("select source, reason_facts from plan_session "
                + "where revision_id=? and logical_session_id=?", s.revision(), id);
        var pinned = manual.edit(s.owner(), s.plan(), s.revision(), id, match(s.revision()),
                "chain-pin", Action.EDIT, new Input(null, null, null, true, null, null));
        var unpinned = manual.edit(s.owner(), s.plan(), pinned.revisionId(), id, match(pinned.revisionId()),
                "chain-unpin", Action.EDIT, new Input(null, null, null, false, null, null));
        em.flush();
        em.clear();
        assertThat(jdbc.queryForObject("select manual_parent_revision_id from plan_revision where id=?",
                Long.class, pinned.revisionId())).isEqualTo(s.revision());
        assertThat(jdbc.queryForObject("select manual_parent_revision_id from plan_revision where id=?",
                Long.class, unpinned.revisionId())).isEqualTo(pinned.revisionId());
        assertThat(jdbc.queryForMap("select source, reason_facts from plan_session "
                + "where revision_id=? and logical_session_id=?", unpinned.revisionId(), id)).isEqualTo(original);
        commands.apply(s.owner(), s.plan(), unpinned.revisionId(), "\"input-0\"", "chain-apply");
        em.flush();
        assertThat(jdbc.queryForObject("select active_revision_id from weekly_study_plan where id=?",
                Long.class, s.plan())).isEqualTo(unpinned.revisionId());
    }

    @Test
    void deleteAndPostReplayAfterLostResponse() {
        var s = setup();
        long logical = logical(s.revision());
        var row = jdbc.queryForMap("select task_id,start_at,end_at from plan_session "
                + "where revision_id=? and logical_session_id=?", s.revision(), logical);
        var removed = manual.edit(s.owner(), s.plan(), s.revision(), logical, match(s.revision()),
                "retry-delete", Action.REMOVE, null);
        assertThat(manual.edit(s.owner(), s.plan(), s.revision(), logical, match(s.revision()),
                "retry-delete", Action.REMOVE, null)).isEqualTo(removed);
        var input = new Input(((Number) row.get("task_id")).longValue(),
                ((java.time.LocalDateTime) row.get("start_at")).toInstant(java.time.ZoneOffset.UTC),
                ((java.time.LocalDateTime) row.get("end_at")).toInstant(java.time.ZoneOffset.UTC), false, null, null);
        var added = manual.edit(s.owner(), s.plan(), removed.revisionId(), null, match(removed.revisionId()),
                "retry-add", Action.ADD, input);
        assertThat(manual.edit(s.owner(), s.plan(), removed.revisionId(), null, match(removed.revisionId()),
                "retry-add", Action.ADD, input)).isEqualTo(added);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void receiptFailureRollsBackManualRevision() {
        var s = tx.execute(status -> setup());
        long logical = logical(s.revision());
        long before = jdbc.queryForObject("select count(*) from plan_revision where plan_id=?", Long.class, s.plan());
        try {
            doAnswer(invocation -> {
                receipts.saveAndFlush(invocation.getArgument(0));
                throw new IllegalStateException("receipt failure");
            }).when(receipts).save(any());
            assertThatThrownBy(() -> manual.edit(s.owner(), s.plan(), s.revision(), logical, match(s.revision()),
                    "failure", Action.EDIT, new Input(null, null, null, true, null, null)))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(jdbc.queryForObject("select count(*) from command_receipt where owner_id=? "
                    + "and idempotency_key='failure'", Long.class, s.owner())).isZero();
            assertThat(jdbc.queryForObject("select count(*) from plan_revision where plan_id=?",
                    Long.class, s.plan())).isEqualTo(before);
            assertThat(jdbc.queryForObject("select draft_revision_id from weekly_study_plan where id=?",
                    Long.class, s.plan())).isEqualTo(s.revision());
        } finally {
            reset(receipts);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentIdenticalCommandsPublishOnce() throws Exception {
        var s = tx.execute(status -> setup());
        long logical = logical(s.revision());
        long before = jdbc.queryForObject("select count(*) from plan_revision where plan_id=?", Long.class, s.plan());
        try (var pool = Executors.newFixedThreadPool(2)) {
            var start = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.Callable<Object> command = () -> {
                start.await();
                return manual.edit(s.owner(), s.plan(), s.revision(), logical, match(s.revision()),
                        "concurrent", Action.EDIT, new Input(null, null, null, true, null, null));
            };
            var first = pool.submit(command);
            var second = pool.submit(command);
            start.countDown();
            assertThat(first.get(20, TimeUnit.SECONDS)).isEqualTo(second.get(20, TimeUnit.SECONDS));
            assertThat(jdbc.queryForObject("select count(*) from plan_revision where plan_id=?",
                    Long.class, s.plan())).isEqualTo(before + 1);
            assertThat(jdbc.queryForObject("select count(*) from command_receipt where owner_id=? "
                    + "and idempotency_key='concurrent'", Long.class, s.owner())).isEqualTo(1);
        }
    }
}
