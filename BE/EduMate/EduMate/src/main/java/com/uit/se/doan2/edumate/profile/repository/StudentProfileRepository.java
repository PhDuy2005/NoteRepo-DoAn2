package com.uit.se.doan2.edumate.profile.repository;

import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.uit.se.doan2.edumate.profile.domain.entity.StudentProfile;

public interface StudentProfileRepository extends JpaRepository<StudentProfile, Long> {
    @Query(value = "SELECT id FROM app_user WHERE id = :owner FOR UPDATE", nativeQuery = true)
    Optional<Long> lockOwner(@Param("owner") Long owner);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from StudentProfile p where p.userId = :owner")
    Optional<StudentProfile> findByOwnerForUpdate(@Param("owner") Long owner);
}
