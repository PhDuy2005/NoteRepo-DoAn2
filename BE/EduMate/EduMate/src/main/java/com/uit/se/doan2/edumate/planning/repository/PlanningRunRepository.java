package com.uit.se.doan2.edumate.planning.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.uit.se.doan2.edumate.planning.domain.PlanningRun;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunTerminal;

public interface PlanningRunRepository extends JpaRepository<PlanningRun, Long> {
    String NOW = "now";

    @Query(value = "SELECT id FROM planning_queue_lock WHERE id=1 FOR UPDATE", nativeQuery = true)
    Long lockQueue();

    Optional<PlanningRun> findByOwnerIdAndId(Long ownerId, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from PlanningRun r where r.ownerId=:owner and r.id=:id")
    Optional<PlanningRun> findByOwnerIdAndIdForUpdate(@Param("owner") long owner, @Param("id") long id);

    Optional<PlanningRun> findByOwnerIdAndRevisionIdAndMode(Long ownerId, Long revisionId, String mode);

    Optional<PlanningRun> findByOwnerIdAndIdempotencyKey(Long ownerId, String key);

    @Query(
            value = "SELECT id FROM planning_run WHERE status IN ('QUEUED', 'RUNNING')"
                    + " AND deadline_at > :now FOR UPDATE",
            nativeQuery = true)
    List<Long> lockActiveRunIds(@Param(NOW) Instant now);

    boolean existsByOwnerIdAndWeekStartAndStatusInAndDeadlineAtAfter(
            Long owner, java.time.LocalDate week, java.util.Collection<String> statuses, Instant now);

    List<PlanningRun> findTop20ByStatusOrderByCreatedAtAsc(String status);

    @Modifying
    @Query("update PlanningRun r set r.progressSeq=:seq, r.progress=:progress where r.id=:id"
            + " and r.ownerId=:owner and r.status='RUNNING' and r.claimToken=:token"
            + " and r.leaseUntil>:now and r.deadlineAt>:now"
            + " and (r.progressSeq is null or r.progressSeq<:seq)")
    int updateProgress(@Param("id") long id, @Param("owner") long owner,
            @Param("token") String token, @Param("seq") long seq,
            @Param("progress") PlanningRunProgress progress, @Param(NOW) Instant now);

    @Modifying(flushAutomatically = true)
    @Query(
            "update PlanningRun r set r.status='RUNNING', r.claimToken=:token, r.leaseUntil=:lease,"
                + " r.claimedAt=:now, r.updatedAt=:now where r.id=:id and r.deadlineAt>:now"
                + " and r.status='QUEUED'")
    int claim(
            @Param("id") long id,
            @Param("token") String token,
            @Param("lease") Instant lease,
            @Param(NOW) Instant now);

    @Query(value = "SELECT * FROM planning_run WHERE status IN ('QUEUED','RUNNING')"
            + " AND deadline_at <= :now ORDER BY created_at LIMIT 100 FOR UPDATE SKIP LOCKED",
            nativeQuery = true)
    List<PlanningRun> lockExpiredBatch(@Param(NOW) Instant now);

    @Modifying(flushAutomatically = true)
    @Query("update PlanningRun r set r.status=:status, r.revisionId=:revision, r.errorCode=:error,"
            + " r.terminal=:terminal, r.updatedAt=:now where r.id=:id and r.status='RUNNING'"
            + " and r.claimToken=:token and r.leaseUntil>:now and r.deadlineAt>:now")
    int finishWithTerminal(@Param("id") long id, @Param("token") String token,
            @Param("status") String status, @Param("revision") Long revision,
            @Param("error") String error, @Param("terminal") PlanningRunTerminal terminal,
            @Param(NOW) Instant now);

    @Modifying(flushAutomatically = true)
    @Query("update PlanningRun r set r.status='FAILED', r.errorCode='DEADLINE_EXCEEDED',"
            + " r.terminal=:terminal, r.updatedAt=:now where r.id=:id"
            + " and r.status in ('QUEUED','RUNNING') and r.deadlineAt<=:now")
    int expireOne(@Param("id") long id, @Param("terminal") PlanningRunTerminal terminal,
            @Param(NOW) Instant now);

    @Modifying(flushAutomatically = true)
    @Query("update PlanningRun r set r.status='FAILED', r.errorCode='DEADLINE_EXCEEDED',"
            + " r.terminal=:terminal, r.updatedAt=:now where r.id=:id and r.status='RUNNING'"
            + " and r.claimToken=:token and r.deadlineAt<=:now")
    int expireClaim(@Param("id") long id, @Param("token") String token,
            @Param("terminal") PlanningRunTerminal terminal, @Param(NOW) Instant now);
}
