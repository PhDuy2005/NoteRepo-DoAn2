package com.uit.se.doan2.edumate.planning.repository;

import java.time.LocalDate;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.uit.se.doan2.edumate.planning.domain.WeeklyStudyPlan;

public interface WeeklyStudyPlanRepository extends JpaRepository<WeeklyStudyPlan, Long> {
    Optional<WeeklyStudyPlan> findByOwnerIdAndWeekStart(Long ownerId, LocalDate weekStart);

    Optional<WeeklyStudyPlan> findByOwnerIdAndId(Long ownerId, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from WeeklyStudyPlan p where p.ownerId = :owner and p.id = :id")
    Optional<WeeklyStudyPlan> findByOwnerIdAndIdForUpdate(
            @Param("owner") Long ownerId, @Param("id") Long id);
}
