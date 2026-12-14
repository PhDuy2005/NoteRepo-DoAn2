package com.uit.se.doan2.edumate.course.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.uit.se.doan2.edumate.course.domain.entity.Course;

public interface CourseRepository extends JpaRepository<Course, Long> {
    Page<Course> findByOwnerIdAndArchivedAtIsNull(Long ownerId, Pageable pageable);
    Page<Course> findByOwnerIdAndArchivedAtIsNotNull(Long ownerId, Pageable pageable);
    Optional<Course> findByOwnerIdAndId(Long ownerId, Long id);
}
