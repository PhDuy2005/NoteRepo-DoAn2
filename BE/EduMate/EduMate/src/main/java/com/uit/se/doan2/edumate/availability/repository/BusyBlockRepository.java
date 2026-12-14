package com.uit.se.doan2.edumate.availability.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.uit.se.doan2.edumate.availability.domain.entity.BusyBlock;

@Repository
public interface BusyBlockRepository extends JpaRepository<BusyBlock, Long> {
    Optional<BusyBlock> findByOwnerIdAndId(Long ownerId, Long id);
    List<BusyBlock> findByOwnerIdAndArchivedAtIsNull(Long ownerId);
}
