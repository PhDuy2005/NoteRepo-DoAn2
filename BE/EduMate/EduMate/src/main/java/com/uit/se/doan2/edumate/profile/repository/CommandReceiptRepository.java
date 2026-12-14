package com.uit.se.doan2.edumate.profile.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.uit.se.doan2.edumate.profile.domain.entity.CommandReceipt;

public interface CommandReceiptRepository extends JpaRepository<CommandReceipt, Long> {
    Optional<CommandReceipt> findByOwnerIdAndOperationAndIdempotencyKey(Long ownerId, String operation, String key);
}
