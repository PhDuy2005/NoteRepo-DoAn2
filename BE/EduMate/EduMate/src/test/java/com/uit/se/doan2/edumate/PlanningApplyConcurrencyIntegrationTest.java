package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;

import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.profile.repository.CommandReceiptRepository;

class PlanningApplyConcurrencyIntegrationTest extends PlanningCommandIntegrationTest {
    private static final String RULE_BASED = "RULE_BASED";
    private static final String SESSION_COUNT_QUERY = "select count(*) from plan_session where revision_id=?";
    private static final String ZERO_VERSION = "\"input-0\"";
    @Autowired TransactionTemplate tx;
    @MockitoSpyBean CommandReceiptRepository receipts;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void identicalAndConflictingCommandsWaitForCommittedReceipt() throws Exception {
        exercise("same", false, "replay");
        exercise("different-payload", true, "IDEMPOTENCY_CONFLICT");
        exercise("different-key", false, "STALE_PLAN");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentPublicationSerializesAndPreservesHistory() throws Exception {
        Setup setup = tx.execute(status -> setup());
        var published = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            commands.apply(setup.owner(), setup.plan(), setup.revision(), ZERO_VERSION, "initial");
            long historicalRows = jdbc.queryForObject(
                    SESSION_COUNT_QUERY, Long.class, setup.revision());
            runs.create(setup.owner(), LocalDate.of(2026, 12, 14), "existing-draft");
            var existingClaim = worker.claim();
            var existingCapture = worker.capture(existingClaim);
            var existingResult = PlanningEngine.generate(existingCapture.inputs().snapshot());
            worker.publish(existingClaim, existingCapture,
                    new PlanningProvider.Result(existingResult.allocations(), RULE_BASED));
            long oldDraft = runs.get(setup.owner(), existingClaim.id()).revisionId();
            long oldDraftRows = jdbc.queryForObject(
                    SESSION_COUNT_QUERY, Long.class, oldDraft);
            runs.create(setup.owner(), LocalDate.of(2026, 12, 14), "worker-one");
            var firstClaim = worker.claim();
            var firstCapture = worker.capture(firstClaim);
            runs.create(setup.owner(), LocalDate.of(2026, 12, 14), "worker-two");
            var secondClaim = worker.claim();
            var secondCapture = worker.capture(secondClaim);
            var firstResult = PlanningEngine.generate(firstCapture.inputs().snapshot());
            var secondResult = PlanningEngine.generate(secondCapture.inputs().snapshot());
            var first = executor.submit(() -> tx.execute(status -> {
                worker.publish(firstClaim, firstCapture,
                        new PlanningProvider.Result(firstResult.allocations(), RULE_BASED));
                published.countDown();
                try {
                    if (!release.await(20, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("publication barrier timed out");
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
                return true;
            }));
            assertThat(published.await(20, TimeUnit.SECONDS)).isTrue();
            var second = executor.submit(() -> worker.publish(secondClaim, secondCapture,
                    new PlanningProvider.Result(secondResult.allocations(), RULE_BASED)));
            waitForProfileLock();
            release.countDown();
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
            assertThat(runs.get(setup.owner(), firstClaim.id()).status()).isEqualTo("SUCCEEDED");
            assertThat(runs.get(setup.owner(), secondClaim.id()).status()).isEqualTo("STALE");
            assertThat(jdbc.queryForObject("select active_revision_id from weekly_study_plan where id=?",
                    Long.class, setup.plan())).isEqualTo(setup.revision());
            assertThat(jdbc.queryForObject("select count(*) from plan_revision where plan_id=? and state='DRAFT'",
                    Long.class, setup.plan())).isEqualTo(1);
            assertThat(jdbc.queryForObject(SESSION_COUNT_QUERY,
                    Long.class, setup.revision())).isEqualTo(historicalRows);
            assertThat(jdbc.queryForObject("select state from plan_revision where id=?",
                    String.class, oldDraft)).isEqualTo("SUPERSEDED");
            assertThat(jdbc.queryForObject(SESSION_COUNT_QUERY,
                    Long.class, oldDraft)).isEqualTo(oldDraftRows);
            assertThat(jdbc.queryForObject("select draft_revision_id from weekly_study_plan where id=?",
                    Long.class, setup.plan())).isEqualTo(runs.get(setup.owner(), firstClaim.id()).revisionId());
        } finally {
            release.countDown();
            cleanup(setup.owner());
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void failedTransactionDoesNotLeaveReceiptOrApply() {
        Setup setup = tx.execute(status -> setup());
        try {
            assertThatThrownBy(() -> tx.execute(status -> {
                commands.apply(setup.owner(), setup.plan(), setup.revision(), ZERO_VERSION, "rollback");
                throw new IllegalStateException("force rollback");
            })).isInstanceOf(IllegalStateException.class);
            assertThat(jdbc.queryForObject("select count(*) from command_receipt where owner_id=?",
                    Long.class, setup.owner())).isZero();
            assertThat(jdbc.queryForObject("select input_version from student_profile where user_id=?",
                    Long.class, setup.owner())).isZero();
            assertThat(commands.apply(setup.owner(), setup.plan(), setup.revision(), ZERO_VERSION, "rollback")
                    .inputVersion()).isEqualTo(1);
        } finally {
            cleanup(setup.owner());
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void receiptPersistenceFailureRollsBackApply() {
        Setup setup = tx.execute(status -> setup());
        try {
            long replacement = tx.execute(status -> {
                commands.apply(setup.owner(), setup.plan(), setup.revision(), ZERO_VERSION, "first");
                runs.create(setup.owner(), LocalDate.of(2026, 12, 14), "replacement");
                var claim = worker.claim();
                var captured = worker.capture(claim);
                var result = PlanningEngine.generate(captured.inputs().snapshot());
                worker.publish(claim, captured, new PlanningProvider.Result(result.allocations(), RULE_BASED));
                em.flush();
                return jdbc.queryForObject("select draft_revision_id from weekly_study_plan where id=?",
                        Long.class, setup.plan());
            });
            doAnswer(invocation -> {
                receipts.saveAndFlush(invocation.getArgument(0));
                throw new IllegalStateException("receipt failure");
            }).when(receipts).save(any());
            assertThatThrownBy(() -> commands.apply(setup.owner(), setup.plan(), replacement,
                    "\"input-1\"", "failed-receipt")).isInstanceOf(IllegalStateException.class);
            assertThat(jdbc.queryForObject("select count(*) from command_receipt where owner_id=? "
                    + "and idempotency_key='failed-receipt'", Long.class, setup.owner())).isZero();
            assertThat(jdbc.queryForObject("select input_version from student_profile where user_id=?",
                    Long.class, setup.owner())).isEqualTo(1);
            assertThat(jdbc.queryForObject("select state from plan_revision where id=?",
                    String.class, setup.revision())).isEqualTo("ACTIVE");
            assertThat(jdbc.queryForObject("select active_revision_id from weekly_study_plan where id=?",
                    Long.class, setup.plan())).isEqualTo(setup.revision());
            assertThat(jdbc.queryForObject("select state from plan_revision where id=?",
                    String.class, replacement)).isEqualTo("DRAFT");
        } finally {
            reset(receipts);
            cleanup(setup.owner());
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void sameKeyIsIsolatedByOwner() {
        Setup first = tx.execute(status -> setup());
        Setup second = tx.execute(status -> setup());
        try {
            var a = commands.apply(first.owner(), first.plan(), first.revision(), ZERO_VERSION, "shared");
            var b = commands.apply(second.owner(), second.plan(), second.revision(), ZERO_VERSION, "shared");
            assertThat(a.planId()).isEqualTo(first.plan());
            assertThat(b.planId()).isEqualTo(second.plan());
            assertThat(commands.apply(first.owner(), first.plan(), first.revision(), ZERO_VERSION, "shared"))
                    .isEqualTo(a);
        } finally {
            cleanup(first.owner());
            cleanup(second.owner());
        }
    }

    private void exercise(String scenario, boolean differentPayload, String expected) throws Exception {
        Setup setup = tx.execute(status -> setup());
        var applied = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> tx.execute(status -> {
                var result = commands.apply(setup.owner(), setup.plan(), setup.revision(), ZERO_VERSION, "key");
                applied.countDown();
                try {
                    if (!release.await(20, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("commit barrier timed out");
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
                return result;
            }));
            assertThat(applied.await(20, TimeUnit.SECONDS)).isTrue();
            var second = executor.submit(() -> {
                try {
                    var result = commands.apply(setup.owner(), setup.plan(),
                            setup.revision() + (differentPayload ? 1 : 0), ZERO_VERSION,
                            scenario.equals("different-key") ? "other" : "key");
                    return result.toString();
                } catch (AppException ex) {
                    return ex.getCode();
                }
            });
            waitForProfileLock();
            release.countDown();
            var receipt = first.get(20, TimeUnit.SECONDS);
            assertThat(second.get(20, TimeUnit.SECONDS))
                    .isEqualTo(expected.equals("replay") ? receipt.toString() : expected);
            assertThat(jdbc.queryForObject("select input_version from student_profile where user_id=?",
                    Long.class, setup.owner())).isEqualTo(1);
            assertThat(jdbc.queryForObject("select count(*) from command_receipt where owner_id=? "
                    + "and operation='PLAN_APPLY'", Long.class, setup.owner())).isEqualTo(1);
        } finally {
            release.countDown();
            cleanup(setup.owner());
        }
    }

    private void waitForProfileLock() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            Integer waits = jdbc.queryForObject("select count(*) from performance_schema.data_lock_waits w join "
                    + "performance_schema.data_locks l on l.engine_lock_id=w.requesting_engine_lock_id "
                    + "where l.object_schema=database() and l.object_name='student_profile'", Integer.class);
            if (waits != null && waits > 0) {
                return;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("No profile lock wait observed");
    }

    private void cleanup(long owner) {
        jdbc.update("delete from command_receipt where owner_id=?", owner);
        jdbc.update("update weekly_study_plan set active_revision_id=null,draft_revision_id=null"
                + " where owner_id=?", owner);
        jdbc.update("delete from planning_run where owner_id=?", owner);
        jdbc.update("delete from plan_warning where owner_id=?", owner);
        jdbc.update("delete from plan_session where owner_id=?", owner);
        jdbc.update("delete from plan_revision where owner_id=? and base_active_revision_id is not null", owner);
        jdbc.update("delete from plan_revision where owner_id=?", owner);
        jdbc.update("delete from study_session where owner_id=?", owner);
        jdbc.update("delete from weekly_study_plan where owner_id=?", owner);
        jdbc.update("delete from academic_task where owner_id=?", owner);
        jdbc.update("delete from course where owner_id=?", owner);
        jdbc.update("delete from student_profile where user_id=?", owner);
        jdbc.update("delete from app_user where id=?", owner);
    }
}
