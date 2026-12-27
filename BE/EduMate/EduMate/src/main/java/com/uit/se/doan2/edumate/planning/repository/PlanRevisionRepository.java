package com.uit.se.doan2.edumate.planning.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.uit.se.doan2.edumate.planning.domain.PlanRevision;

public interface PlanRevisionRepository extends JpaRepository<PlanRevision, Long> {
  Optional<PlanRevision> findByOwnerIdAndPlanIdAndId(Long ownerId, Long planId, Long id);

  java.util.List<PlanRevision> findByOwnerIdAndPlanIdAndIdIn(long ownerId, long planId, java.util.Collection<Long> ids);

  Page<PlanRevision> findByOwnerIdAndPlanIdOrderByRevisionNoDesc(long ownerId, long planId, Pageable page);
}
