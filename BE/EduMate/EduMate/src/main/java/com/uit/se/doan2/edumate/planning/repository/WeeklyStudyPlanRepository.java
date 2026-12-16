package com.uit.se.doan2.edumate.planning.repository;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.uit.se.doan2.edumate.planning.domain.WeeklyStudyPlan;

public interface WeeklyStudyPlanRepository extends JpaRepository<WeeklyStudyPlan, Long> {
  Optional<WeeklyStudyPlan> findByOwnerIdAndWeekStart(Long ownerId, LocalDate weekStart);

  Optional<WeeklyStudyPlan> findByOwnerIdAndId(Long ownerId, Long id);
}
