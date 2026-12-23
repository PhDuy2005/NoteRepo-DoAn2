package com.uit.se.doan2.edumate.progress.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.uit.se.doan2.edumate.progress.domain.WeeklyProgressSnapshot;

public interface WeeklyProgressSnapshotRepository extends JpaRepository<WeeklyProgressSnapshot, Long> {
    Optional<WeeklyProgressSnapshot> findByOwnerIdAndPlanId(long ownerId, long planId);

    boolean existsByOwnerIdAndPlanId(long ownerId, long planId);

    @Query("""
        select p.id as planId, p.ownerId as ownerId, p.weekStart as weekStart
        from WeeklyStudyPlan p
        where p.id > :after and p.weekStart <= :latest
          and not exists (select 1 from WeeklyProgressSnapshot s where s.planId=p.id)
        order by p.id
        """)
    List<Pending> pending(@Param("after") long after, @Param("latest") LocalDate latest, Pageable limit);

    interface Pending {
        long getPlanId();

        long getOwnerId();

        LocalDate getWeekStart();
    }
}
