package com.uit.se.doan2.edumate.availability.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.uit.se.doan2.edumate.availability.domain.entity.ManualOverrideAudit;

@Repository
public interface ManualOverrideAuditRepository extends JpaRepository<ManualOverrideAudit, Long> {
    java.util.Optional<ManualOverrideAudit> findByOwnerIdAndAllocationId(long ownerId, long allocationId);
}
