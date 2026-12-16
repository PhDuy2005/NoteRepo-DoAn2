package com.uit.se.doan2.edumate.planning.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.uit.se.doan2.edumate.planning.domain.PlanWarning;

public interface PlanWarningRepository extends JpaRepository<PlanWarning, Long> {
  List<PlanWarning> findByOwnerIdAndPlanIdAndRevisionIdOrderByIdAsc(
      Long ownerId, Long planId, Long revisionId);
}
