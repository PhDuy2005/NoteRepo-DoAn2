package com.uit.se.doan2.edumate.task.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.uit.se.doan2.edumate.task.domain.AcademicTask;

public interface AcademicTaskRepository extends JpaRepository<AcademicTask, Long> {
  Optional<AcademicTask> findByOwnerIdAndId(Long ownerId, Long id);

  @Query(
      """
select t from AcademicTask t where t.ownerId = :owner
and ((:archived = true and t.archivedAt is not null) or (:archived = false and t.archivedAt is null))
and (:course is null or t.courseId = :course)
and (:fromAt is null or t.deadlineAt >= :fromAt)
and (:toAt is null or t.deadlineAt <= :toAt)
and (:status is null or (:status = 'COMPLETED' and t.completedAt is not null)
  or (:status = 'OVERDUE' and t.completedAt is null and t.deadlineAt < :now)
  or (:status = 'IN_PROGRESS' and t.completedAt is null and t.deadlineAt >= :now
              and t.remainingMinutes < t.estimatedMinutes)
  or (:status = 'PENDING' and t.completedAt is null and t.deadlineAt >= :now
              and t.remainingMinutes = t.estimatedMinutes))
""")
  Page<AcademicTask> search(
      @Param("owner") long owner,
      @Param("archived") boolean archived,
      @Param("course") Long course,
      @Param("fromAt") Instant fromAt,
      @Param("toAt") Instant toAt,
      @Param("status") String status,
      @Param("now") Instant now,
      Pageable pageable);

  List<AcademicTask> findByOwnerIdAndCourseId(Long ownerId, Long courseId);

  List<AcademicTask> findByOwnerIdAndArchivedAtIsNullAndCompletedAtIsNull(Long ownerId);
}
