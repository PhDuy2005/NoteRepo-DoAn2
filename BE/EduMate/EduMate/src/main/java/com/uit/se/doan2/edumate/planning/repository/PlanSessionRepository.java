package com.uit.se.doan2.edumate.planning.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;

public interface PlanSessionRepository extends JpaRepository<PlanSession, Long> {
  List<PlanSession> findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(
      Long ownerId, Long planId, Long revisionId);
}
