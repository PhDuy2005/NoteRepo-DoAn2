package com.uit.se.doan2.edumate.course.repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface CourseArchiveImpactRepository extends
        Repository<com.uit.se.doan2.edumate.course.domain.entity.Course, Long> {
    @Query(value = "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() "
            + "AND table_name IN ('academic_task', 'plan_session', 'study_session')", nativeQuery = true)
    int countTaskAndSessionTables();
}
