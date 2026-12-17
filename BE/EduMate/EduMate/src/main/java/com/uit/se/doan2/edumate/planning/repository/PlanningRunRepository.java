package com.uit.se.doan2.edumate.planning.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.uit.se.doan2.edumate.planning.domain.PlanningRun;

public interface PlanningRunRepository extends JpaRepository<PlanningRun, Long> {
    @Query(value = "SELECT id FROM planning_queue_lock WHERE id=1 FOR UPDATE", nativeQuery = true)
    Long lockQueue();

    Optional<PlanningRun> findByOwnerIdAndId(Long ownerId, Long id);

    Optional<PlanningRun> findByOwnerIdAndIdempotencyKey(Long ownerId, String key);

    @Query(
            value = "SELECT id FROM planning_run WHERE status IN ('QUEUED', 'RUNNING') FOR UPDATE",
            nativeQuery = true)
    List<Long> lockActiveRunIds();

    @Modifying(flushAutomatically = true)
    @Query(
            "update PlanningRun r set r.revisionId=:revision where r.id=:id and"
                + " r.status='SUCCEEDED' and r.revisionId is null")
    int attachRevision(@Param("id") long id, @Param("revision") long revision);

    List<PlanningRun> findTop20ByStatusOrderByCreatedAtAsc(String status);

    List<PlanningRun> findTop20ByStatusAndLeaseUntilLessThanEqualOrderByCreatedAtAsc(
            String status, Instant now);

    @Modifying(flushAutomatically = true)
    @Query(
            "update PlanningRun r set r.status=:status, r.revisionId=:revision, r.errorCode=:error,"
                + " r.updatedAt=:now where r.id=:id and r.status='RUNNING' and r.claimToken=:token"
                + " and r.leaseUntil>:now and r.deadlineAt>:now")
    int finish(
            @Param("id") long id,
            @Param("token") String token,
            @Param("status") String status,
            @Param("revision") Long revision,
            @Param("error") String error,
            @Param("now") Instant now);

    @Modifying(flushAutomatically = true)
    @Query(
            "update PlanningRun r set r.status='RUNNING', r.claimToken=:token, r.leaseUntil=:lease,"
                + " r.updatedAt=:now where r.id=:id and r.deadlineAt>:now and (r.status='QUEUED' or"
                + " (r.status='RUNNING' and r.leaseUntil<=:now))")
    int claim(
            @Param("id") long id,
            @Param("token") String token,
            @Param("lease") Instant lease,
            @Param("now") Instant now);

    @Modifying(flushAutomatically = true)
    @Query(
            "update PlanningRun r set r.status='FAILED', r.errorCode='DEADLINE_EXCEEDED',"
                + " r.updatedAt=:now where r.status in ('QUEUED','RUNNING') and r.deadlineAt<=:now")
    int expire(@Param("now") Instant now);
}
