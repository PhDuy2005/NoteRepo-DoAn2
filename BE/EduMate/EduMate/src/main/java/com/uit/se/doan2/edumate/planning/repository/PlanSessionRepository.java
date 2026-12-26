package com.uit.se.doan2.edumate.planning.repository;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;

public interface PlanSessionRepository extends JpaRepository<PlanSession, Long> {
  java.util.Optional<PlanSession> findByOwnerIdAndId(long ownerId, long id);
  java.util.Optional<PlanSession> findByOwnerIdAndPlanIdAndRevisionIdAndLogicalSessionId(
      long ownerId, long planId, long revisionId, long logicalId);
  List<PlanSession> findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(
      Long ownerId, Long planId, Long revisionId);

  List<PlanSession> findByOwnerIdAndPlanIdAndRevisionIdInAndLogicalSessionIdIn(
      long ownerId, long planId, java.util.Collection<Long> revisionIds, java.util.Collection<Long> logicalIds);

  @Query("""
      select s from PlanSession s, PlanRevision r
      where s.ownerId = :owner and s.planId = :plan
        and s.startAt >= :weekStart and s.startAt < :weekEnd and s.startAt <= :asOf
        and r.id = s.revisionId and r.ownerId = s.ownerId and r.planId = s.planId
        and r.appliedAt <= s.startAt
        and not exists (
          select 1 from PlanRevision successor
          where successor.ownerId = r.ownerId and successor.planId = r.planId
            and successor.appliedAt <= s.startAt
            and (successor.appliedAt > r.appliedAt
              or (successor.appliedAt = r.appliedAt and successor.revisionNo > r.revisionNo))
        )
      order by s.startAt, s.id
      """)
  List<PlanSession> startedAtEffectiveRevision(
      @Param("owner") long ownerId, @Param("plan") long planId,
      @Param("weekStart") Instant weekStart, @Param("weekEnd") Instant weekEnd, @Param("asOf") Instant asOf);
}
