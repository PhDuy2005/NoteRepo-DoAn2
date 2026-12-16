package com.uit.se.doan2.edumate.planning.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;

public interface PlanningSessionImpactRepository extends JpaRepository<PlanSession, Long> {
    @Query("""
        select s from PlanSession s, WeeklyStudyPlan p
        where s.ownerId = :owner and p.ownerId = :owner and s.planId = p.id
          and s.revisionId = p.activeRevisionId
        """)
    List<PlanSession> activeForOwner(@Param("owner") long owner);

    @Query("""
        select s from PlanSession s, WeeklyStudyPlan p, AcademicTask t
        where s.ownerId = :owner and p.ownerId = :owner and s.planId = p.id
          and s.revisionId = p.activeRevisionId and t.ownerId = :owner
          and t.id = s.taskId and t.courseId = :course
        """)
    List<PlanSession> activeForCourse(@Param("owner") long owner, @Param("course") long course);
}
