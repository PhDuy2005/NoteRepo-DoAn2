package com.uit.se.doan2.edumate.progress.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.uit.se.doan2.edumate.progress.domain.SessionCheckIn;
import com.uit.se.doan2.edumate.progress.domain.SessionOutcome;

public interface SessionCheckInRepository extends JpaRepository<SessionCheckIn, Long> {
    Optional<SessionCheckIn> findByOwnerIdAndPlanIdAndLogicalSessionId(long ownerId, long planId, long logicalId);

    List<SessionCheckIn> findByOwnerIdAndPlanIdAndRecordedAtLessThanEqual(
            long ownerId, long planId, Instant asOf);

    @Query("""
        select coalesce(max(c.ledgerVersion),0) from SessionCheckIn c
        where c.ownerId = :owner and c.recordedAt <= :asOf
        """)
    long versionAt(@Param("owner") long ownerId, @Param("asOf") Instant asOf);

    @Query("""
        select c.logicalSessionId from SessionCheckIn c
        where c.ownerId = :owner and c.logicalSessionId in :ids
        """)
    Set<Long> findLogicalIds(@Param("owner") long ownerId, @Param("ids") Collection<Long> logicalIds);

    @Query("""
        select s.id as allocationId, c.outcome as outcome, c.actualMinutes as actualMinutes
        from SessionCheckIn c, PlanSession executed, PlanSession s
        where c.ownerId = :owner and s.ownerId = :owner and s.revisionId = :revision
          and s.planId = c.planId and s.logicalSessionId = c.logicalSessionId
          and executed.ownerId = :owner and executed.id = c.executedAllocationId
          and executed.taskId = s.taskId and executed.startAt = s.startAt and executed.endAt = s.endAt
        """)
    List<AllocationSummary> allocationSummaries(@Param("owner") long ownerId, @Param("revision") long revisionId);

    interface AllocationSummary {
        Long getAllocationId();

        SessionOutcome getOutcome();

        int getActualMinutes();
    }
}
